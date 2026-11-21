package com.kalogsc.feedbil.ui.articles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.ai.ArticleSummarizer
import com.kalogsc.feedbil.ai.ModelManager
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.ai.SummaryError
import com.kalogsc.feedbil.ai.SummaryInputBuilder
import com.kalogsc.feedbil.ai.SummaryPromptBuilder
import com.kalogsc.feedbil.ai.SummaryResult
import com.kalogsc.feedbil.domain.HttpUrlValidator
import com.kalogsc.feedbil.domain.ShareContent
import com.kalogsc.feedbil.domain.model.Article
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ArticleDetailUiState(
    val isLoading: Boolean = true,
    val article: Article? = null,
    val notFound: Boolean = false,
    val loadFailed: Boolean = false,
    val modelState: ModelState = ModelState.NotDownloaded,
    val summary: String? = null,
    /** Text streamed so far; shown while generating and never cached or shared. */
    val summaryDraft: String? = null,
    /** A cached summary starts collapsed; the icon toggles its visibility. */
    val summaryVisible: Boolean = false,
    val summaryLoading: Boolean = false,
    val summaryError: SummaryError? = null,
    val showAiShareFallback: Boolean = false,
    val showModelDownloadDialog: Boolean = false,
)

/**
 * Loads one stored article and records the time the user opened it. Summary,
 * model-download, and share actions are independent of reading: a failure here
 * never hides the article. Optional AI dependencies keep the screen usable in
 * tests.
 */
