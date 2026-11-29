package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.ModelSelectionStore
import com.kalogsc.feedbil.data.download.EpisodeDownloadStore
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

/** Observable state of any on-device model file. */
sealed interface ModelState {
    data object NotDownloaded : ModelState
    data class Downloading(val bytes: Long, val total: Long) : ModelState
    data object Ready : ModelState
    data object Failed : ModelState
}

/**
 * Owns the identity and validation of the on-device model files. Each model is
 * a spec-driven [ModelDownloadSlot] over the shared download store; summary
 * selection and its cached-summary invalidation stay exactly as before, while
 * the embedding model gets its own file and transfer id.
 */
open class ModelManager(
    filesDir: File,
    downloads: EpisodeDownloadStore,
    expectedBytes: Long = ModelSpec.GEMMA.expectedBytes,
    private val selectionStore: ModelSelectionStore? = null,
    private val onActiveModelChanged: suspend () -> Unit = {},
    private val customFileName: String = CUSTOM_MODEL_FILE_NAME,
    embeddingSpec: ModelSpec = ModelSpec.EMBEDDING,
) {
    private val stateScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val gemmaSlot = ModelDownloadSlot(
        filesDir = filesDir,
        downloads = downloads,
        spec = ModelSpec.GEMMA.copy(expectedBytes = expectedBytes),
        scope = stateScope,
    )
    private val embeddingSlot = ModelDownloadSlot(
        filesDir = filesDir,
        downloads = downloads,
        spec = embeddingSpec,
        scope = stateScope,
    )

    val modelFile get() = gemmaSlot.file
    val customModelFile = File(filesDir, customFileName)
    val embeddingFile get() = embeddingSlot.file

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
    private var activationJob: Job? = null

    /** Gemma's transfer status, independent of which summary model is active. */
    open val gemmaState: StateFlow<ModelState> get() = gemmaSlot.state

    /** Transfer status of the daily-recommendation embedding model. */
    open val embeddingState: StateFlow<ModelState> get() = embeddingSlot.state

    open val state: StateFlow<ModelState> = _selection.flatMapLatest { current ->
        gemmaSlot.state.map { downloadState ->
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
        gemmaSlot.deleteIfInvalid()
        embeddingSlot.deleteIfInvalid()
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

    /** A truncated or replaced summary model file must never reach the engine. */
    fun isAvailable(): Boolean = isAvailable(_selection.value)

    private fun isAvailable(selection: ModelSelection): Boolean = when (selection) {
        ModelSelection.Gemma -> gemmaSlot.isAvailable()
        is ModelSelection.Custom -> customModelFile.isFile && customModelFile.length() == selection.bytes
    }

    /** A truncated or replaced embedding model file must never reach the engine. */
    fun isEmbeddingAvailable(): Boolean = embeddingSlot.isAvailable()

    /**
     * Enqueues the Gemma download. An absent Gemma file is not made active
     * until the transfer completes, so cancelling cannot strand a dead model.
     */
    open suspend fun download() {
        if (gemmaSlot.isAvailable()) {
            activationJob?.cancel()
            changeSelection(ModelSelection.Gemma)
            return
        }
        if (activationJob?.isActive == true) return
        activationJob = stateScope.launch {
            gemmaSlot.state.first { it is ModelState.Ready }
            changeSelection(ModelSelection.Gemma)
        }
        gemmaSlot.download()
    }

    /** Enqueues the embedding-model download; it has no active selection. */
    open suspend fun downloadEmbedding() {
        embeddingSlot.download()
    }

    /** Activates an imported summary model. A new file always invalidates summaries. */
    suspend fun activateCustom(selection: ModelSelection.Custom) {
        activationJob?.cancel()
        _custom.value = selection
        changeSelection(selection, force = true)
    }

    /** Explicit cancellation for an in-flight Gemma transfer. */
    suspend fun cancelDownload() {
        activationJob?.cancel()
        gemmaSlot.cancel()
    }

    suspend fun cancelEmbeddingDownload() {
        embeddingSlot.cancel()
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
}
