package com.kalogsc.feedbil.ui.articles

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.ai.SemanticSearchResult
import com.kalogsc.feedbil.ai.SemanticSearcher
import com.kalogsc.feedbil.data.BackgroundSyncSettingsStore
import com.kalogsc.feedbil.data.FakeRetentionSettingsStore
import com.kalogsc.feedbil.data.FeedRefreshError
import com.kalogsc.feedbil.data.FeedRefreshFailure
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.RefreshSummary
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.data.ArticleRepository
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.articleEntity
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.data.remote.FeedFetchResult
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleFilter
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.domain.model.Tag
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class FakeBackgroundSyncSettingsStore : BackgroundSyncSettingsStore {
    var settings = BackgroundSyncSettings()

    override fun load(): BackgroundSyncSettings = settings

    override fun save(value: BackgroundSyncSettings) {
        settings = value
    }
}

private class FakeSemanticSearcher(
    var result: SemanticSearchResult = SemanticSearchResult.NoVectors,
) : SemanticSearcher {
    var calls = 0
    var lastQuery: String? = null

    override suspend fun search(query: String): SemanticSearchResult {
        calls++
        lastQuery = query
        return result
    }
}

/**
 * Holds each query open and ignores cancellation while waiting, so a test can
 * prove that a stale result is discarded by the ViewModel rather than by
 * coroutine cancellation alone.
 */
private class GatedSemanticSearcher(
    private val results: Map<String, SemanticSearchResult>,
) : SemanticSearcher {
    var calls = 0
    private val gates = mutableMapOf<String, CompletableDeferred<Unit>>()

    override suspend fun search(query: String): SemanticSearchResult {
        calls++
        val gate = gates.getOrPut(query) { CompletableDeferred() }
        withContext(NonCancellable) { gate.await() }
        return results.getValue(query)
    }

    fun release(query: String) {
        gates.getOrPut(query) { CompletableDeferred() }.complete(Unit)
    }
}

