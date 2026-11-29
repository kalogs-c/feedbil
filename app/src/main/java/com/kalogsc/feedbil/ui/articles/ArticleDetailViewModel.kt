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
import com.kalogsc.feedbil.data.download.DownloadPreferenceStore
import com.kalogsc.feedbil.data.download.DownloadSpec
import com.kalogsc.feedbil.data.download.EpisodeDownloadStore
import com.kalogsc.feedbil.data.local.entity.DownloadEntity
import com.kalogsc.feedbil.domain.HttpUrlValidator
import com.kalogsc.feedbil.domain.model.DownloadKind
import com.kalogsc.feedbil.domain.model.DownloadState
import com.kalogsc.feedbil.domain.ShareContent
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.playback.PodcastPlayer
import com.kalogsc.feedbil.playback.PlaybackSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class ArticleDetailUiState(
    val isLoading: Boolean = true,
    val article: Article? = null,
    /** Feed name resolved when the article was loaded; null when unavailable. */
    val feedName: String? = null,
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
    /** Short AI-share summary text streamed so far; never shareable until Success. */
    val shareDraft: String? = null,
    /** Final short summary for sharing, kept in this screen's memory only. */
    val shareSummary: String? = null,
    val shareLoading: Boolean = false,
    /** Controls the read-only preview shown before the system chooser. */
    val showSharePreview: Boolean = false,
    val showAiShareFallback: Boolean = false,
    val showModelDownloadDialog: Boolean = false,
    /** Feed-supplied chapters for a podcast article; empty for text articles. */
    val chapters: List<Chapter> = emptyList(),
    /** Last stored offset; used when this episode must be prepared from scratch. */
    val savedPositionMs: Long? = null,
    val player: PlaybackSnapshot = PlaybackSnapshot(),
    val downloadState: DownloadState = DownloadState.NotDownloaded,
    val showDownloadRationale: Boolean = false,
    val downloadPermissionDenied: Boolean = false,
) {
    /** The chapter currently being heard, by playback order. */
    val currentChapter: Chapter?
        get() = chapters.lastOrNull { it.startMs <= player.positionMs }

    /** A finished download is played from disk; otherwise the feed URL streams. */
    val audioLocation: String?
        get() {
            val article = article ?: return null
            val path = (downloadState as? DownloadState.Completed)?.path
            return path?.let { File(it).toURI().toString() } ?: article.audioUrl
        }
}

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
    private val playbackController: PodcastPlayer? = null,
    private val loadChapters: suspend (Long) -> List<Chapter> = { emptyList() },
    private val loadPlaybackPosition: suspend (Long) -> Long? = { null },
    private val savePlaybackPosition: suspend (Long, Long) -> Unit = { _, _ -> },
    private val downloads: EpisodeDownloadStore? = null,
    private val downloadPreferences: DownloadPreferenceStore? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val loadFeedName: suspend (Long) -> String? = { null },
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

    /** One-shot request for the platform notification permission dialog. */
    private val _requestNotificationPermission = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val requestNotificationPermission: SharedFlow<Unit> = _requestNotificationPermission.asSharedFlow()

    /** Kept across the rationale and permission dialogs before enqueueing. */
    private var pendingDownloadAction: (suspend () -> Unit)? = null

    /** Only wraps the short enqueue action; the transfer itself is WorkManager work. */
    private var downloadJob: Job? = null

    /** Held so cancelling the preview can abort an in-flight share generation. */
    private var shareJob: Job? = null

    /**
     * Incremented whenever a share generation is cancelled or superseded. A
     * late Success/Failure from an old flow must not reopen the preview after
     * the user cancelled, shared normally, or left the screen.
     */
    private var shareGeneration = 0

    /** Last time this episode's offset was written; a wall-clock throttle. */
    private var lastPositionSaveAtMs = 0L

    /** Keeps pause, throttle, end and exit writes in the order they were issued. */
    private val positionWriteMutex = Mutex()

    init {
        load()
        downloads?.let { store ->
            viewModelScope.launch {
                store.observe(articleId).collect { state ->
                    _uiState.update { it.copy(downloadState = state) }
                }
            }
        }
        modelManager?.let { manager ->
            viewModelScope.launch {
                manager.state.collect { state ->
                    _uiState.update { it.copy(modelState = state) }
                    if (state is ModelState.Ready && _uiState.value.showModelDownloadDialog) {
                        dismissModelDownloadDialog()
                    }
                }
            }
        }
        playbackController?.let { player ->
            val articleMediaId = articleId.toString()
            viewModelScope.launch {
                var endHandled = false
                player.state.collect { snapshot ->
                    // Read the previous state before publishing the snapshot:
                    // the pause detection below depends on that comparison.
                    val wasPlayingThis = _uiState.value.player.let {
                        it.isPlaying && it.mediaId == articleMediaId
                    }
                    _uiState.update { it.copy(player = snapshot) }
                    val belongsHere = snapshot.mediaId == articleMediaId
                    if (snapshot.isLoading) endHandled = false
                    when {
                        snapshot.isEnded && belongsHere -> {
                            if (!endHandled) {
                                endHandled = true
                                _uiState.update { it.copy(savedPositionMs = null) }
                                persistPosition(0L)
                            }
                            lastPositionSaveAtMs = 0L
                        }
                        snapshot.isPlaying && belongsHere -> {
                            // Time-based throttle: listener callbacks and buffering
                            // cycles emit far more often than the 1-second ticker.
                            val now = clock()
                            if (now - lastPositionSaveAtMs >= POSITION_SAVE_INTERVAL_MS) {
                                lastPositionSaveAtMs = now
                                persistPosition(snapshot.positionMs)
                            }
                        }
                        wasPlayingThis && !snapshot.isPlaying && belongsHere && !snapshot.isEnded -> {
                            persistPosition(snapshot.positionMs)
                            lastPositionSaveAtMs = 0L
                        }
                        !snapshot.isPlaying -> lastPositionSaveAtMs = 0L
                    }
                }
            }
        }
    }

    fun retry() {
        load()
    }

    /** Toggles play/pause for this article's audio, restoring the saved offset. */
    fun onPlayPause() {
        val current = _uiState.value
        val article = current.article ?: return
        val url = current.audioLocation ?: return
        val player = playbackController ?: return
        val loadedThisArticle = current.player.mediaId == article.id.toString()
        val playingThisArticle = current.player.isPlaying && loadedThisArticle
        viewModelScope.launch {
            runCatching {
                if (playingThisArticle) {
                    player.pause()
                    persistPosition(current.player.positionMs)
                } else {
                    if (!loadedThisArticle) {
                        player.load(
                            audioUrl = url,
                            mediaId = article.id.toString(),
                            title = article.title ?: "",
                            startPositionMs = current.savedPositionMs ?: 0L,
                        )
                    }
                    player.resume()
                    _uiState.update { it.copy(savedPositionMs = null) }
                    lastPositionSaveAtMs = clock()
                }
            }
        }
    }

    /** Seeks for a chapter row or an inline timestamp. */
    fun onSeekTo(positionMs: Long) {
        val player = playbackController ?: return
        val current = _uiState.value
        val article = current.article ?: return
        val url = current.audioLocation ?: return
        viewModelScope.launch {
            runCatching {
                if (current.player.mediaId == article.id.toString()) {
                    player.seekTo(positionMs)
                } else {
                    // A chapter/timestamp tap on a different episode starts this
                    // one at that offset instead of seeking the wrong audio.
                    player.load(
                        audioUrl = url,
                        mediaId = article.id.toString(),
                        title = article.title ?: "",
                        startPositionMs = positionMs,
                    )
                    player.resume()
                    _uiState.update { it.copy(savedPositionMs = null) }
                    lastPositionSaveAtMs = clock()
                }
            }
            persistPosition(positionMs)
        }
    }

    fun onChapterClick(chapter: Chapter) = onSeekTo(chapter.startMs)

    fun onTimestampClick(startMs: Long) = onSeekTo(startMs)

    /** Called when the screen stops, so leaving the article keeps the offset. */
    fun savePositionOnExit() {
        val current = _uiState.value
        if (current.audioLocation == null) return
        if (current.player.mediaId != current.article?.id?.toString()) return
        // A finished episode resets its offset to 0; never overwrite that with
        // the final position when the user navigates away afterwards.
        if (current.player.isEnded) {
            persistPosition(0L)
            return
        }
        persistPosition(current.player.positionMs)
    }

    private fun persistPosition(positionMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            positionWriteMutex.withLock {
                runCatching { savePlaybackPosition(articleId, positionMs.coerceAtLeast(0L)) }
            }
        }
    }

    /** Starts the rationale → permission → enqueue flow for this episode. */
    fun requestEpisodeDownload() {
        val article = _uiState.value.article ?: return
        val url = article.audioUrl ?: return
        if (_uiState.value.downloadState is DownloadState.Completed) return
        val spec = DownloadSpec(
            id = article.id,
            kind = DownloadKind.EPISODE,
            articleId = article.id,
            url = url,
            title = article.title.orEmpty(),
        )
        beginDownload { downloads?.enqueue(spec) }
    }

    private fun beginDownload(action: suspend () -> Unit) {
        if (downloadPreferences == null) {
            // Tests without the permission UI keep direct, deterministic actions.
            downloadJob = viewModelScope.launch { runCatching { action() } }
            return
        }
        pendingDownloadAction = action
        if (downloadPreferences.shouldShowNotificationRationale()) {
            _uiState.update { it.copy(showDownloadRationale = true) }
        } else {
            _requestNotificationPermission.tryEmit(Unit)
        }
    }

    fun onDownloadRationaleAllowed() {
        downloadPreferences?.markNotificationRationaleShown()
        _uiState.update { it.copy(showDownloadRationale = false) }
        _requestNotificationPermission.tryEmit(Unit)
    }

    fun dismissDownloadRationale() {
        pendingDownloadAction = null
        _uiState.update { it.copy(showDownloadRationale = false) }
    }

    /** The download is started even when the user declines notifications. */
    fun onNotificationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(downloadPermissionDenied = !granted) }
        val action = pendingDownloadAction ?: return
        pendingDownloadAction = null
        downloadJob = viewModelScope.launch { runCatching { action() } }
    }

    fun cancelEpisodeDownload() {
        val id = _uiState.value.article?.id ?: return
        viewModelScope.launch { runCatching { downloads?.cancel(id) } }
    }

    fun removeEpisodeDownload() {
        val id = _uiState.value.article?.id ?: return
        viewModelScope.launch { runCatching { downloads?.removeCompleted(id) } }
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
        if (manager.state.value is ModelState.Downloading) {
            _uiState.update { it.copy(showModelDownloadDialog = true) }
            return
        }
        _uiState.update {
            it.copy(showAiShareFallback = false, showModelDownloadDialog = true)
        }
        beginDownload { manager.download() }
    }

    /** Dismisses the popup while the background transfer keeps running. */
    fun keepReadingDuringModelDownload() {
        dismissModelDownloadDialog()
    }

    fun dismissModelDownloadDialog() {
        _uiState.update { it.copy(showModelDownloadDialog = false) }
    }

    fun cancelModelDownload() {
        pendingDownloadAction = null
        _uiState.update { it.copy(showDownloadRationale = false) }
        downloadJob?.cancel()
        downloadJob = null
        viewModelScope.launch { runCatching { downloads?.cancel(DownloadEntity.MODEL_ID) } }
        dismissModelDownloadDialog()
    }

    /** Shares the title and source URL. This action never runs inference. */
    fun shareNormal() {
        val article = _uiState.value.article ?: return
        val url = sourceUrl(article) ?: return
        // Choosing normal share cancels a pending AI share so inference
        // finishing later cannot open a second chooser or preview.
        cancelShareGeneration()
        _uiState.update {
            it.copy(
                showAiShareFallback = false,
                showSharePreview = false,
                shareLoading = false,
                shareDraft = null,
            )
        }
        _shareContent.tryEmit(ShareContent.Normal(title = article.title, url = url))
    }

    /**
     * Reuses the short share summary generated earlier in this screen session,
     * or generates one with the dedicated share prompt. The preview opens on
     * the first streamed token and the chooser only opens after confirmation.
     */
    fun shareWithAi() {
        val current = _uiState.value
        val article = current.article ?: return
        if (sourceUrl(article) == null) return
        if (shareJob?.isActive == true) return

        if (current.shareSummary != null) {
            _uiState.update { it.copy(showSharePreview = true) }
            return
        }
        if (current.modelState !is ModelState.Ready || summarizer == null) {
            _uiState.update { it.copy(showAiShareFallback = true) }
            return
        }
        generateShareSummary()
    }

    /** Sends the finished share text. The button is disabled while streaming. */
    fun confirmShare() {
        val current = _uiState.value
        if (current.shareLoading || !current.showSharePreview) return
        val article = current.article ?: return
        val url = sourceUrl(article) ?: return
        // Only a finished summary is sendable; a draft always has shareLoading = true.
        val text = current.shareSummary ?: return
        _uiState.update { it.copy(showSharePreview = false) }
        _shareContent.tryEmit(ShareContent.Ai(text, url))
    }

    /** Closes the preview and aborts generation; a finished summary is kept for reuse. */
    fun cancelSharePreview() {
        cancelShareGeneration()
        _uiState.update {
            it.copy(shareLoading = false, shareDraft = null, showSharePreview = false)
        }
    }

    fun dismissAiShareFallback() {
        _uiState.update { it.copy(showAiShareFallback = false) }
    }

    /**
     * Generates the reading summary with the reading prompt. This path is
     * independent from AI sharing, which uses a shorter prompt and its own
     * preview. Reveals the summary area so streaming text and errors are seen.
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
        val input = SummaryPromptBuilder.buildForReading(prepared)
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

    /**
     * Generates the short share summary with the sharing prompt. The preview
     * opens on the first streamed token; only the final text is shareable.
     */
    private fun generateShareSummary() {
        val activeSummarizer = summarizer ?: return
        val article = _uiState.value.article ?: return
        val prepared = SummaryInputBuilder.prepare(article)
        if (prepared == null) {
            setShareFailure()
            return
        }
        val input = SummaryPromptBuilder.buildForSharing(prepared)
        val generation = ++shareGeneration
        _uiState.update {
            it.copy(shareLoading = true, shareDraft = null, showSharePreview = false)
        }
        shareJob = viewModelScope.launch {
            try {
                activeSummarizer.summarize(input).collect { result ->
                    if (generation != shareGeneration) return@collect
                    when (result) {
                        is SummaryResult.InProgress -> _uiState.update {
                            it.copy(shareDraft = result.text, showSharePreview = true)
                        }
                        is SummaryResult.Success -> setShareSuccess(result.text)
                        is SummaryResult.Failure -> setShareFailure()
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                if (generation == shareGeneration) setShareFailure()
            }
        }
    }

    /** Invalidates a running generation before cancelling it, so late results are ignored. */
    private fun cancelShareGeneration() {
        shareGeneration++
        shareJob?.cancel()
        shareJob = null
    }

    private fun setShareSuccess(text: String) {
        _uiState.update {
            it.copy(
                shareSummary = text,
                shareDraft = null,
                shareLoading = false,
                showSharePreview = true,
            )
        }
    }

    private fun setShareFailure() {
        _uiState.update {
            it.copy(
                shareLoading = false,
                shareDraft = null,
                showSharePreview = false,
                showAiShareFallback = true,
            )
        }
    }

    private suspend fun setSummarySuccess(text: String) {
        _uiState.update { it.copy(summary = text, summaryDraft = null, summaryLoading = false) }
        // Leaving the screen clears this ViewModel's scope, so the cache write
        // must happen even if cancellation arrives after inference finished.
        // A storage failure is swallowed: reading still works.
        withContext(NonCancellable) {
            runCatching { saveSummary(articleId, text) }
        }
    }

    private fun setSummaryFailure(error: SummaryError) {
        _uiState.update {
            it.copy(
                summaryError = error,
                summaryVisible = true,
                summaryDraft = null,
                summaryLoading = false,
            )
        }
    }

    private fun load() {
        cancelShareGeneration()
        _uiState.update {
            it.copy(
                isLoading = true,
                article = null,
                feedName = null,
                notFound = false,
                loadFailed = false,
                summary = null,
                summaryDraft = null,
                summaryVisible = false,
                summaryLoading = false,
                summaryError = null,
                shareDraft = null,
                shareSummary = null,
                shareLoading = false,
                showSharePreview = false,
                showAiShareFallback = false,
                showModelDownloadDialog = false,
                chapters = emptyList(),
                savedPositionMs = null,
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
                val feedName = runCatching { loadFeedName(article.feedId) }.getOrNull()
                val chapters = runCatching { loadChapters(articleId) }.getOrDefault(emptyList())
                val savedPosition = runCatching { loadPlaybackPosition(articleId) }.getOrNull()
                // Finishing this write matters for retention and read state, even if the
                // user taps back immediately and clears this ViewModel's scope.
                runCatching {
                    withContext(NonCancellable) { markRead(articleId) }
                }
                // Re-preparing the episode already in the shared player would
                // interrupt playback on reopen; adopt its live state instead.
                val player = playbackController
                val mediaId = article.id.toString()
                val liveSnapshot = player?.state?.value?.takeIf { it.mediaId == mediaId }
                if (liveSnapshot == null) {
                    // Resolve the source synchronously: the observed download
                    // state may not have reached the UI flow yet on a cold open.
                    val offlinePath = downloads?.completedPath(articleId)
                    val source = offlinePath?.let { File(it).toURI().toString() }
                        ?: article.audioUrl
                    source?.let { url ->
                        runCatching {
                            player?.load(
                                audioUrl = url,
                                mediaId = mediaId,
                                title = article.title ?: "",
                                startPositionMs = savedPosition ?: 0L,
                            )
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        article = article,
                        feedName = feedName,
                        summary = cachedSummary,
                        chapters = chapters,
                        savedPositionMs = savedPosition?.takeIf { position -> position > 0L },
                        player = liveSnapshot ?: it.player,
                    )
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

    /** A linkless article has nothing to open or share. */
    private fun sourceUrl(article: Article): String? =
        article.link?.let(HttpUrlValidator::sanitize)

    private companion object {
        /** A coarse throttle avoids per-second DB writes during playback. */
        const val POSITION_SAVE_INTERVAL_MS = 30_000L
    }
}
