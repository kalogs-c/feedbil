package com.kalogsc.feedbil.ui.tags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.domain.TagInputError
import com.kalogsc.feedbil.domain.TagInputValidator
import com.kalogsc.feedbil.domain.model.Tag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TagListUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val tags: List<Tag> = emptyList(),
    val search: String = "",
    val inputError: TagInputError? = null,
    val isAdding: Boolean = false,
    val addFailed: Boolean = false,
    val deleteFailed: Boolean = false,
) {
    /** Live search is local: the page filters the tags already stored. */
    val visibleTags: List<Tag> get() {
        val query = search.trim()
        return if (query.isEmpty()) {
            tags
        } else {
            tags.filter { it.name.contains(query, ignoreCase = true) }
        }
    }
}

/** Observes the global tag list, so edits made elsewhere appear immediately. */
class TagListViewModel(
    private val tagRepository: TagRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TagListUiState())
    val uiState: StateFlow<TagListUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null

    init {
        observeTags()
    }

    fun retry() = observeTags()

    fun onSearchChange(value: String) {
        _uiState.update { it.copy(search = value, inputError = null, addFailed = false) }
    }

    /** Creates a tag immediately with the repository's palette colour. */
    fun onAddTag() {
        val state = _uiState.value
        if (state.isAdding) return
        val error = TagInputValidator.nameError(state.search)
        if (error != null) {
            _uiState.update { it.copy(inputError = error) }
            return
        }
        val rawName = state.search
        _uiState.update { it.copy(isAdding = true, addFailed = false) }
        viewModelScope.launch {
            try {
                tagRepository.create(rawName)
                _uiState.update { it.copy(search = "", inputError = null) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { it.copy(addFailed = true) }
            } finally {
                _uiState.update { it.copy(isAdding = false) }
            }
        }
    }

    fun delete(tagId: Long) {
        viewModelScope.launch {
            try {
                tagRepository.delete(tagId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { it.copy(deleteFailed = true) }
            }
        }
    }

    fun deleteFailureShown() {
        _uiState.update { it.copy(deleteFailed = false) }
    }

    fun addFailureShown() {
        _uiState.update { it.copy(addFailed = false) }
    }

    private fun observeTags() {
        observeJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadFailed = false) }
        observeJob = viewModelScope.launch {
            tagRepository.observeAll()
                .catch { _uiState.update { it.copy(isLoading = false, loadFailed = true) } }
                .collect { tags ->
                    _uiState.update {
                        it.copy(isLoading = false, loadFailed = false, tags = tags)
                    }
                }
        }
    }
}
