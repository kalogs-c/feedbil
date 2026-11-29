package com.kalogsc.feedbil.ui.articles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
) {
    /** Chips are selected by reading the filter, so there is one source of truth. */
    val selectedTagIds: Set<Long> get() = activeFilter.tagIds
    val unreadOnly: Boolean get() = activeFilter.unreadOnly
}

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

    /** Single place where a filter choice turns into the list shown by the UI. */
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
                .catch {
                    _uiState.update { state -> state.copy(isLoading = false, loadFailed = true) }
                }
                .collect { (articles, feeds, tags) ->
                    _uiState.update { state ->
                        // A deleted feed or tag must not leave the list stuck
                        // on a filter the user can no longer see in the UI.
                        // Pruning only those ids keeps unread intact.
                        val activeFilter = state.activeFilter
                        val existingFeedIds = feeds.map { it.id }.toSet()
                        val existingTagIds = tags.map { it.id }.toSet()
                        val effectiveFilter = activeFilter.copy(
                            feedId = activeFilter.feedId?.takeIf { it in existingFeedIds },
                            tagIds = activeFilter.tagIds intersect existingTagIds,
                        )
                        state.copy(
                            isLoading = false,
                            loadFailed = false,
                            allArticles = articles,
                            feeds = feeds,
                            tags = tags,
                            hasFeeds = feeds.isNotEmpty(),
                        ).withFilter(effectiveFilter)
                    }
                    maybeAutoRefresh(feeds.isNotEmpty())
                }
        }
    }

    private fun maybeAutoRefresh(hasFeeds: Boolean) {
        if (autoRefreshStarted) return
        autoRefreshStarted = true
        // Background sync already refreshes feeds on its schedule, so a launch
        // refresh would duplicate that work and the opt-in sync notification.
        if (hasFeeds && !backgroundSyncSettingsStore.load().enabled) refresh()
    }
}
