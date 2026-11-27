package com.kalogsc.feedbil.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.data.RetentionSettingsStore
import com.kalogsc.feedbil.domain.RetentionSettings
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One-shot snackbar request, like the import confirmation on the feeds page. */
sealed interface SettingsEvent {
    data object RetentionSaved : SettingsEvent
}

data class SettingsUiState(
    val retention: RetentionSettings,
)

class SettingsViewModel(
    private val retentionSettings: RetentionSettingsStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState(retentionSettings.load()))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>()
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    fun setMaxAgeDays(days: Int?) = save(_uiState.value.retention.copy(maxAgeDays = days))

    fun setMaxArticlesPerFeed(count: Int?) = save(_uiState.value.retention.copy(maxArticlesPerFeed = count))

    private fun save(settings: RetentionSettings) {
        retentionSettings.save(settings)
        _uiState.update { it.copy(retention = settings) }
        viewModelScope.launch { _events.emit(SettingsEvent.RetentionSaved) }
    }
}
