package com.kalogsc.feedbil.ui.articles

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.ai.ArticleSummarizer
import com.kalogsc.feedbil.ai.DeferredSummarizer
import com.kalogsc.feedbil.ai.FakeDownloadStore
import com.kalogsc.feedbil.ai.FakeModelManager
import com.kalogsc.feedbil.ai.FakeSummarizer
import com.kalogsc.feedbil.ai.ModelManager
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.ai.SummaryError
import com.kalogsc.feedbil.ai.SummaryPromptBuilder
import com.kalogsc.feedbil.ai.SummaryResult
import com.kalogsc.feedbil.domain.model.Article
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class ArticleSummaryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val article = Article(
        id = 7L,
        feedId = 1L,
        guid = null,
        link = "https://example.com/story",
        title = "Um título",
        description = "<p>Texto do artigo.</p>",
        contentHtml = null,
        author = null,
        publishedAt = 1_800_000_000_000L,
    )

    private fun viewModel(
        article: Article? = this.article,
        summarizer: ArticleSummarizer = FakeSummarizer(),
        model: ModelManager = FakeModelManager(ModelState.Ready),
        cachedSummary: String? = null,
        saveSummary: suspend (Long, String) -> Unit = { _, _ -> },
    ) = ArticleDetailViewModel(
        loadArticle = { article },
        markRead = {},
        articleId = 7L,
        summarizer = summarizer,
        modelManager = model,
        loadSummary = { cachedSummary },
        saveSummary = saveSummary,
    )

    @Test
    fun `model availability is exposed and download updates the state`() = runBlocking {
        val model = FakeModelManager(ModelState.NotDownloaded)
        val viewModel = viewModel(model = model)

        assertEquals(ModelState.NotDownloaded, viewModel.awaitState { !it.isLoading }.modelState)
        viewModel.downloadModel()

        assertEquals(ModelState.Ready, viewModel.awaitState { it.modelState is ModelState.Ready }.modelState)
        assertEquals(1, model.downloadCalls)
    }

    @Test
    fun `repeated download taps are serialized by the manager`() = runBlocking {
        val model = FakeModelManager(ModelState.NotDownloaded)
        val viewModel = viewModel(model = model)

        viewModel.downloadModel()
        viewModel.downloadModel()

        assertEquals(1, model.downloadCalls)
    }

    @Test
    fun `a successful summary is shown with the prepared prompt`() = runBlocking {
        val summarizer = FakeSummarizer(SummaryResult.Success("Resumo gerado localmente."))
        val viewModel = viewModel(summarizer = summarizer)
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()

        val state = viewModel.awaitState { it.summary != null }
        assertEquals("Resumo gerado localmente.", state.summary)
        assertNull(state.summaryError)
        assertEquals(1, summarizer.calls)
        assertTrue(summarizer.lastInput!!.prompt.contains("Texto do artigo."))
        assertEquals(
            SummaryPromptBuilder.READING_MAX_OUTPUT_TOKENS,
            summarizer.lastInput!!.maxOutputTokens,
        )
    }

    @Test
    fun `an inference failure does not hide the article`() = runBlocking {
        val summarizer = FakeSummarizer(SummaryResult.Failure(SummaryError.INFERENCE_FAILED))
        val viewModel = viewModel(summarizer = summarizer)
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()

        val state = viewModel.awaitState { it.summaryError != null }
        assertEquals(SummaryError.INFERENCE_FAILED, state.summaryError)
        assertNotNull(state.article)
    }

    @Test
    fun `an overly long article reports a specific error`() = runBlocking {
        val viewModel = viewModel(
            summarizer = FakeSummarizer(SummaryResult.Failure(SummaryError.INPUT_TOO_LONG)),
        )
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()

        assertEquals(SummaryError.INPUT_TOO_LONG, viewModel.awaitState { it.summaryError != null }.summaryError)
    }

    @Test
    fun `empty content is reported without running inference`() = runBlocking {
        val summarizer = FakeSummarizer()
        val emptyArticle = article.copy(description = null, contentHtml = "<p>  </p>")
        val viewModel = viewModel(article = emptyArticle, summarizer = summarizer)
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()

        assertEquals(SummaryError.EMPTY_CONTENT, viewModel.awaitState { it.summaryError != null }.summaryError)
        assertEquals(0, summarizer.calls)
    }

    @Test
    fun `the icon opens the download popup until the model is available`() = runBlocking {
        val summarizer = FakeSummarizer()
        val viewModel = viewModel(
            summarizer = summarizer,
            model = FakeModelManager(ModelState.NotDownloaded),
        )
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()

        assertTrue(viewModel.awaitState { it.showModelDownloadDialog }.showModelDownloadDialog)
        assertEquals(0, summarizer.calls)
        viewModel.dismissModelDownloadDialog()
        assertFalse(viewModel.awaitState { !it.showModelDownloadDialog }.showModelDownloadDialog)
    }

    @Test
    fun `cancelling aborts an in-flight download`() = runBlocking {
        val model = GatedModelManager()
        val viewModel = viewModel(model = model)
        viewModel.awaitState { !it.isLoading }
        viewModel.onSummaryAction()
        viewModel.downloadModel()
        withTimeout(AWAIT_TIMEOUT_MS) { model.started.await() }
        assertTrue(viewModel.uiState.value.showModelDownloadDialog)

        viewModel.cancelModelDownload()

        assertEquals(
            ModelState.NotDownloaded,
            viewModel.awaitState { it.modelState is ModelState.NotDownloaded }.modelState,
        )
        assertFalse(viewModel.awaitState { !it.showModelDownloadDialog }.showModelDownloadDialog)
    }

    @Test
    fun `download popup closes when the model becomes ready`() = runBlocking {
        val viewModel = viewModel(model = FakeModelManager(ModelState.NotDownloaded))
        viewModel.awaitState { !it.isLoading }
        viewModel.onSummaryAction()
        viewModel.downloadModel()

        val state = viewModel.awaitState {
            it.modelState is ModelState.Ready && !it.showModelDownloadDialog
        }
        assertFalse(state.showModelDownloadDialog)
    }

    @Test
    fun `download popup stays open when the download fails`() = runBlocking {
        val viewModel = viewModel(model = FailingModelManager())
        viewModel.awaitState { !it.isLoading }
        viewModel.onSummaryAction()
        viewModel.downloadModel()

        val state = viewModel.awaitState {
            it.modelState is ModelState.Failed && it.showModelDownloadDialog
        }
        assertTrue(state.showModelDownloadDialog)
    }

    @Test
    fun `retry recovers from a failed summary`() = runBlocking {
        val summarizer = FakeSummarizer(SummaryResult.Failure(SummaryError.INFERENCE_FAILED))
        val viewModel = viewModel(summarizer = summarizer)
        viewModel.awaitState { !it.isLoading }
        viewModel.onSummaryAction()
        viewModel.awaitState { it.summaryError != null }

        summarizer.result = SummaryResult.Success("Resumo após nova tentativa.")
        viewModel.onSummaryAction()

        val state = viewModel.awaitState { it.summary != null }
        assertEquals("Resumo após nova tentativa.", state.summary)
        assertNull(state.summaryError)
    }

    @Test
    fun `a cached summary is shown without running inference`() = runBlocking {
        val summarizer = FakeSummarizer()
        val viewModel = viewModel(cachedSummary = "Resumo do banco", summarizer = summarizer)

        val state = viewModel.awaitState { !it.isLoading }

        assertEquals("Resumo do banco", state.summary)
        assertFalse(state.summaryVisible)
        assertEquals(0, summarizer.calls)
    }

    @Test
    fun `a successful summary is saved to the cache`() = runBlocking {
        val saved = CompletableDeferred<Pair<Long, String>>()
        val viewModel = viewModel(
            summarizer = FakeSummarizer(SummaryResult.Success("Resumo gerado localmente.")),
            saveSummary = { id, text -> saved.complete(id to text) },
        )
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()

        assertEquals(7L to "Resumo gerado localmente.", withTimeout(AWAIT_TIMEOUT_MS) { saved.await() })
    }

    @Test
    fun `a cache write failure does not hide the summary`() = runBlocking {
        val viewModel = viewModel(
            summarizer = FakeSummarizer(SummaryResult.Success("Resumo gerado localmente.")),
            saveSummary = { _, _ -> error("Disk full") },
        )
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()

        val state = viewModel.awaitState { it.summary != null }
        assertEquals("Resumo gerado localmente.", state.summary)
        assertNull(state.summaryError)
    }

    @Test
    fun `streamed text is exposed as a draft and replaced by the final summary`() = runBlocking {
        val summarizer = DeferredSummarizer(partial = "Resumo em escrita")
        val viewModel = viewModel(summarizer = summarizer)
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()

        val streaming = viewModel.awaitState { it.summaryDraft != null }
        assertEquals("Resumo em escrita", streaming.summaryDraft)
        assertNull(streaming.summary)
        assertTrue(streaming.summaryLoading)

        summarizer.result.complete(SummaryResult.Success("Resumo final."))

        val done = viewModel.awaitState { it.summary != null }
        assertEquals("Resumo final.", done.summary)
        assertNull(done.summaryDraft)
        assertFalse(done.summaryLoading)
    }

    @Test
    fun `only the final text is cached, not the streamed draft`() = runBlocking {
        val saved = CompletableDeferred<String>()
        val summarizer = DeferredSummarizer(partial = "Resumo parcial")
        val viewModel = viewModel(
            summarizer = summarizer,
            saveSummary = { _, text -> saved.complete(text) },
        )
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()
        viewModel.awaitState { it.summaryDraft != null }
        assertTrue(saved.isActive)

        summarizer.result.complete(SummaryResult.Success("Resumo final."))

        assertEquals("Resumo final.", withTimeout(AWAIT_TIMEOUT_MS) { saved.await() })
    }

    @Test
    fun `the icon only shows and hides a cached summary`() = runBlocking {
        val summarizer = FakeSummarizer(SummaryResult.Success("Resumo novo"))
        val viewModel = viewModel(summarizer = summarizer, cachedSummary = "Resumo antigo")
        viewModel.awaitState { !it.isLoading && it.summary == "Resumo antigo" }

        viewModel.onSummaryAction()
        assertTrue(viewModel.awaitState { it.summaryVisible }.summaryVisible)

        viewModel.onSummaryAction()
        assertFalse(viewModel.awaitState { !it.summaryVisible }.summaryVisible)

        assertEquals("Resumo antigo", viewModel.uiState.value.summary)
        assertEquals(0, summarizer.calls)
        assertNull(viewModel.uiState.value.summaryError)
    }

    @Test
    fun `generation reveals the summary area`() = runBlocking {
        val viewModel = viewModel(
            summarizer = FakeSummarizer(SummaryResult.Success("Resumo novo")),
        )
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()

        assertTrue(viewModel.awaitState { it.summary != null }.summaryVisible)
    }

    /** Download that stays in progress until its coroutine is cancelled. */
    private class GatedModelManager :
        ModelManager(File("."), FakeDownloadStore()) {

        private val flow = MutableStateFlow<ModelState>(ModelState.NotDownloaded)
        override val state: StateFlow<ModelState> = flow.asStateFlow()
        val started = CompletableDeferred<Unit>()

        override suspend fun download() {
            flow.value = ModelState.Downloading(0, 1)
            started.complete(Unit)
            try {
                CompletableDeferred<Unit>().await()
            } finally {
                flow.value = ModelState.NotDownloaded
            }
        }
    }

    private class FailingModelManager :
        ModelManager(File("."), FakeDownloadStore()) {

        private val flow = MutableStateFlow<ModelState>(ModelState.NotDownloaded)
        override val state: StateFlow<ModelState> = flow.asStateFlow()

        override suspend fun download() {
            flow.value = ModelState.Failed
        }
    }

    private suspend fun ArticleDetailViewModel.awaitState(
        predicate: (ArticleDetailUiState) -> Boolean,
    ): ArticleDetailUiState = withTimeout(AWAIT_TIMEOUT_MS) { uiState.first(predicate) }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 5_000L
    }
}
