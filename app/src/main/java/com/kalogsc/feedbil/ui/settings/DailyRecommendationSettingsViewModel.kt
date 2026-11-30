package com.kalogsc.feedbil.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.data.DailyRecommendationSettingsStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DailyRecommendationSettingsUiState(
    val enabled: Boolean = false,
    val showNotificationRationale: Boolean = false,
    val requestNotificationPermission: Boolean = false,
)

/** One-shot messages from the daily recommendation settings page. */
sealed interface DailyRecommendationSettingsEvent {
    data object Enabled : DailyRecommendationSettingsEvent
    data object Disabled : DailyRecommendationSettingsEvent
    data object PermissionDenied : DailyRecommendationSettingsEvent
    data object DownloadFailed : DailyRecommendationSettingsEvent
}

/**
 * D3: an explicit opt-in that requests POST_NOTIFICATIONS and starts the
 * anonymous embedding-model download. A denial is persisted so the app never
 * re-prompts; granting the permission later in system settings still lets the
 * user turn the feature on. The large summary model is never started here.
 */
class DailyRecommendationSettingsViewModel(
    private val store: DailyRecommendationSettingsStore,
    private val hasNotificationPermission: () -> Boolean,
    private val startEmbeddingDownload: suspend () -> Unit,
    private val schedule: () -> Unit,
    private val cancel: () -> Unit,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DailyRecommendationSettingsUiState(enabled = store.isEnabled()),
    )
    val uiState: StateFlow<DailyRecommendationSettingsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<DailyRecommendationSettingsEvent>()
    val events: SharedFlow<DailyRecommendationSettingsEvent> = _events.asSharedFlow()

    private var pendingEnable = false

    fun setEnabled(enabled: Boolean) {
        if (!enabled) {
            pendingEnable = false
            store.setEnabled(false)
            cancel()
            _uiState.update { it.copy(enabled = false) }
            send(DailyRecommendationSettingsEvent.Disabled)
            return
        }
        // The rationale explains the ~165 MB download, so it is shown even to
        // users who already granted notifications (including API < 33). A prior
        // denial implies it was already shown, so this cannot nag again.
        if (store.shouldShowNotificationRationale()) {
            pendingEnable = true
            _uiState.update {
                it.copy(
                    showNotificationRationale = true,
                    requestNotificationPermission = false,
                )
            }
            return
        }
        if (hasNotificationPermission()) {
            enable()
            return
        }
        if (store.isPermissionDenied()) {
            send(DailyRecommendationSettingsEvent.PermissionDenied)
            return
        }
        pendingEnable = true
        _uiState.update { it.copy(requestNotificationPermission = true) }
    }

    fun onRationaleAllowed() {
        store.markNotificationRationaleShown()
        _uiState.update {
            it.copy(showNotificationRationale = false, requestNotificationPermission = false)
        }
        if (hasNotificationPermission()) {
            pendingEnable = false
            enable()
        } else {
            _uiState.update { it.copy(requestNotificationPermission = true) }
        }
    }

    fun onRationaleDismissed() {
        pendingEnable = false
        store.markNotificationRationaleShown()
        _uiState.update { it.copy(showNotificationRationale = false) }
    }

    /** Called once the platform permission dialog has been opened. */
    fun onPermissionRequested() {
        _uiState.update { it.copy(requestNotificationPermission = false) }
    }

    fun onPermissionResult(granted: Boolean) {
        val shouldEnable = pendingEnable && granted
        pendingEnable = false
        if (shouldEnable) {
            enable()
        } else if (!granted) {
            store.markPermissionDenied(true)
            _uiState.update { it.copy(requestNotificationPermission = false) }
            send(DailyRecommendationSettingsEvent.PermissionDenied)
        }
    }

    private fun enable() {
        store.markPermissionDenied(false)
        store.setEnabled(true)
        schedule()
        _uiState.update {
            it.copy(
                enabled = true,
                showNotificationRationale = false,
                requestNotificationPermission = false,
            )
        }
        send(DailyRecommendationSettingsEvent.Enabled)
        viewModelScope.launch {
            runCatching { startEmbeddingDownload() }
                .onFailure { send(DailyRecommendationSettingsEvent.DownloadFailed) }
        }
    }

    private fun send(event: DailyRecommendationSettingsEvent) {
        viewModelScope.launch { _events.emit(event) }
    }
}
