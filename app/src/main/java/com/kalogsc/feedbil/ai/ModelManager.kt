package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.download.DownloadSpec
import com.kalogsc.feedbil.data.download.DownloadRepository
import com.kalogsc.feedbil.data.download.EpisodeDownloadStore
import com.kalogsc.feedbil.data.local.entity.DownloadEntity
import com.kalogsc.feedbil.domain.model.DownloadKind
import com.kalogsc.feedbil.domain.model.DownloadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.File

/** Observable state of the on-device model file. */
sealed interface ModelState {
    data object NotDownloaded : ModelState
    data class Downloading(val bytes: Long, val total: Long) : ModelState
    data object Ready : ModelState
    data object Failed : ModelState
}

/**
 * Owns the model file's identity and validation. The transfer itself is a
 * normal background download, so leaving the app never cancels it and the
 * state survives a process restart through the download repository.
 */
open class ModelManager(
    filesDir: File,
    private val downloads: EpisodeDownloadStore,
    private val expectedBytes: Long = EXPECTED_BYTES,
) {
    val modelFile = File(filesDir, DownloadRepository.MODEL_FILE_NAME)
    val modelPath: String get() = modelFile.path

    open val state: StateFlow<ModelState> = downloads.observe(DownloadEntity.MODEL_ID)
        .map { downloadState ->
            when (downloadState) {
                DownloadState.Queued -> ModelState.Downloading(0L, expectedBytes)
                is DownloadState.Downloading -> ModelState.Downloading(
                    downloadState.bytes,
                    downloadState.total ?: expectedBytes,
                )
                is DownloadState.Completed ->
                    if (isAvailable()) ModelState.Ready else ModelState.NotDownloaded
                is DownloadState.Failed -> ModelState.Failed
                DownloadState.NotDownloaded ->
                    if (isAvailable()) ModelState.Ready else ModelState.NotDownloaded
            }
        }
        .stateIn(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            started = SharingStarted.Eagerly,
            initialValue = if (isAvailable()) ModelState.Ready else ModelState.NotDownloaded,
        )

    /** A truncated or replaced file must never be given to the engine. */
    fun isAvailable(): Boolean = modelFile.isFile && modelFile.length() == expectedBytes

    init {
        if (modelFile.exists() && !isAvailable()) modelFile.delete()
    }

    /** Enqueues the model download; the worker reports progress and completion. */
    open suspend fun download() {
        if (isAvailable()) return
        downloads.enqueue(
            DownloadSpec(
                id = DownloadEntity.MODEL_ID,
                kind = DownloadKind.MODEL,
                articleId = null,
                url = MODEL_URL,
                title = "",
                expectedBytes = expectedBytes,
            ),
        )
    }

    private companion object {
        const val MODEL_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/" +
                "resolve/main/gemma-4-E2B-it.litertlm"
        const val EXPECTED_BYTES = 2_588_147_712L
    }
}