class ArticleDetailViewModel(
    private val loadArticle: suspend (Long) -> Article?,
    private val markRead: suspend (Long) -> Unit,
    private val articleId: Long,
    private val summarizer: ArticleSummarizer? = null,
    private val modelManager: ModelManager? = null,
    private val loadSummary: suspend (Long) -> String? = { null },
    private val saveSummary: suspend (Long, String) -> Unit = { _, _ -> },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ArticleDetailUiState(modelState = modelManager?.state?.value ?: ModelState.NotDownloaded),
    )
    val uiState: StateFlow<ArticleDetailUiState> = _uiState.asStateFlow()

    /**
     * One-shot share requests. A SharedFlow (no replay) avoids resending the
     * same text after recomposition or after returning from the share sheet.
     */
    private val _shareContent = MutableSharedFlow<ShareContent>(extraBufferCapacity = 1)
    val shareContent: SharedFlow<ShareContent> = _shareContent.asSharedFlow()

    /**
     * Source URL waiting for the summary currently being generated. This lets
     * "share with AI" piggyback on a generation started by the summary icon
     * instead of silently doing nothing.
     */
    private var pendingAiShareUrl: String? = null

    /** Held so the download popup's Cancel action can abort an in-flight download. */
    private var downloadJob: Job? = null

    init {
        load()
        modelManager?.let { manager ->
            viewModelScope.launch {
                manager.state.collect { state ->
                    _uiState.update { it.copy(modelState = state) }
                }
            }
        }
    }

    fun retry() {
        load()
    }

    /**
     * The single summary entry point. A stored summary is only shown or hidden —
     * the fixed model would produce the same text again, so it is never
     * regenerated. Without one, the action either generates or opens the model
     * download popup.
     */
    fun onSummaryAction() {
        val current = _uiState.value
        if (current.summaryLoading) return
        when {
            current.summary != null ->
                _uiState.update { it.copy(summaryVisible = !it.summaryVisible) }
            current.modelState !is ModelState.Ready ->
                _uiState.update { it.copy(showModelDownloadDialog = true) }
            else -> generateSummary()
        }
    }

    fun downloadModel() {
        val manager = modelManager ?: return
        _uiState.update {
            it.copy(showAiShareFallback = false, showModelDownloadDialog = true)
        }
        // Guard here too: a second tap must not replace the live job reference,
        // or Cancel would abort nothing while the real download kept running.
        if (downloadJob?.isActive == true) return
        downloadJob = viewModelScope.launch {
            manager.download()
            downloadJob = null
            if (manager.state.value is ModelState.Ready) {
                _uiState.update { it.copy(showModelDownloadDialog = false) }
            }
        }
    }

    fun dismissModelDownloadDialog() {
        _uiState.update { it.copy(showModelDownloadDialog = false) }
    }

    fun cancelModelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        dismissModelDownloadDialog()
    }

    /** Shares the title and source URL. This action never runs inference. */
    fun shareNormal() {
        val article = _uiState.value.article ?: return
        val url = HttpUrlValidator.sanitize(article.link) ?: return
        // Choosing normal share cancels a waiting AI share, so inference
        // finishing later cannot open a second chooser.
        pendingAiShareUrl = null
        _uiState.update { it.copy(showAiShareFallback = false) }
        _shareContent.tryEmit(ShareContent.Normal(title = article.title, url = url))
    }

    /**
     * Shares a concise summary and the source URL. An already generated summary
     * is reused; otherwise one is generated if the model is ready. When that is
     * impossible, the UI offers the normal share as a fallback instead.
     */
    fun shareWithAi() {
        val current = _uiState.value
        val article = current.article ?: return
        val url = HttpUrlValidator.sanitize(article.link) ?: return
        if (pendingAiShareUrl != null) return

        // While generating, the screen shows the draft instead of a final
        // summary, so a share request must wait for the finished text.
        if (current.summaryDraft == null) {
            current.summary?.let { summary ->
                _shareContent.tryEmit(ShareContent.Ai(summary, url))
                return
            }
        }
        if (current.modelState !is ModelState.Ready || summarizer == null) {
            _uiState.update { it.copy(showAiShareFallback = true) }
            return
        }
        pendingAiShareUrl = url
        // A generation already in flight will flush the pending share when it
        // finishes; otherwise start one here.
        if (!current.summaryLoading) generateSummary()
    }

    fun dismissAiShareFallback() {
        _uiState.update { it.copy(showAiShareFallback = false) }
    }

    /**
     * Runs the shared prepare/prompt/inference path for both the summary icon
     * and AI sharing, so the two actions always produce the same on-device
     * summary. Reveals the summary area so streaming text and errors are seen.
     */
    private fun generateSummary() {
        val current = _uiState.value
        val activeSummarizer = summarizer ?: return
        if (current.summaryLoading) return
        val article = current.article ?: return
        val prepared = SummaryInputBuilder.prepare(article)
        if (prepared == null) {
            setSummaryFailure(SummaryError.EMPTY_CONTENT)
            return
        }
        val input = SummaryPromptBuilder.build(prepared)
        _uiState.update {
            it.copy(
                summaryLoading = true,
                summaryVisible = true,
                summaryDraft = null,
                summaryError = null,
            )
        }
        viewModelScope.launch {
            try {
                activeSummarizer.summarize(input).collect { result ->
                    when (result) {
                        is SummaryResult.InProgress ->
                            _uiState.update { it.copy(summaryDraft = result.text) }
                        is SummaryResult.Success -> setSummarySuccess(result.text)
                        is SummaryResult.Failure -> setSummaryFailure(result.error)
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                setSummaryFailure(SummaryError.INFERENCE_FAILED)
            }
        }
    }

    private suspend fun setSummarySuccess(text: String) {
        _uiState.update { it.copy(summary = text, summaryDraft = null, summaryLoading = false) }
        // Leaving the screen clears this ViewModel's scope, so the cache write
        // must happen even if cancellation arrives after inference finished.
        // A storage failure is swallowed: reading and sharing still work.
        withContext(NonCancellable) {
            runCatching { saveSummary(articleId, text) }
        }
        pendingAiShareUrl?.let { url ->
            pendingAiShareUrl = null
            _shareContent.tryEmit(ShareContent.Ai(text, url))
        }
    }

    private fun setSummaryFailure(error: SummaryError) {
        val wasAiSharePending = pendingAiShareUrl != null
        pendingAiShareUrl = null
        _uiState.update {
            it.copy(
                summaryError = error,
                summaryVisible = true,
                summaryDraft = null,
                summaryLoading = false,
                showAiShareFallback = wasAiSharePending,
            )
        }
    }

    private fun load() {
        pendingAiShareUrl = null
        _uiState.update {
            it.copy(
                isLoading = true,
                article = null,
                notFound = false,
                loadFailed = false,
                summary = null,
                summaryDraft = null,
                summaryVisible = false,
                summaryLoading = false,
                summaryError = null,
                showAiShareFallback = false,
                showModelDownloadDialog = false,
            )
        }
        viewModelScope.launch {
            try {
                val article = loadArticle(articleId)
                if (article == null) {
                    _uiState.update {
                        it.copy(isLoading = false, notFound = true)
                    }
                    return@launch
                }
                // The cache holds local text: load it into state without inference.
                // Visibility is controlled separately by summaryVisible. A failed
                // cache read must not hide the article.
                val cachedSummary = runCatching { loadSummary(articleId) }.getOrNull()
                _uiState.update {
                    it.copy(isLoading = false, article = article, summary = cachedSummary)
                }
                // Finishing this write matters for retention and read state, even if the
                // user taps back immediately and clears this ViewModel's scope.
                runCatching {
                    withContext(NonCancellable) { markRead(articleId) }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, article = null, loadFailed = true)
                }
            }
        }
    }
}
