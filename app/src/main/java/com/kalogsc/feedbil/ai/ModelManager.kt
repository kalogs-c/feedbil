package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.ModelSelectionStore
import com.kalogsc.feedbil.data.download.DownloadRepository
import com.kalogsc.feedbil.data.download.DownloadSpec
import com.kalogsc.feedbil.data.download.EpisodeDownloadStore
import com.kalogsc.feedbil.data.local.entity.DownloadEntity
import com.kalogsc.feedbil.domain.model.DownloadKind
import com.kalogsc.feedbil.domain.model.DownloadState
import com.kalogsc.feedbil.domain.model.ModelSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** Observable state of the on-device model file. */
sealed interface ModelState {
    data object NotDownloaded : ModelState
    data class Downloading(val bytes: Long, val total: Long) : ModelState
    data object Ready : ModelState
    data object Failed : ModelState
}

/**
 * Owns the model files' identity and validation. Gemma is downloaded by the
 * shared background transfer; a custom model is copied into one local slot.
 * Only one of them is active, and the summarizer reads [activeIdentity] per run.
 */
open class ModelManager(
    filesDir: File,
    private val downloads: EpisodeDownloadStore,
    private val expectedBytes: Long = EXPECTED_BYTES,
    private val selectionStore: ModelSelectionStore? = null,
    private val onActiveModelChanged: suspend () -> Unit = {},
    private val customFileName: String = CUSTOM_MODEL_FILE_NAME,
) {
    val modelFile = File(filesDir, DownloadRepository.MODEL_FILE_NAME)
    val customModelFile = File(filesDir, customFileName)

    private val _selection = MutableStateFlow(selectionStore?.load() ?: ModelSelection.Gemma)
    val selection: StateFlow<ModelSelection> = _selection.asStateFlow()

    private val storedCustom = selectionStore?.loadCustom()
    private val _custom = MutableStateFlow(storedCustom?.takeIf { isAvailable(it) })
    val customModel: StateFlow<ModelSelection.Custom?> = _custom.asStateFlow()

    /**
     * Changes on every activation, including a re-import into the same path, so
     * the native engine cannot outlive the file it loaded.
     */
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    val activePath: String
        get() = if (_selection.value is ModelSelection.Custom) customModelFile.path else modelFile.path

    val activeIdentity: ModelIdentity
        get() = ModelIdentity(activePath, "${_selection.value}:${_revision.value}")

    private val selectionMutex = Mutex()
    private val stateScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activationJob: Job? = null

    /** Gemma's transfer status, independent of which model is active. */
    private val _gemmaState: StateFlow<ModelState> = downloads.observe(DownloadEntity.MODEL_ID)
        .map { state ->
            when (state) {
                DownloadState.Queued -> ModelState.Downloading(0L, expectedBytes)
                is DownloadState.Downloading -> ModelState.Downloading(
                    state.bytes,
                    state.total ?: expectedBytes,
                )
                is DownloadState.Completed, DownloadState.NotDownloaded ->
                    if (isAvailable(ModelSelection.Gemma)) ModelState.Ready else ModelState.NotDownloaded
                is DownloadState.Failed -> ModelState.Failed
            }
        }
        .stateIn(
            scope = stateScope,
            started = SharingStarted.Eagerly,
            initialValue = if (isAvailable(ModelSelection.Gemma)) {
                ModelState.Ready
            } else {
                ModelState.NotDownloaded
            },
        )

    /** Open so tests can drive the status without a native engine. */
    open val gemmaState: StateFlow<ModelState> get() = _gemmaState

    open val state: StateFlow<ModelState> = _selection.flatMapLatest { current ->
        _gemmaState.map { downloadState ->
            if (current is ModelSelection.Custom) {
                if (isAvailable(current)) ModelState.Ready else ModelState.NotDownloaded
            } else {
                downloadState
            }
        }
    }.stateIn(
        scope = stateScope,
        started = SharingStarted.Eagerly,
        initialValue = if (isAvailable()) ModelState.Ready else ModelState.NotDownloaded,
    )

    init {
        if (modelFile.exists() && !isAvailable(ModelSelection.Gemma)) modelFile.delete()
        val current = _selection.value
        if (current is ModelSelection.Custom) {
            if (customModelFile.exists() && !isAvailable(current)) customModelFile.delete()
            if (!isAvailable(current)) {
                // A persisted selection with no file must not leave AI dead.
                selectionStore?.save(ModelSelection.Gemma)
                _selection.value = ModelSelection.Gemma
                stateScope.launch { onActiveModelChanged() }
            }
        }
    }

    /** A truncated or replaced file must never be given to the engine. */
    fun isAvailable(): Boolean = isAvailable(_selection.value)

    private fun isAvailable(selection: ModelSelection): Boolean = when (selection) {
        ModelSelection.Gemma -> modelFile.isFile && modelFile.length() == expectedBytes
        is ModelSelection.Custom -> customModelFile.isFile && customModelFile.length() == selection.bytes
    }

    /**
     * Enqueues the Gemma download. An absent Gemma file is not made active
     * until the transfer completes, so cancelling cannot strand a dead model.
     */
    open suspend fun download() {
        if (isAvailable(ModelSelection.Gemma)) {
            activationJob?.cancel()
            changeSelection(ModelSelection.Gemma)
            return
        }
        if (activationJob?.isActive == true) return
        activationJob = stateScope.launch {
            _gemmaState.first { it is ModelState.Ready }
            changeSelection(ModelSelection.Gemma)
        }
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

    /** Activates an imported file. A new file always invalidates old summaries. */
    suspend fun activateCustom(selection: ModelSelection.Custom) {
        activationJob?.cancel()
        _custom.value = selection
        changeSelection(selection, force = true)
    }

    /** Explicit cancellation for an in-flight Gemma transfer. */
    suspend fun cancelDownload() {
        activationJob?.cancel()
        downloads.cancel(DownloadEntity.MODEL_ID)
    }

    private suspend fun changeSelection(next: ModelSelection, force: Boolean = false) {
        selectionMutex.withLock {
            if (!force && _selection.value == next) return
            selectionStore?.save(next)
            _selection.value = next
            _revision.value++
            onActiveModelChanged()
        }
    }

    private companion object {
        const val MODEL_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/" +
                "resolve/main/gemma-4-E2B-it.litertlm"
        const val EXPECTED_BYTES = 2_588_147_712L
    }
}
