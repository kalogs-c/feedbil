package com.kalogsc.feedbil.ui.feeds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.opml.OpmlImportCandidate
import com.kalogsc.feedbil.data.opml.OpmlPrepareResult
import com.kalogsc.feedbil.data.opml.OpmlService
import com.kalogsc.feedbil.domain.model.Feed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One-shot snackbar requests, so repeated failures are never swallowed. */
sealed interface FeedListEvent {
    data object DeleteFailed : FeedListEvent
    data class ImportSucceeded(
        val imported: Int,
        val skipped: Int,
        val skippedTags: Int = 0,
    ) : FeedListEvent

    data object ImportEmpty : FeedListEvent
    data object ImportFailed : FeedListEvent
    data object ExportSucceeded : FeedListEvent
    data object ExportFailed : FeedListEvent
}

data class FeedListUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val feeds: List<Feed> = emptyList(),
    /** Rows of the parsed document; non-empty means the preview is open. */
    val importCandidates: List<OpmlImportCandidate> = emptyList(),
    /** Indices the user kept; importable rows are selected by default. */
    val selectedImportIndices: Set<Int> = emptySet(),
) {
    val isImportPreviewOpen: Boolean get() = importCandidates.isNotEmpty()
}

/**
 * Observes the stored feeds, so adding, editing, or removing a feed updates the
 * list without an explicit reload. OPML content is passed in as plain text;
 * document picking and IO belong to the UI layer. Import is reviewed before
 * anything is stored: [prepareImport] classifies rows and [confirmImport] writes
 * only the selected ones.
 */
class FeedListViewModel(
    private val feedRepository: FeedRepository,
    private val opmlService: OpmlService,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedListUiState())
    val uiState: StateFlow<FeedListUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<FeedListEvent>()
    val events: SharedFlow<FeedListEvent> = _events.asSharedFlow()

    private var observeJob: Job? = null
    private var importInFlight = false

    init {
        observeFeeds()
    }

    /** Restarts observation after a failed load. */
    fun retry() {
        observeFeeds()
    }

    fun delete(feedId: Long) {
        viewModelScope.launch {
            try {
                feedRepository.delete(feedId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _events.emit(FeedListEvent.DeleteFailed)
            }
        }
    }

    /** Parses the document for review. A malformed document changes nothing. */
    fun prepareImport(content: String) {
        viewModelScope.launch {
            try {
                when (val result = opmlService.prepare(content)) {
                    is OpmlPrepareResult.Candidates -> {
                        if (result.items.isEmpty()) {
                            _events.emit(FeedListEvent.ImportEmpty)
                        } else {
                            val selected = result.items.indices
                                .filter { result.items[it].isImportable }
                                .toSet()
                            _uiState.update {
                                it.copy(importCandidates = result.items, selectedImportIndices = selected)
                            }
                        }
                    }

                    OpmlPrepareResult.InvalidDocument -> _events.emit(FeedListEvent.ImportFailed)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _events.emit(FeedListEvent.ImportFailed)
            }
        }
    }

    /** Includes or excludes an importable row; disabled rows stay unchanged. */
    fun toggleImport(index: Int) {
        _uiState.update { state ->
            val candidate = state.importCandidates.getOrNull(index)
            if (candidate == null || !candidate.isImportable) return@update state
            val selected = state.selectedImportIndices
            state.copy(
                selectedImportIndices = if (index in selected) selected - index else selected + index,
            )
        }
    }

    /**
     * Stores the selected rows once. The guard and the synchronous preview
     * close seal the selection before the suspending write, so a second tap
     * cannot import the same feeds again.
     */
    fun confirmImport() {
        if (importInFlight) return
        val state = _uiState.value
        val selected = state.importCandidates.filterIndexed { index, _ ->
            index in state.selectedImportIndices
        }
        if (selected.isEmpty()) return
        // Count every row not stored, matching the `skipped` feed count below.
        val skippedTags = state.importCandidates.sumOf { it.skippedTagCount }
        importInFlight = true
        closePreview()
        viewModelScope.launch {
            try {
                val imported = opmlService.importSelected(selected)
                _events.emit(
                    FeedListEvent.ImportSucceeded(
                        imported = imported,
                        skipped = state.importCandidates.size - imported,
                        skippedTags = skippedTags,
                    ),
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _events.emit(FeedListEvent.ImportFailed)
            } finally {
                importInFlight = false
            }
        }
    }

    /** Closes the preview without writing anything. */
    fun cancelImport() = closePreview()

    /** Called when the document picker or file reader could not provide content. */
    fun importFailed() = postEvent(FeedListEvent.ImportFailed)

    /** Builds the document to hand to the picker's output stream. */
    suspend fun exportText(): String = opmlService.export()

    fun exportSucceeded() = postEvent(FeedListEvent.ExportSucceeded)

    fun exportFailed() = postEvent(FeedListEvent.ExportFailed)

    private fun closePreview() {
        _uiState.update { it.copy(importCandidates = emptyList(), selectedImportIndices = emptySet()) }
    }

    private fun postEvent(event: FeedListEvent) {
        viewModelScope.launch { _events.emit(event) }
    }

    private fun observeFeeds() {
        observeJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadFailed = false) }
        observeJob = viewModelScope.launch {
            feedRepository.observeAll()
                .catch {
                    _uiState.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { feeds ->
                    _uiState.update {
                        it.copy(isLoading = false, loadFailed = false, feeds = feeds)
                    }
                }
        }
    }
}
