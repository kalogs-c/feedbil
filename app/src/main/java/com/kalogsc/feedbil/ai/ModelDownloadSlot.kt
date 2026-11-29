package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.download.DownloadSpec
import com.kalogsc.feedbil.data.download.EpisodeDownloadStore
import com.kalogsc.feedbil.domain.model.DownloadKind
import com.kalogsc.feedbil.domain.model.DownloadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/**
 * File, availability and transfer state of one model spec. The shared
 * [EpisodeDownloadStore] still owns the `.part` + byte-count transfer logic, so
 * adding a second model here does not duplicate the download pipeline.
 */
internal class ModelDownloadSlot(
    filesDir: File,
    private val downloads: EpisodeDownloadStore,
    val spec: ModelSpec,
    scope: CoroutineScope,
) {
    val file = File(filesDir, spec.fileName)

    private val downloadState = MutableStateFlow<DownloadState>(DownloadState.NotDownloaded)

    val state: StateFlow<ModelState> = downloadState
        .map { state ->
            when (state) {
                DownloadState.Queued -> ModelState.Downloading(0L, spec.expectedBytes)
                is DownloadState.Downloading -> ModelState.Downloading(
                    state.bytes,
                    state.total ?: spec.expectedBytes,
                )
                is DownloadState.Completed, DownloadState.NotDownloaded ->
                    if (isAvailable()) ModelState.Ready else ModelState.NotDownloaded
                is DownloadState.Failed -> ModelState.Failed
            }
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = if (isAvailable()) ModelState.Ready else ModelState.NotDownloaded,
        )

    init {
        scope.launch {
            downloads.observe(spec.id).collect { downloadState.value = it }
        }
    }

    fun isAvailable(): Boolean = file.isFile && file.length() == spec.expectedBytes

    fun deleteIfInvalid() {
        if (file.exists() && !isAvailable()) file.delete()
    }

    suspend fun download() {
        if (isAvailable()) return
        if (downloadState.value is DownloadState.Queued ||
            downloadState.value is DownloadState.Downloading
        ) {
            return
        }
        downloads.enqueue(
            DownloadSpec(
                id = spec.id,
                kind = DownloadKind.MODEL,
                articleId = null,
                url = spec.url,
                title = "",
                expectedBytes = spec.expectedBytes,
                fileName = spec.fileName,
            ),
        )
    }

    suspend fun cancel() {
        downloads.cancel(spec.id)
    }
}
