package com.kalogsc.feedbil.ui.settings

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.ModelFileImporter
import com.kalogsc.feedbil.ai.ModelImportResult
import com.kalogsc.feedbil.ai.ModelManager
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.data.download.DownloadPreferenceStore
import com.kalogsc.feedbil.domain.model.ModelSelection
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ModelConfigEvent {
    data class Message(@StringRes val textRes: Int) : ModelConfigEvent
}

data class ModelConfigUiState(
    val selection: ModelSelection = ModelSelection.Gemma,
    val modelState: ModelState = ModelState.NotDownloaded,
    val gemmaState: ModelState = ModelState.NotDownloaded,
    val customModel: ModelSelection.Custom? = null,
    val showSwitchConfirmation: Boolean = false,
    val showDownloadRationale: Boolean = false,
    val requestNotificationPermission: Boolean = false,
    val downloadPermissionDenied: Boolean = false,
)

/** The user's choice, held until the switch dialog is confirmed. */
private sealed interface PendingAction {
    data object DownloadGemma : PendingAction
    data object UseGemma : PendingAction
    data class UseCustom(val selection: ModelSelection.Custom) : PendingAction
}

class ModelConfigViewModel(
    private val modelManager: ModelManager,
    private val importer: ModelFileImporter,
    private val downloadPreferences: DownloadPreferenceStore? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ModelConfigUiState())
    val uiState: StateFlow<ModelConfigUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ModelConfigEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<ModelConfigEvent> = _events.asSharedFlow()

    private var pendingSwitch: PendingAction? = null
    private var pendingDownload: (suspend () -> Unit)? = null

    init {
        viewModelScope.launch {
            modelManager.selection.collect { selection ->
                _uiState.update { it.copy(selection = selection) }
            }
        }
        viewModelScope.launch {
            modelManager.state.collect { state ->
                _uiState.update { it.copy(modelState = state) }
            }
        }
        viewModelScope.launch {
            modelManager.gemmaState.collect { state ->
                _uiState.update { it.copy(gemmaState = state) }
            }
        }
        viewModelScope.launch {
            modelManager.customModel.collect { custom ->
                _uiState.update { it.copy(customModel = custom) }
            }
        }
    }

    fun onDownloadModel() {
        val action = PendingAction.DownloadGemma
        if (_uiState.value.selection is ModelSelection.Custom) {
            requestSwitch(action)
        } else {
            beginDownload()
        }
    }

    fun onUseGemma() {
        if (_uiState.value.selection is ModelSelection.Custom) {
            requestSwitch(PendingAction.UseGemma)
        }
    }

    fun onUseCustom(selection: ModelSelection.Custom) {
        if (_uiState.value.selection != selection) requestSwitch(PendingAction.UseCustom(selection))
    }

    fun onImport(uri: Uri) {
        viewModelScope.launch {
            when (val result = importer.import(uri)) {
                is ModelImportResult.Success -> requestSwitch(PendingAction.UseCustom(result.selection))
                ModelImportResult.InvalidFile -> message(R.string.model_config_import_invalid)
                ModelImportResult.Failed -> message(R.string.model_config_import_failed)
            }
        }
    }

    fun onConfirmSwitch() {
        val action = pendingSwitch
        pendingSwitch = null
        _uiState.update { it.copy(showSwitchConfirmation = false) }
        when (action) {
            is PendingAction.UseCustom -> activate {
                modelManager.activateCustom(action.selection)
            }
            PendingAction.UseGemma -> activate { modelManager.download() }
            PendingAction.DownloadGemma -> beginDownload()
            null -> Unit
        }
    }

    fun onDismissSwitch() {
        pendingSwitch = null
        _uiState.update { it.copy(showSwitchConfirmation = false) }
    }

    fun onCancelDownload() {
        viewModelScope.launch { runCatching { modelManager.cancelDownload() } }
    }

    fun onDownloadRationaleAllowed() {
        downloadPreferences?.markNotificationRationaleShown()
        _uiState.update {
            it.copy(showDownloadRationale = false, requestNotificationPermission = true)
        }
    }

    fun onDismissDownloadRationale() {
        pendingDownload = null
        _uiState.update { it.copy(showDownloadRationale = false) }
    }

    /** Called once the platform permission dialog has been opened. */
    fun onNotificationPermissionRequested() {
        _uiState.update { it.copy(requestNotificationPermission = false) }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(downloadPermissionDenied = !granted) }
        val action = pendingDownload ?: return
        pendingDownload = null
        viewModelScope.launch { runCatching { action() } }
    }

    private fun requestSwitch(action: PendingAction) {
        pendingSwitch = action
        _uiState.update { it.copy(showSwitchConfirmation = true) }
    }

    private fun beginDownload() {
        val action: suspend () -> Unit = { modelManager.download() }
        if (downloadPreferences == null) {
            // Tests without the permission UI keep direct, deterministic actions.
            viewModelScope.launch { runCatching { action() } }
            return
        }
        pendingDownload = action
        if (downloadPreferences.shouldShowNotificationRationale()) {
            _uiState.update { it.copy(showDownloadRationale = true) }
        } else {
            _uiState.update { it.copy(requestNotificationPermission = true) }
        }
    }

    /** Switching to an already available Gemma file never enqueues a download. */
    private fun activate(action: suspend () -> Unit) {
        viewModelScope.launch {
            val result = runCatching { action() }
            message(
                if (result.isSuccess) R.string.model_config_switched
                else R.string.model_config_switch_failed,
            )
        }
    }

    private fun message(@StringRes textRes: Int) {
        _events.tryEmit(ModelConfigEvent.Message(textRes))
    }
}
