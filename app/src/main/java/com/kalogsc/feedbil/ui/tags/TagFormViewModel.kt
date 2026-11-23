package com.kalogsc.feedbil.ui.tags

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.data.TagUpdateError
import com.kalogsc.feedbil.data.TagUpdateResult
import com.kalogsc.feedbil.domain.TagInputError
import com.kalogsc.feedbil.domain.TagInputValidator
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.ui.theme.HsvColor
import com.kalogsc.feedbil.ui.theme.hsvColor
import com.kalogsc.feedbil.ui.theme.tagColorFromHex
import com.kalogsc.feedbil.ui.theme.toHsvColor
import com.kalogsc.feedbil.ui.theme.toTagColorHex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class TagFormUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val name: String = "",
    /** HSV is the source of truth: a grey colour has no recoverable hue. */
    val hsv: HsvColor = HsvColor(hue = 0f, saturation = 0f, value = 1f),
    val nameError: TagInputError? = null,
    val saveError: TagUpdateError? = null,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val feeds: List<Feed> = emptyList(),
    val attachedFeedIds: Set<Long> = emptySet(),
    val feedPickerOpen: Boolean = false,
    val feedError: Boolean = false,
) {
    val color: Color get() = hsvColor(hsv.hue, hsv.saturation, hsv.value)
}

/** Loads one stored tag for editing, including the feeds it is attached to. */
class TagFormViewModel(
    private val tagRepository: TagRepository,
    private val feedRepository: FeedRepository,
    private val tagId: Long,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TagFormUiState())
    val uiState: StateFlow<TagFormUiState> = _uiState.asStateFlow()

    /** Serializes feed writes so rapid toggles cannot land out of order. */
    private val feedWriteMutex = Mutex()

    init {
        viewModelScope.launch {
            try {
                val tag = tagRepository.getById(tagId)
                if (tag == null) {
                    _uiState.update { it.copy(isLoading = false, notFound = true) }
                    return@launch
                }
                val color = tagColorFromHex(tag.colorHex) ?: Color.White
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        name = tag.name,
                        hsv = color.toHsvColor(),
                    )
                }
                val feeds = feedRepository.getAll()
                val attached = tagRepository.getFeedIds(tagId)
                _uiState.update { it.copy(feeds = feeds, attachedFeedIds = attached) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // A failed feed load leaves an empty picker; the tag still loads.
                _uiState.update { it.copy(isLoading = false, feedError = true) }
            }
        }
    }

    fun onNameChange(value: String) {
        _uiState.update { it.copy(name = value, nameError = null, saveError = null) }
    }

    fun onHueChange(hue: Float) = updateHsv { it.copy(hue = hue) }

    fun onSaturationChange(saturation: Float) = updateHsv { it.copy(saturation = saturation) }

    fun onValueChange(value: Float) = updateHsv { it.copy(value = value) }

    private fun updateHsv(transform: (HsvColor) -> HsvColor) {
        _uiState.update { state ->
            state.copy(hsv = transform(state.hsv), saveError = null)
        }
    }

    fun save() {
        if (_uiState.value.isSaving || _uiState.value.notFound) return
        val error = TagInputValidator.nameError(_uiState.value.name)
        if (error != null) {
            _uiState.update { it.copy(nameError = error) }
            return
        }
        _uiState.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            // Read the latest edit: sliders stay usable until the write finishes.
            val current = _uiState.value
            try {
                when (val result = tagRepository.update(tagId, current.name, current.color.toTagColorHex())) {
                    is TagUpdateResult.Success -> _uiState.update {
                        it.copy(isSaving = false, saved = true, nameError = null)
                    }
                    is TagUpdateResult.Failure -> _uiState.update {
                        it.copy(isSaving = false, saveError = result.error)
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { it.copy(isSaving = false, saveError = TagUpdateError.STORAGE) }
            }
        }
    }

    fun setFeedPickerOpen(open: Boolean) {
        _uiState.update { it.copy(feedPickerOpen = open, feedError = false) }
    }

    /** Toggles one feed optimistically, then writes the latest desired set. */
    fun toggleFeed(feedId: Long) {
        _uiState.update { state ->
            val current = state.attachedFeedIds
            state.copy(
                attachedFeedIds = if (feedId in current) current - feedId else current + feedId,
                feedError = false,
            )
        }
        viewModelScope.launch {
            feedWriteMutex.withLock {
                val desired = _uiState.value.attachedFeedIds
                try {
                    tagRepository.setTagFeeds(tagId, desired)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    // Restore the stored truth instead of an earlier snapshot.
                    val stored = try {
                        tagRepository.getFeedIds(tagId)
                    } catch (_: Exception) {
                        desired
                    }
                    _uiState.update { it.copy(attachedFeedIds = stored, feedError = true) }
                }
            }
        }
    }

    fun feedErrorShown() {
        _uiState.update { it.copy(feedError = false) }
    }
}
