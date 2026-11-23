package com.kalogsc.feedbil.ui.articles

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.ai.ArticleSummarizer
import com.kalogsc.feedbil.ai.DeferredSummarizer
import com.kalogsc.feedbil.ai.FakeModelManager
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.ai.PromptAwareSummarizer
import com.kalogsc.feedbil.ai.SummaryError
import com.kalogsc.feedbil.ai.SummaryInput
import com.kalogsc.feedbil.ai.SummaryPromptBuilder
import com.kalogsc.feedbil.ai.SummaryResult
import com.kalogsc.feedbil.domain.ShareContent
import com.kalogsc.feedbil.domain.model.Article
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ArticleShareViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val collectorScope = CoroutineScope(Dispatchers.Unconfined)

    @After
    fun tearDown() = collectorScope.cancel()

    private val article = Article(
        id = 7L,
        feedId = 1L,
        guid = null,
        link = SOURCE_URL,
        title = "Um título",
        description = "<p>Texto do artigo.</p>",
        contentHtml = null,
        author = null,
        publishedAt = 1_800_000_000_000L,
    )

    private fun viewModel(
        article: Article = this.article,
        summarizer: ArticleSummarizer = PromptAwareSummarizer(),
        model: FakeModelManager = FakeModelManager(ModelState.Ready),
        cachedSummary: String? = null,
    ) = ArticleDetailViewModel(
        loadArticle = { article },
        markRead = {},
        articleId = article.id,
        summarizer = summarizer,
        modelManager = model,
        loadSummary = { cachedSummary },
    )

    @Test
    fun `normal share sends the title and url and never runs inference`() = runBlocking {
        val summarizer = PromptAwareSummarizer()
        val viewModel = viewModel(summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareNormal()
        yield()

        val content = shares.single() as ShareContent.Normal
        assertEquals("Um título", content.title)
        assertEquals(SOURCE_URL, content.url)
        assertEquals(0, summarizer.callCount)
        assertFalse(viewModel.uiState.value.showSharePreview)
    }

    @Test
    fun `normal share leaves the title to the screen fallback when absent`() = runBlocking {
        val viewModel = viewModel(article = article.copy(title = null))
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareNormal()
        yield()

        val content = shares.single() as ShareContent.Normal
        assertNull(content.title)
        assertEquals(SOURCE_URL, content.url)
    }

    @Test
    fun `sharing is skipped when the article url is not safe`() = runBlocking {
        val summarizer = PromptAwareSummarizer()
        val viewModel = viewModel(
            article = article.copy(link = "javascript:alert(1)"),
            summarizer = summarizer,
        )
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareNormal()
        viewModel.shareWithAi()
        yield()

        assertTrue(shares.isEmpty())
        assertFalse(viewModel.uiState.value.showSharePreview)
        assertEquals(0, summarizer.callCount)
    }

    @Test
    fun `sharing is skipped when the article has no link`() = runBlocking {
        val summarizer = PromptAwareSummarizer()
        val viewModel = viewModel(
            article = article.copy(link = null),
            summarizer = summarizer,
        )
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareNormal()
        viewModel.shareWithAi()
        yield()

        assertTrue(shares.isEmpty())
        assertFalse(viewModel.uiState.value.showSharePreview)
        assertEquals(0, summarizer.callCount)
    }

    @Test
    fun `ai share uses the short prompt and opens a preview instead of the chooser`() = runBlocking {
        val summarizer = PromptAwareSummarizer(shareResult = SummaryResult.Success("Resumo curto."))
        val viewModel = viewModel(summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        viewModel.awaitState { it.showSharePreview && it.shareSummary != null }

        assertTrue(shares.isEmpty())
        assertEquals(1, summarizer.shareCalls)
        assertEquals(0, summarizer.readingCalls)
        assertEquals(
            SummaryPromptBuilder.SHARING_MAX_OUTPUT_TOKENS,
            summarizer.lastInput!!.maxOutputTokens,
        )
        assertEquals("Resumo curto.", viewModel.uiState.value.shareSummary)
        assertNull(viewModel.uiState.value.shareDraft)
        assertFalse(viewModel.uiState.value.shareLoading)
    }

    @Test
    fun `chooser opens only after the preview is confirmed`() = runBlocking {
        val viewModel = viewModel(
            summarizer = PromptAwareSummarizer(shareResult = SummaryResult.Success("Resumo curto.")),
        )
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        viewModel.awaitState { it.showSharePreview && it.shareSummary != null }
        assertTrue(shares.isEmpty())

        viewModel.confirmShare()
        yield()

        val content = shares.single() as ShareContent.Ai
        assertEquals("Resumo curto.", content.summary)
        assertEquals(SOURCE_URL, content.url)
        assertFalse(viewModel.uiState.value.showSharePreview)
    }

    @Test
    fun `a second ai share reuses the short summary generated by the first`() = runBlocking {
        val summarizer = PromptAwareSummarizer(shareResult = SummaryResult.Success("Resumo único."))
        val viewModel = viewModel(summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        viewModel.awaitState { it.showSharePreview }
        viewModel.confirmShare()
        yield()
        viewModel.shareWithAi()
        viewModel.awaitState { it.showSharePreview }
        viewModel.confirmShare()
        yield()

        assertEquals(2, shares.size)
        assertTrue(shares.all { (it as ShareContent.Ai).summary == "Resumo único." })
        assertEquals(1, summarizer.shareCalls)
    }

    @Test
    fun `a reused share summary works even if the model is no longer ready`() = runBlocking {
        val model = FakeModelManager(ModelState.Ready)
        val viewModel = viewModel(
            summarizer = PromptAwareSummarizer(shareResult = SummaryResult.Success("Resumo curto.")),
            model = model,
        )
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }
        viewModel.shareWithAi()
        viewModel.awaitState { it.shareSummary != null }
        viewModel.confirmShare()
        yield()
        model.setState(ModelState.NotDownloaded)

        viewModel.shareWithAi()
        viewModel.awaitState { it.showSharePreview }
        viewModel.confirmShare()
        yield()

        assertEquals("Resumo curto.", (shares.last() as ShareContent.Ai).summary)
        assertFalse(viewModel.uiState.value.showAiShareFallback)
    }

    @Test
    fun `a cached reading summary is never used as share text`() = runBlocking {
        val summarizer = PromptAwareSummarizer(shareResult = SummaryResult.Success("Resumo curto."))
        val viewModel = viewModel(
            summarizer = summarizer,
            cachedSummary = "Resumo longo do banco",
        )
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading && it.summary == "Resumo longo do banco" }

        viewModel.shareWithAi()
        viewModel.awaitState { it.shareSummary != null }
        viewModel.confirmShare()
        yield()

        assertEquals("Resumo curto.", (shares.single() as ShareContent.Ai).summary)
        assertEquals(1, summarizer.shareCalls)
        assertEquals(0, summarizer.readingCalls)
        assertFalse(viewModel.uiState.value.summaryVisible)
    }

    @Test
    fun `generating the reading summary does not open a share preview`() = runBlocking {
        val summarizer = PromptAwareSummarizer()
        val viewModel = viewModel(summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.onSummaryAction()
        viewModel.awaitState { it.summary != null }

        assertEquals(1, summarizer.readingCalls)
        assertEquals(0, summarizer.shareCalls)
        assertFalse(viewModel.uiState.value.showSharePreview)
        assertTrue(shares.isEmpty())
    }

    @Test
    fun `the first token opens the preview and confirm waits for the final text`() = runBlocking {
        val summarizer = DeferredSummarizer(partial = "Resumo em escrita")
        val viewModel = viewModel(summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        val streaming = viewModel.awaitState { it.showSharePreview }
        assertEquals("Resumo em escrita", streaming.shareDraft)
        assertNull(streaming.shareSummary)
        assertTrue(streaming.shareLoading)
        assertTrue(shares.isEmpty())

        // Confirmation is disabled while loading; even a direct call sends nothing.
        viewModel.confirmShare()
        yield()
        assertTrue(shares.isEmpty())

        summarizer.result.complete(SummaryResult.Success("Resumo final."))
        val done = viewModel.awaitState { it.shareSummary != null }
        assertNull(done.shareDraft)
        assertFalse(done.shareLoading)
        assertTrue(done.showSharePreview)

        viewModel.confirmShare()
        yield()

        assertEquals("Resumo final.", (shares.single() as ShareContent.Ai).summary)
        assertEquals(
            SummaryPromptBuilder.SHARING_MAX_OUTPUT_TOKENS,
            summarizer.lastInput!!.maxOutputTokens,
        )
    }

    @Test
    fun `cancelling the preview aborts generation and sends nothing`() = runBlocking {
        val summarizer = DeferredSummarizer(partial = "Resumo em escrita")
        val viewModel = viewModel(summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        viewModel.awaitState { it.showSharePreview }
        viewModel.cancelSharePreview()
        summarizer.result.complete(SummaryResult.Success("Resumo tardio."))
        yield()

        assertFalse(viewModel.uiState.value.showSharePreview)
        assertFalse(viewModel.uiState.value.shareLoading)
        assertNull(viewModel.uiState.value.shareSummary)
        assertTrue(shares.isEmpty())
    }

    @Test
    fun `cancelling then sharing again keeps the new generation cancellable`() = runBlocking {
        val first = DeferredSummarizer(partial = "Primeiro rascunho")
        val second = DeferredSummarizer(partial = "Segundo rascunho")
        var useSecond = false
        val summarizer = object : ArticleSummarizer {
            override fun summarize(input: SummaryInput): Flow<SummaryResult> =
                (if (useSecond) second else first).summarize(input)
        }
        val viewModel = viewModel(summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        viewModel.awaitState { it.showSharePreview }
        viewModel.cancelSharePreview()

        useSecond = true
        viewModel.shareWithAi()
        viewModel.awaitState { it.shareDraft == "Segundo rascunho" }
        first.result.complete(SummaryResult.Success("Resumo antigo"))
        yield()
        // A late result from the cancelled generation must not publish anything.
        assertNull(viewModel.uiState.value.shareSummary)

        viewModel.cancelSharePreview()
        second.result.complete(SummaryResult.Success("Resumo novo"))
        yield()

        assertFalse(viewModel.uiState.value.showSharePreview)
        assertNull(viewModel.uiState.value.shareSummary)
        assertTrue(shares.isEmpty())
    }

    @Test
    fun `a failed share generation closes the preview and offers the fallback`() = runBlocking {
        val summarizer = DeferredSummarizer(partial = "Resumo em escrita")
        val viewModel = viewModel(summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        viewModel.awaitState { it.showSharePreview }
        summarizer.result.complete(SummaryResult.Failure(SummaryError.INFERENCE_FAILED))
        yield()

        val state = viewModel.awaitState { it.showAiShareFallback }
        assertFalse(state.showSharePreview)
        assertFalse(state.shareLoading)
        assertNull(state.shareSummary)
        assertTrue(shares.isEmpty())
    }

    @Test
    fun `normal share cancels a waiting ai share`() = runBlocking {
        val summarizer = DeferredSummarizer()
        val viewModel = viewModel(summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        viewModel.awaitState { it.showSharePreview }
        viewModel.shareNormal()
        summarizer.result.complete(SummaryResult.Success("Resumo tardio."))
        yield()

        assertEquals(1, shares.size)
        assertTrue(shares.single() is ShareContent.Normal)
        assertFalse(viewModel.uiState.value.showSharePreview)
    }

    @Test
    fun `ai share offers the fallback when no summarizer is available`() = runBlocking {
        val viewModel = ArticleDetailViewModel(
            loadArticle = { article },
            markRead = {},
            articleId = article.id,
            modelManager = FakeModelManager(ModelState.Ready),
        )
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        yield()

        assertTrue(viewModel.awaitState { it.showAiShareFallback }.showAiShareFallback)
        assertFalse(viewModel.uiState.value.showSharePreview)
        assertTrue(shares.isEmpty())
    }

    @Test
    fun `ai share offers the fallback when the model is unavailable`() = runBlocking {
        val summarizer = PromptAwareSummarizer()
        val viewModel = viewModel(
            summarizer = summarizer,
            model = FakeModelManager(ModelState.NotDownloaded),
        )
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        yield()

        assertTrue(viewModel.awaitState { it.showAiShareFallback }.showAiShareFallback)
        assertEquals(0, summarizer.shareCalls)
        assertTrue(shares.isEmpty())
    }

    @Test
    fun `ai share offers the fallback when the article has no usable text`() = runBlocking {
        val summarizer = PromptAwareSummarizer()
        val empty = article.copy(description = null, contentHtml = "<p>  </p>")
        val viewModel = viewModel(article = empty, summarizer = summarizer)
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }

        viewModel.shareWithAi()
        yield()

        assertTrue(viewModel.awaitState { it.showAiShareFallback }.showAiShareFallback)
        assertFalse(viewModel.uiState.value.showSharePreview)
        assertEquals(0, summarizer.callCount)
        assertTrue(shares.isEmpty())
    }

    @Test
    fun `normal sharing works from the fallback and dismisses it`() = runBlocking {
        val viewModel = viewModel(model = FakeModelManager(ModelState.NotDownloaded))
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }
        viewModel.shareWithAi()
        viewModel.awaitState { it.showAiShareFallback }

        viewModel.shareNormal()
        yield()

        assertEquals(SOURCE_URL, (shares.single() as ShareContent.Normal).url)
        assertFalse(viewModel.uiState.value.showAiShareFallback)
    }

    @Test
    fun `dismissing the fallback clears it without sharing`() = runBlocking {
        val viewModel = viewModel(model = FakeModelManager(ModelState.NotDownloaded))
        val shares = startShareCollector(viewModel)
        viewModel.awaitState { !it.isLoading }
        viewModel.shareWithAi()
        viewModel.awaitState { it.showAiShareFallback }

        viewModel.dismissAiShareFallback()
        yield()

        assertFalse(viewModel.awaitState { !it.showAiShareFallback }.showAiShareFallback)
        assertTrue(shares.isEmpty())
    }

    /**
     * Subscribes before the action, like the screen's LaunchedEffect does. The
     * collector lives outside the test's runBlocking scope so the test does not
     * wait for it to finish; [tearDown] cancels the scope and its collectors.
     */
    private fun startShareCollector(viewModel: ArticleDetailViewModel): MutableList<ShareContent> {
        val events = mutableListOf<ShareContent>()
        collectorScope.launch {
            viewModel.shareContent.collect { events.add(it) }
        }
        return events
    }

    private suspend fun ArticleDetailViewModel.awaitState(
        predicate: (ArticleDetailUiState) -> Boolean,
    ): ArticleDetailUiState = withTimeout(AWAIT_TIMEOUT_MS) { uiState.first(predicate) }

    private companion object {
        const val SOURCE_URL = "https://example.com/story"
        const val AWAIT_TIMEOUT_MS = 5_000L
    }
}
