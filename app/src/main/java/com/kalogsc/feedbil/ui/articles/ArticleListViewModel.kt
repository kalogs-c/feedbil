package com.kalogsc.feedbil.ui.articles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.ai.SemanticSearchResult
import com.kalogsc.feedbil.ai.SemanticSearcher
import com.kalogsc.feedbil.data.ArticleRepository
import com.kalogsc.feedbil.data.BackgroundSyncSettingsStore
import com.kalogsc.feedbil.data.FeedRefreshFailure
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.RefreshSummary
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.domain.model.ArticleFilter
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.domain.search.ArticleSearchIndex
import com.kalogsc.feedbil.domain.search.ArticleTextSearch
import com.kalogsc.feedbil.domain.search.HybridSearchRanker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Search is a mode of the article list; the active filter is left untouched. */
data class ArticleSearchUiState(
    val isActive: Boolean = false,
    val query: String = "",
    val results: List<ArticleListItem> = emptyList(),
    /** True while the debounced semantic pass is running. */
    val isSemanticLoading: Boolean = false,
)

data class ArticleListUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    /** Everything currently stored, before the active filter is applied. */
    val allArticles: List<ArticleListItem> = emptyList(),
    /** The list on screen: [allArticles] narrowed by [activeFilter]. */
    val articles: List<ArticleListItem> = emptyList(),
    /** Feeds shown by the filter drawer. */
    val feeds: List<Feed> = emptyList(),
    /** Tags shown by the filter accordion. */
    val tags: List<Tag> = emptyList(),
    val tagsExpanded: Boolean = false,
    val activeFilter: ArticleFilter = ArticleFilter.All,
    val hasFeeds: Boolean = false,
    val isRefreshing: Boolean = false,
    val failures: List<FeedRefreshFailure> = emptyList(),
    val refreshFailed: Boolean = false,
    val search: ArticleSearchUiState = ArticleSearchUiState(),
) {
    /** Chips are selected by reading the filter, so there is one source of truth. */
    val selectedTagIds: Set<Long> get() = activeFilter.tagIds
    val unreadOnly: Boolean get() = activeFilter.unreadOnly
}

private data class PreparedArticleList(
    val allArticles: List<ArticleListItem>,
    val articles: List<ArticleListItem>,
    val feeds: List<Feed>,
    val tags: List<Tag>,
    val requestedFilter: ArticleFilter,
    val effectiveFilter: ArticleFilter,
    val searchIndex: ArticleSearchIndex,
)

/**
 * Observes the combined article list and refreshes feeds once when the app
 * launches, unless periodic background sync is enabled. After that the only
 * in-app refresh trigger is the user's explicit action.
 *
 * [observeList] defaults to the repositories' combined flow and can be
 * substituted in tests to drive loading and database-failure states.
 */