@RunWith(RobolectricTestRunner::class)
class ArticleListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val database: FeedbilDatabase = createInMemoryDatabase(testContext())
    private val feedRepository = FeedRepository(database.feedDao()) { NOW }
    private val articleRepository = ArticleRepository(
        database,
        clock = { NOW },
        retentionSettings = FakeRetentionSettingsStore(),
    )
    private val tagRepository = TagRepository(database, kotlin.random.Random(7))

    private val backgroundSyncSettingsStore = FakeBackgroundSyncSettingsStore()
    private val fakeSemanticSearcher = FakeSemanticSearcher()
    private var semanticSearcher: SemanticSearcher = fakeSemanticSearcher
    private var searchIndexCalls = 0
    private var lastSearchIndexForce: Boolean? = null

    private var refreshCalls = 0
    private var refreshAction: suspend () -> RefreshSummary = {
        RefreshSummary(feedCount = 0, newArticleCount = 0, failures = emptyList())
    }
    private var observeList: () -> Flow<Pair<List<ArticleListItem>, List<Feed>>> = {
        combine(
            articleRepository.observeAllWithFeed(),
            feedRepository.observeAll(),
        ) { articles, feeds -> articles to feeds }
    }

    private fun viewModel(): ArticleListViewModel = ArticleListViewModel(
        articleRepository = articleRepository,
        feedRepository = feedRepository,
        tagRepository = tagRepository,
        backgroundSyncSettingsStore = backgroundSyncSettingsStore,
        refreshAll = {
            refreshCalls += 1
            refreshAction()
        },
        semanticSearcher = semanticSearcher,
        ensureSearchIndex = { force ->
            searchIndexCalls += 1
            lastSearchIndexForce = force
        },
        semanticDebounceMillis = 0,
        observeList = { observeList() },
    )

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `an empty app has no articles and does not auto refresh`() = runBlocking {
        val viewModel = viewModel()

        val state = viewModel.awaitState { !it.isLoading }

        assertFalse(state.hasFeeds)
        assertTrue(state.articles.isEmpty())
        assertEquals(ArticleFilter.All, state.activeFilter)
        assertEquals(0, refreshCalls)
    }

    @Test
    fun `stored articles are observed and the launch refresh runs once`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        database.articleDao().insertAll(
            listOf(articleEntity(feedId = feed.id, link = "https://example.com/one", publishedAt = NOW)),
        )

        // The counter is test-side state, not part of UiState: signalling it
        // explicitly avoids waiting for an emission that equality may suppress.
        val refreshStarted = CompletableDeferred<Unit>()
        refreshAction = {
            refreshStarted.complete(Unit)
            RefreshSummary(feedCount = 1, newArticleCount = 0, failures = emptyList())
        }
        val viewModel = viewModel()
        val state = viewModel.awaitState {
            !it.isLoading && !it.isRefreshing && it.articles.size == 1
        }
        withTimeout(AWAIT_TIMEOUT_MS) { refreshStarted.await() }

        assertEquals("Example", state.articles.single().feedName)
        assertEquals("https://example.com/one", state.articles.single().article.link)
        assertEquals(1, refreshCalls)

        database.articleDao().insertAll(
            listOf(articleEntity(feedId = feed.id, link = "https://example.com/two", publishedAt = NOW + 1)),
        )
        val updated = viewModel.awaitState { it.articles.size == 2 }

        assertEquals(2, updated.articles.size)
        assertEquals(1, refreshCalls)
    }

    @Test
    fun `enabled background sync skips the launch refresh but keeps manual refresh`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        // A fixed feed list removes Room emission timing from this assertion.
        observeList = { flowOf(emptyList<ArticleListItem>() to listOf(feed)) }
        backgroundSyncSettingsStore.settings = BackgroundSyncSettings(enabled = true)

        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading }

        assertEquals(0, refreshCalls)

        viewModel.refresh()

        assertEquals(1, refreshCalls)
    }

    @Test
    fun `manual refresh runs again and reports per-feed failures`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        // A fixed feed list removes Room emission timing from the launch refresh,
        // so the manual refresh cannot overlap it.
        observeList = { flowOf(emptyList<ArticleListItem>() to listOf(feed)) }
        val launchRefresh = CompletableDeferred<Unit>()
        refreshAction = {
            launchRefresh.complete(Unit)
            RefreshSummary(feedCount = 1, newArticleCount = 0, failures = emptyList())
        }
        val viewModel = viewModel()
        withTimeout(AWAIT_TIMEOUT_MS) { launchRefresh.await() }
        viewModel.awaitState { !it.isLoading && !it.isRefreshing }

        val failure = FeedRefreshFailure(
            feedId = 1,
            feedName = "Example",
            reason = FeedRefreshError.Fetch(FeedFetchResult.Network),
        )
        refreshAction = {
            RefreshSummary(feedCount = 1, newArticleCount = 0, failures = listOf(failure))
        }

        viewModel.refresh()

        val state = viewModel.awaitState { it.failures.isNotEmpty() }
        assertEquals(listOf(failure), state.failures)
        assertEquals(2, refreshCalls)

        viewModel.dismissRefreshFailure()
        assertTrue(viewModel.awaitState { it.failures.isEmpty() }.failures.isEmpty())
    }

    @Test
    fun `the initial state is loading until the first emission`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        observeList = {
            flow {
                gate.await()
                emit(emptyList<ArticleListItem>() to emptyList<Feed>())
            }
        }

        val viewModel = viewModel()
        val initial = viewModel.uiState.value
        assertTrue(initial.isLoading)
        assertFalse(initial.loadFailed)

        gate.complete(Unit)
        val loaded = viewModel.awaitState { !it.isLoading }
        assertFalse(loaded.loadFailed)
        assertEquals(0, refreshCalls)
    }

    @Test
    fun `a database load failure sets loadFailed and retryLoad recovers`() = runBlocking {
        var shouldFail = true
        observeList = {
            if (shouldFail) {
                flow<Pair<List<ArticleListItem>, List<Feed>>> { error("Database unavailable") }
            } else {
                flowOf(emptyList<ArticleListItem>() to emptyList<Feed>())
            }
        }
        val viewModel = viewModel()

        val failed = viewModel.awaitState { it.loadFailed }
        assertTrue(failed.loadFailed)
        assertFalse(failed.isLoading)

        shouldFail = false
        viewModel.retryLoad()

        val recovered = viewModel.awaitState { !it.isLoading && !it.loadFailed }
        assertTrue(recovered.articles.isEmpty())
        assertFalse(recovered.hasFeeds)
        assertEquals(0, refreshCalls)
    }

    @Test
    fun `a failed refresh sets the generic error state`() = runBlocking {
        feedRepository.add("Example", "https://example.com/rss")
        refreshAction = { error("Unexpected") }
        val viewModel = viewModel()

        val state = viewModel.awaitState { it.refreshFailed }

        assertTrue(state.refreshFailed)
        assertFalse(state.isRefreshing)
    }

    @Test
    fun `manual taps during a refresh do not start another one`() = runBlocking {
        feedRepository.add("Example", "https://example.com/rss")
        val gate = CompletableDeferred<Unit>()
        refreshAction = {
            gate.await()
            RefreshSummary(feedCount = 1, newArticleCount = 0, failures = emptyList())
        }
        val viewModel = viewModel()
        viewModel.awaitState { it.isRefreshing }

        viewModel.refresh()
        viewModel.refresh()

        assertEquals(1, refreshCalls)
        gate.complete(Unit)
        assertFalse(viewModel.awaitState { !it.isRefreshing }.isRefreshing)
    }

    @Test
    fun `selecting a feed filters the list and clearing restores it`() = runBlocking {
        val first = feedRepository.add("First", "https://example.com/first")
        val second = feedRepository.add("Second", "https://example.com/second")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = first.id, link = "https://example.com/one", publishedAt = NOW),
                articleEntity(feedId = second.id, link = "https://example.com/two", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        val loaded = viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }

        assertEquals(listOf("First", "Second"), loaded.feeds.map { it.name })

        viewModel.selectFeed(second.id)
        val filtered = viewModel.awaitState { it.activeFilter.feedId != null }
        assertEquals(1, filtered.articles.size)
        assertEquals(second.id, filtered.articles.single().article.feedId)
        assertEquals(2, filtered.allArticles.size)
        assertTrue(filtered.activeFilter.feedId != null)

        viewModel.clearFilter()
        val cleared = viewModel.awaitState { it.activeFilter == ArticleFilter.All }
        assertEquals(2, cleared.articles.size)
    }

    @Test
    fun `a filter survives a refresh`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        database.articleDao().insertAll(
            listOf(articleEntity(feedId = feed.id, link = "https://example.com/one", publishedAt = NOW)),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing }
        viewModel.selectFeed(feed.id)

        viewModel.refresh()

        val state = viewModel.awaitState { !it.isRefreshing }
        assertTrue(state.activeFilter.feedId != null)
        assertEquals(1, state.articles.size)
    }

    @Test
    fun `deleting the selected feed clears the filter`() = runBlocking {
        val first = feedRepository.add("First", "https://example.com/first")
        val second = feedRepository.add("Second", "https://example.com/second")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = first.id, link = "https://example.com/one", publishedAt = NOW),
                articleEntity(feedId = second.id, link = "https://example.com/two", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }
        viewModel.selectFeed(first.id)
        viewModel.awaitState { it.articles.size == 1 }

        feedRepository.delete(first.id)

        val state = viewModel.awaitState {
            it.activeFilter == ArticleFilter.All && it.feeds.size == 1 && it.articles.size == 1
        }
        assertEquals(1, state.articles.size)
        assertEquals(second.id, state.articles.single().article.feedId)
    }

    @Test
    fun `deleting a filtered feed keeps the unread criterion`() = runBlocking {
        val first = feedRepository.add("First", "https://example.com/first")
        val second = feedRepository.add("Second", "https://example.com/second")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = first.id, link = "https://example.com/one", publishedAt = NOW),
                articleEntity(feedId = second.id, link = "https://example.com/two", publishedAt = NOW),
                articleEntity(
                    feedId = second.id,
                    link = "https://example.com/read",
                    publishedAt = NOW,
                    lastReadAt = NOW,
                ),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 3 }
        viewModel.selectFeed(first.id)
        viewModel.toggleUnread()
        viewModel.awaitState { it.activeFilter.feedId == first.id && it.unreadOnly }

        feedRepository.delete(first.id)

        // combine() can emit old articles with the new feed list for one frame;
        // wait for a consistent snapshot before asserting the row count.
        val state = viewModel.awaitState {
            it.activeFilter == ArticleFilter(unreadOnly = true) &&
                it.feeds.size == 1 &&
                it.articles.size == 1
        }
        assertEquals(ArticleFilter(unreadOnly = true), state.activeFilter)
        assertEquals(second.id, state.articles.single().article.feedId)
    }

    @Test
    fun `a filter chosen while loading is applied to the first emission`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val items = listOf(
            articleItem(id = 1, feedId = 10),
            articleItem(id = 2, feedId = 20),
        )
        val feeds = listOf(Feed(id = 10, name = "Ten", url = "https://example.com/ten", addedAt = NOW))
        observeList = {
            flow {
                gate.await()
                emit(items to feeds)
            }
        }
        val viewModel = viewModel()

        viewModel.selectFeed(10)
        gate.complete(Unit)

        val state = viewModel.awaitState { !it.isLoading }
        assertEquals(1, state.articles.size)
        assertEquals(10L, state.articles.single().article.feedId)
    }

    @Test
    fun `a filter survives retryLoad`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        database.articleDao().insertAll(
            listOf(articleEntity(feedId = feed.id, link = "https://example.com/one", publishedAt = NOW)),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing }
        viewModel.selectFeed(feed.id)

        viewModel.retryLoad()

        val state = viewModel.awaitState {
            !it.isLoading && it.activeFilter.feedId != null && it.articles.size == 1
        }
        assertTrue(state.activeFilter.feedId != null)
    }

    @Test
    fun `selecting another feed replaces the active filter`() = runBlocking {
        val first = feedRepository.add("First", "https://example.com/first")
        val second = feedRepository.add("Second", "https://example.com/second")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = first.id, link = "https://example.com/one", publishedAt = NOW),
                articleEntity(feedId = second.id, link = "https://example.com/two", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }

        viewModel.selectFeed(first.id)
        viewModel.awaitState {
            it.articles.singleOrNull()?.article?.feedId == first.id
        }
        viewModel.selectFeed(second.id)

        val state = viewModel.awaitState {
            it.articles.singleOrNull()?.article?.feedId == second.id
        }
        assertEquals(ArticleFilter(feedId = second.id), state.activeFilter)
    }

    @Test
    fun `articles arriving while filtered update only the visible feed`() = runBlocking {
        val first = feedRepository.add("First", "https://example.com/first")
        val second = feedRepository.add("Second", "https://example.com/second")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = first.id, link = "https://example.com/one", publishedAt = NOW),
                articleEntity(feedId = second.id, link = "https://example.com/two", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }
        viewModel.selectFeed(first.id)

        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = first.id, link = "https://example.com/three", publishedAt = NOW + 1),
                articleEntity(feedId = second.id, link = "https://example.com/four", publishedAt = NOW + 1),
            ),
        )

        val state = viewModel.awaitState { it.allArticles.size == 4 && it.articles.size == 2 }
        assertTrue(state.articles.all { it.article.feedId == first.id })
    }

    @Test
    fun `tags are observed and toggling one filters the list`() = runBlocking {
        val tagged = feedRepository.add("Tagged", "https://tagged.example.com/rss")
        val plain = feedRepository.add("Plain", "https://plain.example.com/rss")
        val tech = tagRepository.create("Tech")
        tagRepository.setFeedTags(tagged.id, setOf(tech.id))
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = tagged.id, link = "https://tagged.example.com/one", publishedAt = NOW),
                articleEntity(feedId = plain.id, link = "https://plain.example.com/one", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        val loaded = viewModel.awaitState {
            !it.isLoading && !it.isRefreshing && it.tags.size == 1 && it.articles.size == 2
        }
        assertEquals(listOf(tech), loaded.tags)

        viewModel.toggleTag(tech.id)

        val filtered = viewModel.awaitState { it.activeFilter.tagIds.isNotEmpty() }
        assertEquals(setOf(tech.id), filtered.selectedTagIds)
        assertEquals(tagged.id, filtered.articles.single().article.feedId)

        viewModel.toggleTag(tech.id)

        val cleared = viewModel.awaitState { it.activeFilter == ArticleFilter.All }
        assertTrue(cleared.selectedTagIds.isEmpty())
        assertEquals(2, cleared.articles.size)
    }

    @Test
    fun `assigning tags while observing updates the visible list`() = runBlocking {
        val tagged = feedRepository.add("Tagged", "https://tagged.example.com/rss")
        val plain = feedRepository.add("Plain", "https://plain.example.com/rss")
        val tech = tagRepository.create("Tech")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = tagged.id, link = "https://tagged.example.com/one", publishedAt = NOW),
                articleEntity(feedId = plain.id, link = "https://plain.example.com/one", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }
        viewModel.toggleTag(tech.id)
        assertTrue(viewModel.awaitState { it.activeFilter.tagIds.isNotEmpty() }.articles.isEmpty())

        tagRepository.setFeedTags(tagged.id, setOf(tech.id))

        val filtered = viewModel.awaitState { it.articles.size == 1 }
        assertEquals(tagged.id, filtered.articles.single().article.feedId)
        assertEquals(
            listOf(tech),
            filtered.allArticles.first { it.article.feedId == tagged.id }.tags,
        )
    }

    @Test
    fun `deleting a selected tag drops it from the active filter`() = runBlocking {
        val feed = feedRepository.add("Tagged", "https://tagged.example.com/rss")
        val tech = tagRepository.create("Tech")
        tagRepository.setFeedTags(feed.id, setOf(tech.id))
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && it.tags.size == 1 }
        viewModel.toggleTag(tech.id)
        viewModel.awaitState { it.activeFilter.tagIds == setOf(tech.id) }

        tagRepository.delete(tech.id)

        val cleared = viewModel.awaitState { it.selectedTagIds.isEmpty() }
        assertEquals(emptySet<Long>(), cleared.selectedTagIds)
    }

    @Test
    fun `several selected tags combine as AND`() = runBlocking {
        val both = feedRepository.add("Both", "https://both.example.com/rss")
        val techOnly = feedRepository.add("Tech", "https://tech.example.com/rss")
        val tech = tagRepository.create("Tech")
        val news = tagRepository.create("News")
        tagRepository.setFeedTags(both.id, setOf(tech.id, news.id))
        tagRepository.setFeedTags(techOnly.id, setOf(tech.id))
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = both.id, link = "https://both.example.com/one", publishedAt = NOW),
                articleEntity(feedId = techOnly.id, link = "https://tech.example.com/one", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }

        viewModel.toggleTag(tech.id)
        assertEquals(2, viewModel.awaitState { it.articles.size == 2 }.articles.size)

        viewModel.toggleTag(news.id)

        val narrowed = viewModel.awaitState { it.articles.size == 1 }
        assertEquals(both.id, narrowed.articles.single().article.feedId)
    }

    @Test
    fun `the first tag cancels a feed filter and picking a feed clears tags`() = runBlocking {
        val first = feedRepository.add("First", "https://first.example.com/rss")
        val second = feedRepository.add("Second", "https://second.example.com/rss")
        val tech = tagRepository.create("Tech")
        tagRepository.setFeedTags(first.id, setOf(tech.id))
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = first.id, link = "https://first.example.com/one", publishedAt = NOW),
                articleEntity(feedId = second.id, link = "https://second.example.com/one", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }

        viewModel.selectFeed(second.id)
        viewModel.awaitState { it.activeFilter.feedId != null }
        viewModel.toggleTag(tech.id)
        val tagged = viewModel.awaitState { it.activeFilter.tagIds.isNotEmpty() }
        assertTrue(tagged.selectedTagIds == setOf(tech.id))

        viewModel.selectFeed(second.id)

        val byFeed = viewModel.awaitState { it.activeFilter.feedId != null }
        assertTrue(byFeed.selectedTagIds.isEmpty())
    }

    @Test
    fun `a tag filter survives a refresh and the accordion toggles separately`() = runBlocking {
        val feed = feedRepository.add("Tagged", "https://tagged.example.com/rss")
        val tech = tagRepository.create("Tech")
        tagRepository.setFeedTags(feed.id, setOf(tech.id))
        database.articleDao().insertAll(
            listOf(articleEntity(feedId = feed.id, link = "https://tagged.example.com/one", publishedAt = NOW)),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing }
        viewModel.toggleTag(tech.id)
        viewModel.awaitState { it.activeFilter.tagIds.isNotEmpty() }

        viewModel.toggleTagsExpanded()
        assertTrue(viewModel.awaitState { it.tagsExpanded }.tagsExpanded)
        viewModel.refresh()

        val state = viewModel.awaitState { !it.isRefreshing }
        assertTrue(state.activeFilter.tagIds.isNotEmpty())
        assertTrue(state.tagsExpanded)
    }

    @Test
    fun `toggling unread filters to never-opened articles and off restores all`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/unread", publishedAt = NOW),
                articleEntity(
                    feedId = feed.id,
                    link = "https://example.com/read",
                    publishedAt = NOW,
                    lastReadAt = NOW,
                ),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }

        viewModel.toggleUnread()

        val filtered = viewModel.awaitState { it.unreadOnly && it.articles.size == 1 }
        assertEquals("https://example.com/unread", filtered.articles.single().article.link)
        assertEquals(ArticleFilter(unreadOnly = true), filtered.activeFilter)

        viewModel.toggleUnread()

        val cleared = viewModel.awaitState { !it.unreadOnly && it.activeFilter == ArticleFilter.All }
        assertEquals(2, cleared.articles.size)
    }

    @Test
    fun `unread combines with tags as AND`() = runBlocking {
        val tagged = feedRepository.add("Tagged", "https://tagged.example.com/rss")
        val plain = feedRepository.add("Plain", "https://plain.example.com/rss")
        val tech = tagRepository.create("Tech")
        tagRepository.setFeedTags(tagged.id, setOf(tech.id))
        database.articleDao().insertAll(
            listOf(
                articleEntity(
                    feedId = tagged.id,
                    link = "https://tagged.example.com/tagged-unread",
                    publishedAt = NOW,
                ),
                articleEntity(
                    feedId = tagged.id,
                    link = "https://tagged.example.com/tagged-read",
                    publishedAt = NOW,
                    lastReadAt = NOW,
                ),
                articleEntity(feedId = plain.id, link = "https://plain.example.com/unread", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 3 }

        viewModel.toggleTag(tech.id)
        viewModel.awaitState { it.articles.size == 2 }
        viewModel.toggleUnread()

        val narrowed = viewModel.awaitState { it.unreadOnly && it.articles.size == 1 }
        assertEquals("https://tagged.example.com/tagged-unread", narrowed.articles.single().article.link)
        assertEquals(setOf(tech.id), narrowed.activeFilter.tagIds)
    }

    @Test
    fun `unread combines with a feed filter and survives feed changes`() = runBlocking {
        val first = feedRepository.add("First", "https://first.example.com/rss")
        val second = feedRepository.add("Second", "https://second.example.com/rss")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = first.id, link = "https://first.example.com/one", publishedAt = NOW),
                articleEntity(
                    feedId = second.id,
                    link = "https://second.example.com/one",
                    publishedAt = NOW,
                    lastReadAt = NOW,
                ),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }

        viewModel.selectFeed(first.id)
        viewModel.awaitState { it.activeFilter.feedId == first.id }
        viewModel.toggleUnread()

        val combined = viewModel.awaitState { it.activeFilter.feedId == first.id && it.unreadOnly }
        assertEquals(ArticleFilter(feedId = first.id, unreadOnly = true), combined.activeFilter)
        assertTrue(combined.selectedTagIds.isEmpty())

        viewModel.toggleUnread()
        val feedOnly = viewModel.awaitState { it.activeFilter.feedId == first.id && !it.unreadOnly }
        assertEquals(ArticleFilter(feedId = first.id), feedOnly.activeFilter)

        viewModel.toggleUnread()
        viewModel.awaitState { it.unreadOnly }
        viewModel.selectFeed(second.id)
        val otherFeed = viewModel.awaitState { it.activeFilter.feedId == second.id }
        assertTrue(otherFeed.unreadOnly)

        val tech = tagRepository.create("Tech")
        viewModel.toggleTag(tech.id)
        val tagged = viewModel.awaitState { it.activeFilter.tagIds.isNotEmpty() }
        assertEquals(null, tagged.activeFilter.feedId)
        assertTrue(tagged.unreadOnly)

        viewModel.clearFilter()
        val cleared = viewModel.awaitState { it.activeFilter == ArticleFilter.All }
        assertFalse(cleared.unreadOnly)
    }

    @Test
    fun `selecting a feed clears tags but keeps unread`() = runBlocking {
        val feed = feedRepository.add("Tagged", "https://tagged.example.com/rss")
        val tech = tagRepository.create("Tech")
        tagRepository.setFeedTags(feed.id, setOf(tech.id))
        database.articleDao().insertAll(
            listOf(articleEntity(feedId = feed.id, link = "https://tagged.example.com/one", publishedAt = NOW)),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 1 }

        viewModel.toggleTag(tech.id)
        viewModel.toggleUnread()
        viewModel.awaitState { it.activeFilter.tagIds.isNotEmpty() && it.unreadOnly }

        viewModel.selectFeed(feed.id)

        val state = viewModel.awaitState { it.activeFilter.feedId == feed.id }
        assertTrue(state.unreadOnly)
        assertTrue(state.selectedTagIds.isEmpty())
        assertEquals(ArticleFilter(feedId = feed.id, unreadOnly = true), state.activeFilter)
    }

    @Test
    fun `marking an article read removes it from a feed and unread filtered list`() = runBlocking {
        // Uses the same re-emission path as the unread-only test below, but the
        // combined filter must also survive the update.
        val feed = feedRepository.add("Example", "https://example.com/rss")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/one", publishedAt = NOW),
                articleEntity(feedId = feed.id, link = "https://example.com/two", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }
        viewModel.selectFeed(feed.id)
        viewModel.toggleUnread()
        viewModel.awaitState { it.unreadOnly && it.articles.size == 2 }

        articleRepository.markRead(viewModel.uiState.value.articles.first().article.id)

        val remaining = viewModel.awaitState { it.unreadOnly && it.articles.size == 1 }
        assertEquals(feed.id, remaining.activeFilter.feedId)
        assertEquals(2, remaining.allArticles.size)
    }

    @Test
    fun `marking an article read removes it from the unread-filtered list`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/one", publishedAt = NOW),
                articleEntity(feedId = feed.id, link = "https://example.com/two", publishedAt = NOW),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }
        viewModel.toggleUnread()
        viewModel.awaitState { it.unreadOnly && it.articles.size == 2 }

        articleRepository.markRead(viewModel.uiState.value.articles.first().article.id)

        val remaining = viewModel.awaitState { it.unreadOnly && it.articles.size == 1 }
        assertEquals(2, remaining.allArticles.size)
    }

    @Test
    fun `search finds articles across feeds even with a feed filter active`() = runBlocking {
        val first = feedRepository.add("First", "https://first.example.com/rss")
        val second = feedRepository.add("Second", "https://second.example.com/rss")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = first.id, link = "https://first.example.com/one", publishedAt = NOW)
                    .copy(title = "Juros sobem", description = "Mercado reage"),
                articleEntity(feedId = second.id, link = "https://second.example.com/one", publishedAt = NOW)
                    .copy(title = "Outro assunto", description = "Inflação e juros"),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }
        viewModel.selectFeed(first.id)
        viewModel.awaitState { it.articles.size == 1 }

        viewModel.openSearch()
        viewModel.updateSearchQuery("juros")

        val state = viewModel.awaitState {
            it.search.query == "juros" && it.search.results.size == 2
        }
        assertEquals(2, state.search.results.size)
        assertTrue(state.search.results.any { it.article.feedId == second.id })
        assertEquals(1, state.search.results.count { it.article.feedId == first.id })
    }

    @Test
    fun `semantic matches are merged after the text pass`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        val textId = database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/economia", publishedAt = NOW)
                    .copy(title = "Economia local", description = null),
            ),
        ).single()
        val relatedId = database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/selic", publishedAt = NOW - 1)
                    .copy(title = "Copom eleva a Selic", description = null),
            ),
        ).single()
        fakeSemanticSearcher.result = SemanticSearchResult.Ranked(
            similarities = mapOf(
                textId to 0.0,
                relatedId to 1.0,
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }

        viewModel.openSearch()
        viewModel.updateSearchQuery("economia")

        val state = viewModel.awaitState { it.search.results.size == 2 }
        assertEquals(listOf(textId, relatedId), state.search.results.map { it.article.id })
        assertEquals("economia", fakeSemanticSearcher.lastQuery)
        assertEquals(1, fakeSemanticSearcher.calls)
        assertFalse(state.search.isSemanticLoading)
    }

    @Test
    fun `stopword-only queries never start the semantic pass`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        database.articleDao().insertAll(
            listOf(articleEntity(feedId = feed.id, link = "https://example.com/one", publishedAt = NOW)),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 1 }

        viewModel.openSearch()
        viewModel.updateSearchQuery("de")

        assertTrue(viewModel.awaitState { it.search.query == "de" }.search.results.isEmpty())
        assertEquals(0, fakeSemanticSearcher.calls)
    }

    @Test
    fun `closing search clears the query and results`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/one", publishedAt = NOW)
                    .copy(title = "Juros"),
            ),
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 1 }
        viewModel.openSearch()
        viewModel.updateSearchQuery("juros")
        viewModel.awaitState { it.search.results.size == 1 }

        viewModel.closeSearch()

        val state = viewModel.awaitState { !it.search.isActive }
        assertTrue(state.search.query.isEmpty())
        assertTrue(state.search.results.isEmpty())
        assertEquals(1, state.articles.size)
    }

    @Test
    fun `a successful refresh starts the index backfill`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        observeList = { flowOf(emptyList<ArticleListItem>() to listOf(feed)) }
        backgroundSyncSettingsStore.settings = BackgroundSyncSettings(enabled = true)
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing }

        viewModel.refresh()

        assertEquals(1, searchIndexCalls)
        assertEquals(true, lastSearchIndexForce)
    }

    @Test
    fun `a stale semantic result cannot overwrite a newer query`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        val jurosId = database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/juros", publishedAt = NOW)
                    .copy(title = "Juros altos", description = null),
            ),
        ).single()
        val selicId = database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/selic", publishedAt = NOW - 1)
                    .copy(title = "Selic sobe", description = null),
            ),
        ).single()
        val otherId = database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/other", publishedAt = NOW - 2)
                    .copy(title = "Outro assunto", description = null),
            ),
        ).single()
        val gated = GatedSemanticSearcher(
            results = mapOf(
                "juros" to SemanticSearchResult.Ranked(
                    mapOf(jurosId to 1.0, otherId to 1.0),
                ),
                "selic" to SemanticSearchResult.Ranked(
                    mapOf(selicId to 1.0, otherId to 1.0),
                ),
            ),
        )
        semanticSearcher = gated
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 3 }
        viewModel.openSearch()
        viewModel.updateSearchQuery("juros")
        withTimeout(AWAIT_TIMEOUT_MS) { while (gated.calls < 1) yield() }

        viewModel.updateSearchQuery("selic")
        withTimeout(AWAIT_TIMEOUT_MS) { while (gated.calls < 2) yield() }

        // The old pass ignores cancellation; its result must be dropped by the
        // query guard instead of replacing the current "selic" results.
        gated.release("juros")
        val afterStale = viewModel.uiState.value.search
        assertEquals("selic", afterStale.query)
        assertTrue(afterStale.results.none { it.article.id == jurosId })

        gated.release("selic")
        val state = viewModel.awaitState {
            it.search.results.map { item -> item.article.id } == listOf(selicId, otherId)
        }
        assertFalse(state.search.isSemanticLoading)
    }

    @Test
    fun `a failed semantic pass keeps the text results`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/juros", publishedAt = NOW)
                    .copy(title = "Juros altos", description = null),
            ),
        )
        fakeSemanticSearcher.result = SemanticSearchResult.Failed(
            com.kalogsc.feedbil.ai.EmbeddingFailure.INFERENCE_FAILED,
        )
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 1 }
        viewModel.openSearch()
        viewModel.updateSearchQuery("juros")
        withTimeout(AWAIT_TIMEOUT_MS) { while (fakeSemanticSearcher.calls == 0) yield() }

        val state = viewModel.awaitState { !it.search.isSemanticLoading }
        assertEquals(1, state.search.results.size)
        assertEquals("Juros altos", state.search.results.single().article.title)
    }

    @Test
    fun `a completed backfill retries the active text-only query`() = runBlocking {
        val feed = feedRepository.add("Example", "https://example.com/rss")
        val textId = database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/economia", publishedAt = NOW)
                    .copy(title = "Economia local", description = null),
            ),
        ).single()
        val relatedId = database.articleDao().insertAll(
            listOf(
                articleEntity(feedId = feed.id, link = "https://example.com/selic", publishedAt = NOW - 1)
                    .copy(title = "Copom eleva a Selic", description = null),
            ),
        ).single()
        fakeSemanticSearcher.result = SemanticSearchResult.NoVectors
        backgroundSyncSettingsStore.settings = BackgroundSyncSettings(enabled = true)
        val viewModel = viewModel()
        viewModel.awaitState { !it.isLoading && !it.isRefreshing && it.articles.size == 2 }
        viewModel.openSearch()
        viewModel.updateSearchQuery("economia")
        withTimeout(AWAIT_TIMEOUT_MS) { while (fakeSemanticSearcher.calls == 0) yield() }
        viewModel.awaitState { !it.search.isSemanticLoading && it.search.results.size == 1 }

        fakeSemanticSearcher.result = SemanticSearchResult.Ranked(
            mapOf(textId to 0.0, relatedId to 1.0),
        )
        viewModel.ensureSearchIndexed()

        val state = viewModel.awaitState { it.search.results.size == 2 }
        assertEquals(listOf(textId, relatedId), state.search.results.map { it.article.id })
        assertEquals(1, searchIndexCalls)
    }

    private fun articleItem(id: Long, feedId: Long) = ArticleListItem(
        article = Article(
            id = id,
            feedId = feedId,
            guid = null,
            link = "https://example.com/$id",
            title = "Title $id",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = NOW,
        ),
        feedName = "Feed $feedId",
    )

    private suspend fun ArticleListViewModel.awaitState(
        predicate: (ArticleListUiState) -> Boolean,
    ): ArticleListUiState = withTimeout(AWAIT_TIMEOUT_MS) { uiState.first(predicate) }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val AWAIT_TIMEOUT_MS = 5_000L
    }
}
