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
import com.kalogsc.feedbil.domain.model.Tag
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
    val color: Color = Color.White,
    val nameError: TagInputError? = null,
    val saveError: TagUpdateError? = null,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val feeds: List<Feed> = emptyList(),
    val attachedFeedIds: Set<Long> = emptySet(),
    val feedPickerOpen: Boolean = false,
    val feedError: Boolean = false,
)

/** Loads one tag for editing, including the feeds it is attached to. */
class TagFormViewModel(
    private val tagRepository: TagRepository,
    private val feedRepository: FeedRepository,
    private val tagId: Long = Tag.UNSAVED_ID,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TagFormUiState(isLoading = tagId != Tag.UNSAVED_ID))
    val uiState: StateFlow<TagFormUiState> = _uiState.asStateFlow()

    /** Serializes writes so rapid toggles cannot land in the database out of order. */
    private val feedWriteMutex = Mutex()

    init {
        viewModelScope.launch {
            try {
                if (tagId != Tag.UNSAVED_ID) {
                    val tag = tagRepository.getById(tagId)
                    if (tag == null) {
                        _uiState.update { it.copy(isLoading = false, notFound = true) }
                        return@launch
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            name = tag.name,
                            color = tagColorFromHex(tag.colorHex) ?: Color.White,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoading = false) }
                }
                val feeds = feedRepository.getAll()
                val attached = if (tagId == Tag.UNSAVED_ID) {
                    emptySet()
                } else {
                    tagRepository.getFeedIds(tagId)
                }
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
            val hsv = transform(state.color.toHsvColor())
            state.copy(color = hsvColor(hsv.hue, hsv.saturation, hsv.value))
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving || state.notFound) return
        val error = TagInputValidator.nameError(state.name)
        if (error != null) {
            _uiState.update { it.copy(nameError = error) }
            return
        }
        _uiState.update { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            try {
                when (val result = tagRepository.update(tagId, state.name, state.color.toTagColorHex())) {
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

    /** Toggles one feed immediately; a failed write restores the previous state. */
    fun toggleFeed(feedId: Long) {
        val previous = _uiState.value
        if (tagId == Tag.UNSAVED_ID) return
        val next = if (feedId in previous.attachedFeedIds) {
            previous.attachedFeedIds - feedId
        } else {
            previous.attachedFeedIds + feedId
        }
        _uiState.update { it.copy(attachedFeedIds = next, feedError = false) }
        viewModelScope.launch {
            feedWriteMutex.withLock {
                try {
                    tagRepository.setTagFeeds(tagId, next)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    _uiState.update { state ->
                        if (state.attachedFeedIds == next) {
                            state.copy(
                                attachedFeedIds = previous.attachedFeedIds,
                                feedError = true,
                            )
                        } else {
                            state.copy(feedError = true)
                        }
                    }
                }
            }
        }
    }

    fun feedErrorShown() {
        _uiState.update { it.copy(feedError = false) }
    }
}