class ArticleListViewModel(
    private val articleRepository: ArticleRepository,
    private val feedRepository: FeedRepository,
    private val tagRepository: TagRepository,
    private val backgroundSyncSettingsStore: BackgroundSyncSettingsStore,
    private val refreshAll: suspend () -> RefreshSummary,
    private val semanticSearcher: SemanticSearcher,
    private val ensureSearchIndex: suspend (Boolean) -> Unit = {},
    private val semanticDebounceMillis: Long = SEARCH_DEBOUNCE_MS,
    private val observeList: () -> Flow<Pair<List<ArticleListItem>, List<Feed>>> = {
        combine(
            articleRepository.observeAllWithFeed(),
            feedRepository.observeAll(),
        ) { articles, feeds -> articles to feeds }
    },
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArticleListUiState())
    val uiState: StateFlow<ArticleListUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null
    private var autoRefreshStarted = false
    private var searchJob: Job? = null
    private var searchIndex: ArticleSearchIndex = ArticleSearchIndex.Empty
    private var lastSemantic: SemanticSearchResult.Ranked? = null

    init {
        observeArticlesAndFeeds()
    }

    /** Restarts observation after a database load failure. */
    fun retryLoad() {
        observeArticlesAndFeeds()
    }

    /** Manual refresh; also used once for launch when background sync is off. */
    fun refresh() {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isRefreshing = true, failures = emptyList(), refreshFailed = false)
            }
            try {
                val summary = refreshAll()
                _uiState.update {
                    it.copy(isRefreshing = false, failures = summary.failures)
                }
                ensureSearchIndexed(force = true)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { it.copy(isRefreshing = false, refreshFailed = true) }
            }
        }
    }

    fun dismissRefreshFailure() {
        _uiState.update { it.copy(failures = emptyList(), refreshFailed = false) }
    }

    /** Opens the search mode without touching the active feed/tag filter. */
    fun openSearch() {
        searchJob?.cancel()
        lastSemantic = null
        _uiState.update { state ->
            state.copy(
                search = state.search.copy(
                    isActive = true,
                    query = "",
                    results = emptyList(),
                    isSemanticLoading = false,
                ),
            )
        }
    }

    /** Closes search and restores the filtered list underneath. */
    fun closeSearch() {
        searchJob?.cancel()
        lastSemantic = null
        _uiState.update { state ->
            state.copy(
                search = state.search.copy(
                    isActive = false,
                    query = "",
                    results = emptyList(),
                    isSemanticLoading = false,
                ),
            )
        }
    }

    /**
     * Runs the local text pass immediately and schedules one debounced semantic
     * pass. A new keystroke cancels the previous semantic job, so a stale query
     * can never overwrite newer results.
     */
    fun updateSearchQuery(query: String) {
        searchJob?.cancel()
        lastSemantic = null
        _uiState.update { state ->
            state.copy(
                search = state.search.copy(
                    query = query,
                    results = searchResults(query, state.allArticles),
                    isSemanticLoading = false,
                ),
            )
        }
        if (!ArticleTextSearch.isSearchable(query)) return
        startSemanticJob(query, semanticDebounceMillis)
    }

    /** Starts the debounced semantic pass for one query, cancelling any older one. */
    private fun startSemanticJob(query: String, delayMillis: Long) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (delayMillis > 0) delay(delayMillis)
            _uiState.update { state ->
                if (state.search.query == query) {
                    state.copy(search = state.search.copy(isSemanticLoading = true))
                } else {
                    state
                }
            }
            val result = try {
                semanticSearcher.search(query)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                null
            }
            _uiState.update { state ->
                if (state.search.query != query) return@update state
                if (result is SemanticSearchResult.Ranked) {
                    lastSemantic = result
                    state.copy(
                        search = state.search.copy(
                            results = searchResults(query, state.allArticles),
                            isSemanticLoading = false,
                        ),
                    )
                } else {
                    state.copy(search = state.search.copy(isSemanticLoading = false))
                }
            }
        }
    }

    /**
     * Starts a bounded cache backfill; safe to call from several triggers.
     * [force] bypasses the coordinator's "nothing left" shortcut after a refresh.
     * A completed session also retries an active query that only had text results.
     */
    fun ensureSearchIndexed(force: Boolean = false) {
        viewModelScope.launch {
            try {
                ensureSearchIndex(force)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // Search stays text-only; the next trigger retries.
            }
            rerankCurrentQueryIfNeeded()
        }
    }

    private fun rerankCurrentQueryIfNeeded() {
        val state = _uiState.value
        val query = state.search.query
        if (!state.search.isActive ||
            state.search.isSemanticLoading ||
            lastSemantic != null ||
            !ArticleTextSearch.isSearchable(query)
        ) {
            return
        }
        startSemanticJob(query, delayMillis = 0)
    }

    /**
     * Ranks the current text matches and, once a semantic pass has completed for
     * this query, merges its reranking and related articles.
     */
    private fun searchResults(
        query: String,
        allArticles: List<ArticleListItem>,
    ): List<ArticleListItem> {
        if (query.isBlank()) return emptyList()
        val matches = ArticleTextSearch.find(searchIndex, query)
        val semantic = lastSemantic
        return if (semantic == null) {
            matches.map { it.item }
        } else {
            HybridSearchRanker.merge(matches, allArticles, semantic.similarities)
        }
    }

    /** Narrows the list to one feed. Tags are dropped; unread is preserved. */
    fun selectFeed(feedId: Long) {
        _uiState.update { state ->
            state.withFilter(
                ArticleFilter(feedId = feedId, unreadOnly = state.unreadOnly),
            )
        }
    }

    /** Shows or hides the tag accordion without changing the active filter. */
    fun toggleTagsExpanded() {
        _uiState.update { it.copy(tagsExpanded = !it.tagsExpanded) }
    }

    /**
     * Toggles one tag. With no tags left the filter falls back to unread-only
     * if "Não vistos" is active, otherwise to [ArticleFilter.All]. Choosing a
     * tag drops a feed filter — only unread may combine with a feed.
     */
    fun toggleTag(tagId: Long) {
        _uiState.update { state ->
            val current = state.selectedTagIds
            val selected = if (tagId in current) current - tagId else current + tagId
            state.withFilter(
                ArticleFilter(tagIds = selected, unreadOnly = state.unreadOnly),
            )
        }
    }

    /**
     * Toggles the unread-only criterion while keeping every other criterion,
     * which makes it the only selection that combines with a feed filter.
     */
    fun toggleUnread() {
        _uiState.update { state ->
            state.withFilter(state.activeFilter.copy(unreadOnly = !state.unreadOnly))
        }
    }

    /** Returns to the unfiltered combined list. */
    fun clearFilter() {
        _uiState.update { it.withFilter(ArticleFilter.All) }
    }

    /** Applies a filter tap immediately; later Room emissions are prepared off Main. */
    private fun ArticleListUiState.withFilter(filter: ArticleFilter): ArticleListUiState = copy(
        activeFilter = filter,
        articles = allArticles.filter(filter::matches),
    )

    private fun observeArticlesAndFeeds() {
        observeJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadFailed = false) }
        observeJob = viewModelScope.launch {
            combine(observeList(), tagRepository.observeAll()) { pair, tags ->
                Triple(pair.first, pair.second, tags)
            }
                .distinctUntilChanged()
                .map { (articles, feeds, tags) ->
                    prepareArticleList(articles, feeds, tags, _uiState.value.activeFilter)
                }
                .flowOn(Dispatchers.Default)
                .catch {
                    _uiState.update { state -> state.copy(isLoading = false, loadFailed = true) }
                }
                .collect { prepared ->
                    searchIndex = prepared.searchIndex
                    _uiState.update { state ->
                        // If a filter tap raced the background preparation,
                        // apply that newer choice to this same Room snapshot.
                        val current = if (state.activeFilter == prepared.requestedFilter) {
                            prepared
                        } else {
                            prepareArticleList(
                                articles = prepared.allArticles,
                                feeds = prepared.feeds,
                                tags = prepared.tags,
                                requestedFilter = state.activeFilter,
                                existingSearchIndex = prepared.searchIndex,
                            )
                        }
                        val search = if (state.search.isActive) {
                            state.search.copy(
                                results = searchResults(state.search.query, current.allArticles),
                            )
                        } else {
                            state.search
                        }
                        state.copy(
                            isLoading = false,
                            loadFailed = false,
                            allArticles = current.allArticles,
                            articles = current.articles,
                            feeds = current.feeds,
                            tags = current.tags,
                            hasFeeds = current.feeds.isNotEmpty(),
                            activeFilter = current.effectiveFilter,
                            search = search,
                        )
                    }
                    maybeAutoRefresh(prepared.feeds.isNotEmpty())
                }
        }
    }

    private fun prepareArticleList(
        articles: List<ArticleListItem>,
        feeds: List<Feed>,
        tags: List<Tag>,
        requestedFilter: ArticleFilter,
        existingSearchIndex: ArticleSearchIndex? = null,
    ): PreparedArticleList {
        // Pruning only ids that no longer exist keeps the unread criterion.
        val existingFeedIds = feeds.map { it.id }.toSet()
        val existingTagIds = tags.map { it.id }.toSet()
        val effectiveFilter = requestedFilter.copy(
            feedId = requestedFilter.feedId?.takeIf { it in existingFeedIds },
            tagIds = requestedFilter.tagIds intersect existingTagIds,
        )
        return PreparedArticleList(
            allArticles = articles,
            articles = articles.filter(effectiveFilter::matches),
            feeds = feeds,
            tags = tags,
            requestedFilter = requestedFilter,
            effectiveFilter = effectiveFilter,
            searchIndex = existingSearchIndex ?: ArticleTextSearch.build(articles),
        )
    }

    private fun maybeAutoRefresh(hasFeeds: Boolean) {
        if (autoRefreshStarted) return
        autoRefreshStarted = true
        // Background sync already refreshes feeds on its schedule, so a launch
        // refresh would duplicate that work and the opt-in sync notification.
        if (hasFeeds && !backgroundSyncSettingsStore.load().enabled) refresh()
    }
}

private const val SEARCH_DEBOUNCE_MS = 400L
