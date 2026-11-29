package com.kalogsc.feedbil.ui.articles

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.ai.ArticleSummarizer
import com.kalogsc.feedbil.ai.FakeModelManager
import com.kalogsc.feedbil.ai.FakeSummarizer
import com.kalogsc.feedbil.ai.ModelManager
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.ai.SummaryResult
import com.kalogsc.feedbil.data.ArticleRepository
import com.kalogsc.feedbil.data.FakeRetentionSettingsStore
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.articleEntity
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.feedEntity
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.domain.model.ChapterSource
import com.kalogsc.feedbil.playback.PlaybackSnapshot
import com.kalogsc.feedbil.playback.PodcastPlayer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ArticleDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var database: FeedbilDatabase
    private lateinit var repository: ArticleRepository
    private var feedId = 0L

    @Before
    fun setUp() {
        database = createInMemoryDatabase(testContext())
        repository = ArticleRepository(
            database,
            clock = { NOW },
            retentionSettings = FakeRetentionSettingsStore(),
        )
        feedId = runBlocking { database.feedDao().insert(feedEntity()) }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun viewModel(
        articleId: Long,
        summarizer: ArticleSummarizer? = null,
        modelManager: ModelManager? = null,
        saveSummary: suspend (Long, String) -> Unit = repository::saveSummary,
        player: PodcastPlayer? = null,
        loadChapters: suspend (Long) -> List<Chapter> = { emptyList() },
        loadPlaybackPosition: suspend (Long) -> Long? = { null },
        savePlaybackPosition: suspend (Long, Long) -> Unit = { _, _ -> },
    ) = ArticleDetailViewModel(
        loadArticle = repository::getById,
        markRead = repository::markRead,
        articleId = articleId,
        summarizer = summarizer,
        modelManager = modelManager,
        loadSummary = repository::getSummary,
        saveSummary = saveSummary,
        playbackController = player,
        loadChapters = loadChapters,
        loadPlaybackPosition = loadPlaybackPosition,
        savePlaybackPosition = savePlaybackPosition,
        loadFeedName = { id -> database.feedDao().findById(id)?.name },
    )

    private fun storeArticle(
        lastReadAt: Long? = null,
        link: String = "https://example.com/story",
    ): Long = runBlocking {
        database.articleDao().insertAll(
            listOf(
                articleEntity(
                    feedId = feedId,
                    link = link,
                    publishedAt = NOW,
                    lastReadAt = lastReadAt,
                ),
            ),
        ).single()
    }

    @Test
    fun `loads the article and records when it was opened`() = runBlocking {
        val articleId = storeArticle()
        val viewModel = viewModel(articleId)

        val state = viewModel.awaitState { !it.isLoading }

        assertNotNull(state.article)
        assertEquals("https://example.com/story", state.article?.link)
        assertFalse(state.notFound)
        val stored = awaitReadArticle(articleId)
        assertTrue(stored.isRead)
        assertEquals(NOW, stored.lastReadAt)
    }

    @Test
    fun `loads the current feed name with the article`() = runBlocking {
        // A first article keeps the target article id distinct from the feed id,
        // so a lookup keyed by article id could not pass this test.
        storeArticle(link = "https://example.com/first-story")
        database.feedDao().update(feedId, "Feed renomeado", "https://example.com/rss")
        val articleId = storeArticle()

        val state = viewModel(articleId).awaitState { !it.isLoading }

        assertEquals("Feed renomeado", state.feedName)
    }

    @Test
    fun `a failed feed name lookup does not hide the article`() = runBlocking {
        val articleId = storeArticle()
        val vm = ArticleDetailViewModel(
            loadArticle = repository::getById,
            markRead = {},
            articleId = articleId,
            loadFeedName = { error("Feed unavailable") },
        )

        val state = vm.awaitState { !it.isLoading }

        assertNotNull(state.article)
        assertNull(state.feedName)
        assertFalse(state.loadFailed)
    }

    @Test
    fun `opening again updates the last read time`() = runBlocking {
        val articleId = storeArticle(lastReadAt = NOW - 1_000)

        viewModel(articleId).awaitState { !it.isLoading }

        assertEquals(NOW, awaitReadArticle(articleId).lastReadAt)
    }

    @Test
    fun `a missing article is reported without crashing`() = runBlocking {
        val viewModel = viewModel(999L)

        val state = viewModel.awaitState { !it.isLoading }

        assertTrue(state.notFound)
        assertNull(state.article)
    }

    @Test
    fun `a storage failure is reported without crashing`() = runBlocking {
        val viewModel = ArticleDetailViewModel(
            loadArticle = { error("Storage unavailable") },
            markRead = {},
            articleId = 1L,
        )

        val state = viewModel.awaitState { !it.isLoading }

        assertTrue(state.loadFailed)
        assertNull(state.article)
    }

    @Test
    fun `retry can recover from a failed load`() = runBlocking {
        val articleId = storeArticle()
        var fail = true
        val viewModel = ArticleDetailViewModel(
            loadArticle = { id ->
                if (fail) error("Storage unavailable") else repository.getById(id)
            },
            markRead = {},
            articleId = articleId,
        )
        viewModel.awaitState { !it.isLoading }
        fail = false

        viewModel.retry()

        val state = viewModel.awaitState { !it.isLoading && it.article != null }
        assertEquals(articleId, state.article?.id)
        assertFalse(state.loadFailed)
    }

    @Test
    fun `a failed read write does not hide the article`() = runBlocking {
        val articleId = storeArticle()
        val viewModel = ArticleDetailViewModel(
            loadArticle = repository::getById,
            markRead = { error("Write failed") },
            articleId = articleId,
        )

        val state = viewModel.awaitState { !it.isLoading }

        assertNotNull(state.article)
        assertFalse(state.loadFailed)
    }

    @Test
    fun `a cached summary is restored when the article is opened again`() = runBlocking {
        val articleId = storeArticle()
        repository.saveSummary(articleId, "Resumo persistido")

        viewModel(articleId).awaitState { !it.isLoading }
        // Leaving the screen clears the first ViewModel; coming back creates a new one.
        val reopened = viewModel(articleId)

        assertEquals("Resumo persistido", reopened.awaitState { !it.isLoading }.summary)
    }

    @Test
    fun `a generated summary is stored and shown on the next open`() = runBlocking {
        val articleId = storeArticle()
        val saved = CompletableDeferred<String>()
        val firstOpen = viewModel(
            articleId,
            summarizer = FakeSummarizer(SummaryResult.Success("Resumo gerado")),
            modelManager = FakeModelManager(ModelState.Ready),
            saveSummary = { id, text ->
                repository.saveSummary(id, text)
                saved.complete(text)
            },
        )
        firstOpen.awaitState { !it.isLoading }

        firstOpen.onSummaryAction()

        // The UI state is published before the cache write, so wait for the write.
        assertEquals("Resumo gerado", withTimeout(AWAIT_TIMEOUT_MS) { saved.await() })
        assertEquals("Resumo gerado", repository.getSummary(articleId))
        val reopened = viewModel(articleId)
        assertEquals(
            "Resumo gerado",
            reopened.awaitState { !it.isLoading && it.summary != null }.summary,
        )
    }

    @Test
    fun `a stored summary is never regenerated`() = runBlocking {
        val articleId = storeArticle()
        repository.saveSummary(articleId, "Resumo persistido")
        val summarizer = FakeSummarizer(SummaryResult.Success("Resumo novo"))
        val open = viewModel(
            articleId,
            summarizer = summarizer,
            modelManager = FakeModelManager(ModelState.Ready),
        )
        open.awaitState { !it.isLoading && it.summary == "Resumo persistido" }
        assertFalse(open.uiState.value.summaryVisible)

        open.onSummaryAction()
        assertTrue(open.awaitState { it.summaryVisible }.summaryVisible)
        open.onSummaryAction()
        assertFalse(open.awaitState { !it.summaryVisible }.summaryVisible)

        assertEquals("Resumo persistido", open.uiState.value.summary)
        assertEquals("Resumo persistido", repository.getSummary(articleId))
        assertEquals(0, summarizer.calls)
    }

    // An article from a previous session may already be read, so wait for this
    // open's timestamp instead of just for isRead becoming true.
    private suspend fun awaitReadArticle(articleId: Long) = withTimeout(AWAIT_TIMEOUT_MS) {
        repository.observeAllWithFeed().first { items ->
            items.any { it.article.id == articleId && it.article.lastReadAt == NOW }
        }.first { it.article.id == articleId }.article
    }

    private suspend fun ArticleDetailViewModel.awaitState(
        predicate: (ArticleDetailUiState) -> Boolean,
    ): ArticleDetailUiState = withTimeout(AWAIT_TIMEOUT_MS) { uiState.first(predicate) }

    private suspend fun waitUntil(condition: () -> Boolean) = withTimeout(AWAIT_TIMEOUT_MS) {
        while (!condition()) delay(10L)
    }

    private class FakePlayer : PodcastPlayer {
        private val _state = MutableStateFlow(PlaybackSnapshot())
        override val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

        var loadCall: Triple<String, String, Long>? = null
        var resumeCount = 0
        var pauseCount = 0
        var seekMs: Long? = null

        override suspend fun load(
            audioUrl: String,
            mediaId: String,
            title: String,
            startPositionMs: Long,
        ) {
            loadCall = Triple(audioUrl, mediaId, startPositionMs)
            _state.value = PlaybackSnapshot(
                mediaId = mediaId,
                positionMs = startPositionMs,
                isLoading = true,
            )
        }

        override suspend fun resume() {
            resumeCount += 1
            _state.value = _state.value.copy(isLoading = false, isPlaying = true)
        }

        override suspend fun pause() {
            pauseCount += 1
        }

        override suspend fun seekTo(positionMs: Long) {
            seekMs = positionMs
            _state.value = _state.value.copy(positionMs = positionMs)
        }

        fun emit(snapshot: PlaybackSnapshot) {
            _state.value = snapshot
        }
    }

    private fun storePodcastArticle(): Long = runBlocking {
        database.articleDao().insertAll(
            listOf(
                articleEntity(
                    feedId = feedId,
                    link = "https://example.com/podcast",
                    publishedAt = NOW,
                ).copy(audioUrl = "https://media.example.com/ep.mp3"),
            ),
        ).single()
    }

    @Test
    fun `opening a podcast prepares it at the saved offset`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        val vm = viewModel(articleId, player = player, loadPlaybackPosition = { 65_000L })

        vm.awaitState { !it.isLoading }
        waitUntil { player.loadCall != null }

        assertEquals(
            Triple("https://media.example.com/ep.mp3", articleId.toString(), 65_000L),
            player.loadCall,
        )
        assertEquals(65_000L, vm.uiState.value.savedPositionMs)
    }

    @Test
    fun `reopening a playing episode adopts its live state without reloading`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        player.emit(
            PlaybackSnapshot(
                mediaId = articleId.toString(),
                isPlaying = true,
                positionMs = 123_000L,
                durationMs = 600_000L,
            ),
        )
        val vm = viewModel(articleId, player = player, loadPlaybackPosition = { 65_000L })

        vm.awaitState { !it.isLoading }

        assertNull(player.loadCall)
        assertEquals(0, player.pauseCount)
        assertEquals(0, player.resumeCount)
        val state = vm.uiState.value
        assertTrue(state.player.isPlaying)
        assertEquals(123_000L, state.player.positionMs)
        assertEquals(600_000L, state.player.durationMs)

        // The play button must pause the episode that is already playing.
        vm.onPlayPause()

        assertEquals(1, player.pauseCount)
        assertEquals(0, player.resumeCount)
        assertNull(player.loadCall)
    }

    @Test
    fun `reopening a paused episode keeps its live position without reloading`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        player.emit(PlaybackSnapshot(mediaId = articleId.toString(), positionMs = 100_000L))
        val vm = viewModel(articleId, player = player)

        vm.awaitState { !it.isLoading }

        assertNull(player.loadCall)
        assertEquals(100_000L, vm.uiState.value.player.positionMs)
        assertFalse(vm.uiState.value.player.isPlaying)
    }

    @Test
    fun `reopening a finished episode keeps its ended state without reloading`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        player.emit(PlaybackSnapshot(mediaId = articleId.toString(), positionMs = 999_000L, isEnded = true))
        val vm = viewModel(articleId, player = player)

        vm.awaitState { !it.isLoading }

        assertNull(player.loadCall)
        assertTrue(vm.uiState.value.player.isEnded)
    }

    @Test
    fun `opening a podcast still prepares it while another episode plays`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        player.emit(PlaybackSnapshot(mediaId = "another-episode", isPlaying = true, positionMs = 42_000L))
        val vm = viewModel(articleId, player = player, loadPlaybackPosition = { 65_000L })

        vm.awaitState { !it.isLoading }

        assertEquals(
            Triple("https://media.example.com/ep.mp3", articleId.toString(), 65_000L),
            player.loadCall,
        )
    }

    @Test
    fun `play resumes the prepared item and clears the saved offset`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        val vm = viewModel(articleId, player = player, loadPlaybackPosition = { 65_000L })
        vm.awaitState { !it.isLoading }

        vm.onPlayPause()

        assertEquals(1, player.resumeCount)
        assertNull(vm.uiState.value.savedPositionMs)
    }

    @Test
    fun `ending an episode clears its saved position`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        var saved: Long? = null
        val vm = viewModel(
            articleId,
            player = player,
            loadPlaybackPosition = { 65_000L },
            savePlaybackPosition = { _, position -> saved = position },
        )
        vm.awaitState { !it.isLoading }

        player.emit(
            PlaybackSnapshot(mediaId = articleId.toString(), positionMs = 999_000L, isEnded = true),
        )

        waitUntil { saved != null }
        assertEquals(0L, saved)
        assertNull(vm.uiState.value.savedPositionMs)
    }

    @Test
    fun `chapter click seeks and stores the new position`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        val chapter = Chapter(articleId = articleId, startMs = 215_000L, title = "Introdução", source = ChapterSource.PODLOVE)
        var saved: Long? = null
        val vm = viewModel(
            articleId,
            player = player,
            loadChapters = { listOf(chapter) },
            savePlaybackPosition = { _, position -> saved = position },
        )
        vm.awaitState { !it.isLoading }
        player.emit(PlaybackSnapshot(mediaId = articleId.toString()))

        vm.onChapterClick(chapter)

        assertEquals(215_000L, player.seekMs)
        waitUntil { saved != null }
        assertEquals(215_000L, saved)
    }

    @Test
    fun `current chapter follows the playback position`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        val first = Chapter(articleId = articleId, startMs = 0L, title = "Introdução", source = ChapterSource.PODLOVE)
        val second = Chapter(articleId = articleId, startMs = 215_000L, title = "Barbenheimer", source = ChapterSource.PODLOVE)
        val vm = viewModel(articleId, player = player, loadChapters = { listOf(first, second) })
        vm.awaitState { !it.isLoading }

        player.emit(PlaybackSnapshot(mediaId = articleId.toString(), positionMs = 10_000L))
        assertEquals(first.title, vm.awaitState { it.currentChapter?.startMs == 0L }.currentChapter?.title)

        player.emit(PlaybackSnapshot(mediaId = articleId.toString(), positionMs = 300_000L))
        assertEquals(second.title, vm.awaitState { it.currentChapter?.startMs == 215_000L }.currentChapter?.title)
    }

    @Test
    fun `a text article never starts playback`() = runBlocking {
        val articleId = storeArticle()
        val player = FakePlayer()
        val vm = viewModel(articleId, player = player)
        vm.awaitState { !it.isLoading }

        vm.onPlayPause()
        vm.onTimestampClick(215_000L)

        assertNull(player.loadCall)
        assertEquals(0, player.resumeCount)
        assertNull(player.seekMs)
    }

    @Test
    fun `exit ignores a position belonging to another episode`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        var saved: Long? = null
        val vm = viewModel(
            articleId,
            player = player,
            savePlaybackPosition = { _, position -> saved = position },
        )
        vm.awaitState { !it.isLoading }
        player.emit(PlaybackSnapshot(mediaId = "another-episode", positionMs = 42_000L))

        vm.savePositionOnExit()

        assertNull(saved)
    }

    @Test
    fun `play starts this article even when another episode is playing`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        val vm = viewModel(articleId, player = player)
        vm.awaitState { !it.isLoading }
        player.emit(PlaybackSnapshot(mediaId = "another-episode", isPlaying = true, positionMs = 42_000L))

        vm.onPlayPause()

        assertEquals(articleId.toString(), player.loadCall?.second)
        assertEquals(1, player.resumeCount)
    }

    @Test
    fun `leaving a finished episode keeps its saved position at zero`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        val saved = mutableListOf<Long>()
        val vm = viewModel(
            articleId,
            player = player,
            loadPlaybackPosition = { 65_000L },
            savePlaybackPosition = { _, position -> saved.add(position) },
        )
        vm.awaitState { !it.isLoading }
        waitUntil { player.loadCall != null }
        player.emit(
            PlaybackSnapshot(mediaId = articleId.toString(), positionMs = 900_000L, isEnded = true),
        )
        waitUntil { saved.isNotEmpty() }

        vm.savePositionOnExit()
        waitUntil { saved.size >= 2 }

        assertEquals(listOf(0L, 0L), saved)
    }

    @Test
    fun `pausing another episode does not save its position here`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        var saved: Long? = null
        val vm = viewModel(
            articleId,
            player = player,
            savePlaybackPosition = { _, position -> saved = position },
        )
        vm.awaitState { !it.isLoading }
        player.emit(PlaybackSnapshot(mediaId = "another-episode", isPlaying = true, positionMs = 10_000L))
        player.emit(PlaybackSnapshot(mediaId = "another-episode", isPlaying = false, positionMs = 42_000L))

        waitUntil { !vm.uiState.value.player.isPlaying }
        assertNull(saved)
    }

    @Test
    fun `seeking a chapter of a different episode starts this one at that offset`() = runBlocking {
        val articleId = storePodcastArticle()
        val player = FakePlayer()
        val vm = viewModel(articleId, player = player)
        vm.awaitState { !it.isLoading }
        player.emit(PlaybackSnapshot(mediaId = "another-episode", isPlaying = true, positionMs = 10_000L))

        vm.onSeekTo(215_000L)

        assertEquals(articleId.toString(), player.loadCall?.second)
        assertEquals(215_000L, player.loadCall?.third)
        assertEquals(1, player.resumeCount)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val AWAIT_TIMEOUT_MS = 5_000L
    }
}
