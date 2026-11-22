package com.kalogsc.feedbil.ui.articles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.data.ArticleRepository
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
    val selectedTagIds: Set<Long> = emptySet(),
    /** Whether the "Não vistos" chip is active; combines with [selectedTagIds]. */
    val unreadOnly: Boolean = false,
    val activeFilter: ArticleFilter = ArticleFilter.All,
    val hasFeeds: Boolean = false,
    val isRefreshing: Boolean = false,
    val failures: List<FeedRefreshFailure> = emptyList(),
    val refreshFailed: Boolean = false,
)

/**
 * Observes the combined article list and refreshes feeds once when the app
 * launches. After that the only refresh trigger is the user's explicit action.
 *
 * [observeList] defaults to the repositories' combined flow and can be
 * substituted in tests to drive loading and database-failure states.
 */
class ArticleListViewModel(
    private val articleRepository: ArticleRepository,
    private val feedRepository: FeedRepository,
    private val tagRepository: TagRepository,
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

    /** Manual refresh; also used once for the automatic launch refresh. */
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

    /** Narrows the list to one feed and drops any tag or unread selection. */
    fun selectFeed(feedId: Long) {
        _uiState.update { state ->
            state.copy(selectedTagIds = emptySet(), unreadOnly = false)
                .withFilter(ArticleFilter.ByFeed(feedId))
        }
    }

    /** Shows or hides the tag accordion without changing the active filter. */
    fun toggleTagsExpanded() {
        _uiState.update { it.copy(tagsExpanded = !it.tagsExpanded) }
    }

    /**
     * Toggles one tag. The first selection cancels a feed filter; removing the
     * last tag returns to the unfiltered list unless "Não vistos" is active.
     * Several tags combine as AND.
     */
    fun toggleTag(tagId: Long) {
        _uiState.update { state ->
            val selected = if (tagId in state.selectedTagIds) {
                state.selectedTagIds - tagId
            } else {
                state.selectedTagIds + tagId
            }
            state.copy(selectedTagIds = selected)
                .withFilter(filterFor(selected, state.unreadOnly))
        }
    }

    /**
     * Toggles the unread-only criterion while keeping any selected tags, so
     * "Não vistos" combines with them as AND. The first press also cancels a
     * feed filter, like the first tag press does.
     */
    fun toggleUnread() {
        _uiState.update { state ->
            val unreadOnly = !state.unreadOnly
            state.copy(unreadOnly = unreadOnly)
                .withFilter(filterFor(state.selectedTagIds, unreadOnly))
        }
    }

    /** Returns to the unfiltered combined list. */
    fun clearFilter() {
        _uiState.update { state ->
            state.copy(selectedTagIds = emptySet(), unreadOnly = false)
                .withFilter(ArticleFilter.All)
        }
    }

    /** No criteria means no filter; tags and unread otherwise combine as AND. */
    private fun filterFor(tagIds: Set<Long>, unreadOnly: Boolean): ArticleFilter =
        if (tagIds.isEmpty() && !unreadOnly) {
            ArticleFilter.All
        } else {
            ArticleFilter.ByTags(tagIds, unreadOnly)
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
                        // A deleted feed must not leave the list stuck on an
                        // empty filter the user can no longer see in the menu.
                        val activeFilter = state.activeFilter
                        val effectiveFilter = if (
                            activeFilter is ArticleFilter.ByFeed &&
                            feeds.none { feed -> feed.id == activeFilter.feedId }
                        ) {
                            ArticleFilter.All
                        } else {
                            activeFilter
                        }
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
        if (hasFeeds) refresh()
    }
}
