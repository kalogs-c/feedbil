package com.kalogsc.feedbil.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.data.BackgroundSyncSettingsStore
import com.kalogsc.feedbil.data.sync.FeedSyncScheduler
import com.kalogsc.feedbil.data.sync.SyncNotificationPreferenceStore
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One-shot messages from the settings page. */
sealed interface BackgroundSyncEvent {
    data object Saved : BackgroundSyncEvent
    data object NotificationDenied : BackgroundSyncEvent
}

data class BackgroundSyncUiState(
    val settings: BackgroundSyncSettings,
    val showNotificationRationale: Boolean = false,
    val requestNotificationPermission: Boolean = false,
    val showBatteryWarning: Boolean = false,
)

/**
 * Keeps the opt-in switch, the interval and the notification preference in one
 * place. Work is (re)scheduled only when a value that affects it changes; the
 * notify flag is read by the worker at run time, so toggling it needs no
 * WorkManager mutation.
 */
class BackgroundSyncViewModel(
    private val store: BackgroundSyncSettingsStore,
    private val scheduler: FeedSyncScheduler,
    private val notificationPreferences: SyncNotificationPreferenceStore?,
    private val hasNotificationPermission: () -> Boolean = { false },
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackgroundSyncUiState(store.load()))
    val uiState: StateFlow<BackgroundSyncUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<BackgroundSyncEvent>()
    val events: SharedFlow<BackgroundSyncEvent> = _events.asSharedFlow()

    private var pendingNotify = false

    fun setEnabled(enabled: Boolean) {
        val wasEnabled = _uiState.value.settings.enabled
        save(_uiState.value.settings.copy(enabled = enabled))
        // Battery restrictions are invisible to the app and can silently stop
        // background work, so warn on every activation rather than only once.
        if (enabled && !wasEnabled) {
            _uiState.update { it.copy(showBatteryWarning = true) }
        }
    }

    /** Dismisses the battery warning without changing sync settings. */
    fun onBatteryWarningDismissed() {
        _uiState.update { it.copy(showBatteryWarning = false) }
    }

    fun setInterval(intervalMillis: Long) {
        val interval = BackgroundSyncSettings.sanitizeInterval(intervalMillis)
        if (interval == _uiState.value.settings.intervalMillis) return
        save(_uiState.value.settings.copy(intervalMillis = interval))
    }

    fun setNotify(enabled: Boolean) {
        if (!enabled) {
            save(_uiState.value.settings.copy(notify = false))
            return
        }
        if (hasNotificationPermission()) {
            save(_uiState.value.settings.copy(notify = true))
            return
        }
        pendingNotify = true
        val showRationale = notificationPreferences?.shouldShowNotificationRationale() == true
        _uiState.update {
            it.copy(
                showNotificationRationale = showRationale,
                requestNotificationPermission = !showRationale,
            )
        }
    }

    fun onNotificationRationaleAllowed() {
        notificationPreferences?.markNotificationRationaleShown()
        _uiState.update {
            it.copy(showNotificationRationale = false, requestNotificationPermission = true)
        }
    }

    fun onDismissNotificationRationale() {
        pendingNotify = false
        _uiState.update { it.copy(showNotificationRationale = false) }
    }

    /** Called once the platform permission dialog has been opened. */
    fun onNotificationPermissionRequested() {
        _uiState.update { it.copy(requestNotificationPermission = false) }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        val enable = pendingNotify && granted
        pendingNotify = false
        if (enable) {
            save(_uiState.value.settings.copy(notify = true))
        } else if (!granted) {
            viewModelScope.launch { _events.emit(BackgroundSyncEvent.NotificationDenied) }
        }
    }

    private fun save(settings: BackgroundSyncSettings) {
        val previous = _uiState.value.settings
        store.save(settings)
        // The worker reads `notify` at run time, so a notify-only change must
        // not disturb a schedule that is already running.
        if (settings.enabled != previous.enabled ||
            settings.intervalMillis != previous.intervalMillis
        ) {
            if (settings.enabled) scheduler.enable(settings.intervalMillis) else scheduler.disable()
        }
        _uiState.update { it.copy(settings = settings) }
        viewModelScope.launch { _events.emit(BackgroundSyncEvent.Saved) }
    }
}
