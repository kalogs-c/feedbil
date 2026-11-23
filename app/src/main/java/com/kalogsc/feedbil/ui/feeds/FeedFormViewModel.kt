package com.kalogsc.feedbil.ui.feeds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalogsc.feedbil.data.ArticleRepository
import com.kalogsc.feedbil.data.DuplicateFeedUrlException
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.data.remote.FeedArticleMapper
import com.kalogsc.feedbil.data.remote.FeedFetchResult
import com.kalogsc.feedbil.data.remote.FeedFetcher
import com.kalogsc.feedbil.domain.FeedInputError
import com.kalogsc.feedbil.domain.FeedInputValidator
import com.kalogsc.feedbil.domain.TagInputError
import com.kalogsc.feedbil.domain.TagInputValidator
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.domain.model.Tag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why saving a feed failed, after the form itself was valid. */
sealed interface FeedSubmitError {
    data object DuplicateUrl : FeedSubmitError
    data object NotAFeed : FeedSubmitError
    data class HttpError(val code: Int) : FeedSubmitError
    data object Network : FeedSubmitError
    data object Timeout : FeedSubmitError
    data object InvalidUrl : FeedSubmitError
    data object Unknown : FeedSubmitError
    data object FeedMissing : FeedSubmitError
    data object Storage : FeedSubmitError
}

/** The two pages of the add-feed flow. Editing uses a single screen. */
enum class FeedFormStep {
    URL,
    NAME,
}

data class FeedFormUiState(
    val name: String = "",
    val url: String = "",
    val step: FeedFormStep = FeedFormStep.URL,
    val isEditing: Boolean = false,
    val isLoadingFeed: Boolean = false,
    val isVerifying: Boolean = false,
    val isSaving: Boolean = false,
    val nameError: FeedInputError? = null,
    val urlError: FeedInputError? = null,
    val submitError: FeedSubmitError? = null,
    val saved: Boolean = false,
    /** All tags available for selection, including any created in this form. */
    val availableTags: List<Tag> = emptyList(),
    val selectedTagIds: Set<Long> = emptySet(),
    val tagSearch: String = "",
    val tagError: TagInputError? = null,
    /** Save is disabled while a tag create is in flight so no selection is lost. */
    val isAddingTag: Boolean = false,
)

/**
 * Add/edit form state. Adding is a two-step flow: [onNext] validates and
 * verifies the URL, then the user can edit the name suggested by the feed and
 * [save] persists it. Editing keeps the original single screen; renaming works
 * offline and a changed URL is re-fetched. The verification result is cached so
 * saving never needs a second request.
 */
