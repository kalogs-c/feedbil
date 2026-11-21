package com.kalogsc.feedbil.ui.articles

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.ai.ArticleSummarizer
import com.kalogsc.feedbil.ai.FakeModelManager
import com.kalogsc.feedbil.ai.FakeSummarizer
import com.kalogsc.feedbil.ai.ModelManager
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.ai.SummaryError
import com.kalogsc.feedbil.ai.SummaryResult
import com.kalogsc.feedbil.data.ArticleRepository
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.articleEntity
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.feedEntity
import com.kalogsc.feedbil.data.local.testContext
import kotlinx.coroutines.CompletableDeferred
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
        repository = ArticleRepository(database) { NOW }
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
    ) = ArticleDetailViewModel(
        loadArticle = repository::getById,
        markRead = repository::markRead,
        articleId = articleId,
        summarizer = summarizer,
        modelManager = modelManager,
        loadSummary = repository::getSummary,
        saveSummary = saveSummary,
    )

    private fun storeArticle(lastReadAt: Long? = null): Long = runBlocking {
        database.articleDao().insertAll(
            listOf(
                articleEntity(
                    feedId = feedId,
                    link = "https://example.com/story",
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

        firstOpen.summarize()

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
    fun `regeneration overwrites the cached summary`() = runBlocking {
        val articleId = storeArticle()
        repository.saveSummary(articleId, "Resumo antigo")
        val saved = CompletableDeferred<String>()
        val firstOpen = viewModel(
            articleId,
            summarizer = FakeSummarizer(SummaryResult.Success("Resumo novo")),
            modelManager = FakeModelManager(ModelState.Ready),
            saveSummary = { id, text ->
                repository.saveSummary(id, text)
                saved.complete(text)
            },
        )
        firstOpen.awaitState { !it.isLoading && it.summary == "Resumo antigo" }

        firstOpen.summarize()

        assertEquals("Resumo novo", withTimeout(AWAIT_TIMEOUT_MS) { saved.await() })
        assertEquals("Resumo novo", repository.getSummary(articleId))
        assertEquals("Resumo novo", viewModel(articleId).awaitState { !it.isLoading }.summary)
    }

    @Test
    fun `a failed regeneration keeps the cached summary`() = runBlocking {
        val articleId = storeArticle()
        repository.saveSummary(articleId, "Resumo persistido")
        val open = viewModel(
            articleId,
            summarizer = FakeSummarizer(SummaryResult.Failure(SummaryError.INFERENCE_FAILED)),
            modelManager = FakeModelManager(ModelState.Ready),
        )
        open.awaitState { !it.isLoading && it.summary == "Resumo persistido" }

        open.summarize()

        val state = open.awaitState { it.summaryError != null }
        assertEquals("Resumo persistido", state.summary)
        assertFalse(state.summaryLoading)
        assertEquals("Resumo persistido", repository.getSummary(articleId))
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

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val AWAIT_TIMEOUT_MS = 5_000L
    }
}
