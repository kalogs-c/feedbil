package com.kalogsc.feedbil.ui.feeds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.opml.OpmlImportResult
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
        val duplicates: Int,
        val invalid: Int,
    ) : FeedListEvent

    data object ImportFailed : FeedListEvent
    data object ExportSucceeded : FeedListEvent
    data object ExportFailed : FeedListEvent
}

data class FeedListUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val feeds: List<Feed> = emptyList(),
)

/**
 * Observes the stored feeds, so adding, editing, or removing a feed updates the
 * list without an explicit reload. OPML content is passed in as plain text;
 * document picking and IO belong to the UI layer.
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

    /** Imports the text of a document chosen by the user; failures are events. */
    fun importOpml(content: String) {
        viewModelScope.launch {
            try {
                when (val result = opmlService.import(content)) {
                    is OpmlImportResult.Success -> _events.emit(
                        FeedListEvent.ImportSucceeded(
                            imported = result.imported,
                            duplicates = result.duplicates,
                            invalid = result.invalid,
                        ),
                    )

                    OpmlImportResult.InvalidDocument -> _events.emit(FeedListEvent.ImportFailed)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _events.emit(FeedListEvent.ImportFailed)
            }
        }
    }

    /** Called when the document picker or file reader could not provide content. */
    fun importFailed() {
        viewModelScope.launch { _events.emit(FeedListEvent.ImportFailed) }
    }

    /** Builds the document to hand to the picker's output stream. */
    suspend fun exportText(): String = opmlService.export()

    fun exportSucceeded() {
        viewModelScope.launch { _events.emit(FeedListEvent.ExportSucceeded) }
    }

    fun exportFailed() {
        viewModelScope.launch { _events.emit(FeedListEvent.ExportFailed) }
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