class FeedFormViewModel(
    private val feedRepository: FeedRepository,
    private val articleRepository: ArticleRepository,
    private val tagRepository: TagRepository,
    private val feedFetcher: FeedFetcher,
    private val feedId: Long = Feed.UNSAVED_ID,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Test seams for the tag create/save ordering around an in-flight create. */
    private val createTag: suspend (String) -> Tag = { tagRepository.create(it) },
    private val saveFeedTags: suspend (Long, Set<Long>) -> Unit = { id, ids ->
        tagRepository.setFeedTags(id, ids)
    },
) : ViewModel() {

    private val isNew = feedId == Feed.UNSAVED_ID

    private val _uiState = MutableStateFlow(
        FeedFormUiState(isEditing = !isNew, isLoadingFeed = !isNew),
    )
    val uiState: StateFlow<FeedFormUiState> = _uiState.asStateFlow()

    /** URL as stored, so renaming a feed never requires network access. */
    private var storedUrl: String? = null

    /** Successfully verified feed, kept until the final save. */
    private var verified: FeedFetchResult.Success? = null
    private var verifiedUrl: String? = null

    init {
        viewModelScope.launch {
            loadAvailableTags()
            if (!isNew) loadFeed()
        }
    }

    /** Tags are optional form data: an unavailable list still leaves a usable form. */
    private suspend fun loadAvailableTags() {
        val tags = try {
            tagRepository.getAll()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            emptyList()
        }
        _uiState.update { it.copy(availableTags = tags) }
    }

    /** Live search is local: the picker filters the tags already observed. */
    fun onTagSearchChange(value: String) {
        _uiState.update { it.copy(tagSearch = value, tagError = null) }
    }

    fun onToggleTag(tagId: Long) {
        _uiState.update { state ->
            val selected = state.selectedTagIds
            state.copy(
                selectedTagIds = if (tagId in selected) selected - tagId else selected + tagId,
            )
        }
    }

    /**
     * Creates a tag from the search text and selects it. If a tag with that
     * name already exists (ignoring case), the repository returns it instead.
     */
    fun onAddTag() {
        val state = _uiState.value
        if (state.isAddingTag || state.isSaving) return
        val error = TagInputValidator.nameError(state.tagSearch)
        if (error != null) {
            _uiState.update { it.copy(tagError = error) }
            return
        }
        val rawName = state.tagSearch
        _uiState.update { it.copy(isAddingTag = true) }
        viewModelScope.launch {
            try {
                val tag = createTag(rawName)
                _uiState.update { current ->
                    current.copy(
                        availableTags = if (current.availableTags.any { it.id == tag.id }) {
                            current.availableTags
                        } else {
                            current.availableTags + tag
                        },
                        selectedTagIds = current.selectedTagIds + tag.id,
                        tagSearch = "",
                        tagError = null,
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // A failed tag write keeps the rest of the form usable.
            } finally {
                _uiState.update { it.copy(isAddingTag = false) }
            }
        }
    }

    fun onNameChange(value: String) {
        _uiState.update { it.copy(name = value, nameError = null, submitError = null) }
    }

    fun onUrlChange(value: String) {
        verified = null
        verifiedUrl = null
        _uiState.update { it.copy(url = value, urlError = null, submitError = null) }
    }

    /**
     * Verifies the URL and advances an added feed to the name step. Every
     * failure keeps the user on the URL step with a reason under the input.
     * Editing does not use this flow.
     */
    fun onNext() {
        val state = _uiState.value
        if (!isNew || state.isVerifying || state.isSaving || state.saved) return

        val urlError = FeedInputValidator.urlError(state.url)
        if (urlError != null) {
            _uiState.update { it.copy(urlError = urlError, submitError = null) }
            return
        }

        val url = state.url.trim()
        if (verified != null && verifiedUrl == url) {
            _uiState.update { it.copy(step = FeedFormStep.NAME, submitError = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isVerifying = true, submitError = null) }

            val urlTaken = try {
                feedRepository.isUrlTaken(url, exceptFeedId = feedId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                failWith(FeedSubmitError.Storage)
                return@launch
            }
            if (urlTaken) {
                failWith(FeedSubmitError.DuplicateUrl)
                return@launch
            }

            val result = feedFetcher.fetch(url)
            val fetchError = fetchError(result)
            if (fetchError != null) {
                failWith(fetchError)
                return@launch
            }
            val success = result as FeedFetchResult.Success
            verified = success
            verifiedUrl = url
            val suggestion = success.title?.take(FeedInputValidator.MAX_NAME_LENGTH).orEmpty()
            _uiState.update {
                it.copy(
                    isVerifying = false,
                    step = FeedFormStep.NAME,
                    name = suggestion,
                    submitError = null,
                )
            }
        }
    }

    /**
     * Saves the feed. On the name step the URL is already verified and the
     * fetched items are reused; editing follows the original validation path.
     */
    fun save() {
        val state = _uiState.value
        if (state.isSaving || state.isAddingTag || state.isVerifying ||
            state.isLoadingFeed || state.saved
        ) return

        if (isNew) {
            if (state.step != FeedFormStep.NAME) return
            val nameError = FeedInputValidator.nameError(state.name)
            if (nameError != null) {
                _uiState.update { it.copy(nameError = nameError) }
                return
            }
            // Unreachable through the UI; fall back to the URL step rather than saving unverified.
            if (verified == null || verifiedUrl != state.url.trim()) {
                _uiState.update {
                    it.copy(step = FeedFormStep.URL, submitError = FeedSubmitError.Unknown)
                }
                return
            }
        } else {
            val nameError = FeedInputValidator.nameError(state.name)
            val urlError = FeedInputValidator.urlError(state.url)
            if (nameError != null || urlError != null) {
                _uiState.update { it.copy(nameError = nameError, urlError = urlError) }
                return
            }
        }

        val name = state.name.trim()
        val url = state.url.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, submitError = null) }

            var fetched: FeedFetchResult.Success? = null
            if (!isNew) {
                val urlTaken = try {
                    feedRepository.isUrlTaken(url, exceptFeedId = feedId)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    failWith(FeedSubmitError.Storage)
                    return@launch
                }
                if (urlTaken) {
                    failWith(FeedSubmitError.DuplicateUrl)
                    return@launch
                }
                if (url != storedUrl) {
                    val result = feedFetcher.fetch(url)
                    val fetchError = fetchError(result)
                    if (fetchError != null) {
                        failWith(fetchError)
                        return@launch
                    }
                    fetched = result as? FeedFetchResult.Success
                }
            } else {
                fetched = verified
            }

            try {
                val storedFeedId = if (isNew) {
                    feedRepository.add(name, url).id
                } else {
                    if (feedRepository.update(feedId, name, url)) feedId else null
                }
                if (storedFeedId == null) {
                    failWith(FeedSubmitError.FeedMissing)
                    return@launch
                }
                fetched?.let { storeInitialArticles(storedFeedId, it) }
                try {
                    // Read the live selection: a tag created while save was
                    // running must still be attached to the saved feed.
                    saveFeedTags(storedFeedId, _uiState.value.selectedTagIds)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    // The feed stays saved; the tag selection can be edited later.
                }
                _uiState.update { it.copy(isSaving = false, saved = true) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (duplicate: DuplicateFeedUrlException) {
                failWith(FeedSubmitError.DuplicateUrl)
            } catch (error: Exception) {
                failWith(FeedSubmitError.Storage)
            }
        }
    }

    /**
     * Handles back navigation inside the add flow: the name step returns to
     * the URL step and keeps the draft. Returns false when the caller should
     * navigate away (URL step or edit mode).
     */
    fun onBack(): Boolean {
        val state = _uiState.value
        if (!isNew || state.step != FeedFormStep.NAME) return false
        _uiState.update { it.copy(step = FeedFormStep.URL, nameError = null, submitError = null) }
        return true
    }

    private suspend fun loadFeed() {
        try {
            val feed = feedRepository.findById(feedId)
            if (feed == null) {
                failWith(FeedSubmitError.FeedMissing)
                return
            }
            storedUrl = feed.url
            val selectedTags = tagRepository.getByFeed(feedId).map { it.id }.toSet()
            _uiState.update {
                it.copy(
                    isLoadingFeed = false,
                    name = feed.name,
                    url = feed.url,
                    selectedTagIds = selectedTags,
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            failWith(FeedSubmitError.Storage)
        }
    }

    private fun fetchError(result: FeedFetchResult): FeedSubmitError? = when (result) {
        is FeedFetchResult.Success -> null
        FeedFetchResult.InvalidUrl -> FeedSubmitError.InvalidUrl
        FeedFetchResult.NotAFeed -> FeedSubmitError.NotAFeed
        FeedFetchResult.Network -> FeedSubmitError.Network
        FeedFetchResult.Timeout -> FeedSubmitError.Timeout
        FeedFetchResult.Unknown -> FeedSubmitError.Unknown
        is FeedFetchResult.HttpError -> FeedSubmitError.HttpError(result.code)
    }

    /**
     * The feed is already saved at this point. A storage problem here is not a
     * save failure: the next refresh will try again, so the user is not shown a
     * misleading "feed was not saved" message.
     */
    private suspend fun storeInitialArticles(
        feedId: Long,
        fetched: FeedFetchResult.Success,
    ) {
        try {
            val observedAt = clock()
            val articles = FeedArticleMapper.map(feedId, fetched.items, observedAt)
            articleRepository.store(feedId, articles, fetched.chaptersByIdentity)
            feedRepository.markFetched(feedId, observedAt)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            // Keep the saved feed; a manual or next-launch refresh fills it.
        }
    }

    /** Clears every busy flag so a failure never strands the form on a spinner. */
    private fun failWith(error: FeedSubmitError) {
        _uiState.update {
            it.copy(
                isLoadingFeed = false,
                isVerifying = false,
                isSaving = false,
                submitError = error,
            )
        }
    }
}
