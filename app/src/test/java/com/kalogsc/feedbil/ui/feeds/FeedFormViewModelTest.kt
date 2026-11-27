package com.kalogsc.feedbil.ui.feeds

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.data.ArticleRepository
import com.kalogsc.feedbil.data.FakeRetentionSettingsStore
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.data.remote.FeedFetcher
import com.kalogsc.feedbil.data.remote.rssItem
import com.kalogsc.feedbil.domain.FeedInputError
import com.kalogsc.feedbil.domain.FeedInputValidator
import com.kalogsc.feedbil.domain.TagInputError
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.domain.model.Tag
import com.prof18.rssparser.exception.HttpException
import com.prof18.rssparser.exception.RssParsingException
import com.prof18.rssparser.model.RssChannel
import com.prof18.rssparser.model.RssItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
class FeedFormViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val database: FeedbilDatabase = createInMemoryDatabase(testContext())
    private val repository = FeedRepository(database.feedDao()) { ADDED_AT }
    private val articleRepository = ArticleRepository(
        database,
        clock = { ADDED_AT },
        retentionSettings = FakeRetentionSettingsStore(),
    )
    private val tagRepository = TagRepository(database, kotlin.random.Random(7))

    private val fetchedUrls = mutableListOf<String>()
    private var fetchOutcome: () -> RssChannel = { channel() }
    private val fetcher = FeedFetcher.forChannelFetch { url ->
        fetchedUrls += url
        fetchOutcome()
    }

    private fun viewModel(
        feedId: Long = Feed.UNSAVED_ID,
        createTag: suspend (String) -> Tag = {
            tagRepository.create(it)
        },
        saveFeedTags: suspend (Long, Set<Long>) -> Unit = { id, ids ->
            tagRepository.setFeedTags(id, ids)
        },
    ): FeedFormViewModel = FeedFormViewModel(
        feedRepository = repository,
        articleRepository = articleRepository,
        tagRepository = tagRepository,
        feedFetcher = fetcher,
        feedId = feedId,
        clock = { ADDED_AT },
        createTag = createTag,
        saveFeedTags = saveFeedTags,
    )

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a blank url is reported on the url step without fetching`() = runBlocking {
        val viewModel = viewModel()

        viewModel.onNext()

        val state = viewModel.uiState.value
        assertEquals(FeedInputError.BLANK_URL, state.urlError)
        assertEquals(FeedFormStep.URL, state.step)
        assertTrue(fetchedUrls.isEmpty())
        assertEquals(0, repository.count())
    }

    @Test
    fun `an invalid url stays on the url step without fetching`() = runBlocking {
        val viewModel = viewModel()
        viewModel.onUrlChange("not a url")

        viewModel.onNext()

        val state = viewModel.uiState.value
        assertEquals(FeedInputError.INVALID_URL, state.urlError)
        assertEquals(FeedFormStep.URL, state.step)
        assertTrue(fetchedUrls.isEmpty())
    }

    @Test
    fun `a url used by another feed is rejected on the url step before fetching`() = runBlocking {
        repository.add("Existing", EXISTING_URL)
        val viewModel = viewModel()
        viewModel.onUrlChange(EXISTING_URL)

        viewModel.onNext()

        val state = viewModel.awaitState { it.submitError != null }
        assertEquals(FeedSubmitError.DuplicateUrl, state.submitError)
        assertEquals(FeedFormStep.URL, state.step)
        assertTrue(fetchedUrls.isEmpty())
        assertEquals(1, repository.count())
    }

    @Test
    fun `an unreachable feed keeps the user on the url step`() = runBlocking {
        fetchOutcome = { throw UnknownHostException("offline") }
        val viewModel = viewModel()
        viewModel.onUrlChange(VALID_URL)

        viewModel.onNext()

        val state = viewModel.awaitState { it.submitError != null }
        assertEquals(FeedSubmitError.Network, state.submitError)
        assertEquals(FeedFormStep.URL, state.step)
        assertEquals(0, repository.count())
    }

    @Test
    fun `an http status is surfaced with its code`() = runBlocking {
        fetchOutcome = { throw HttpException(code = 404, message = "Not Found") }
        val viewModel = viewModel()
        viewModel.onUrlChange(VALID_URL)

        viewModel.onNext()

        val state = viewModel.awaitState { it.submitError != null }
        assertEquals(FeedSubmitError.HttpError(404), state.submitError)
        assertEquals(FeedFormStep.URL, state.step)
        assertEquals(0, repository.count())
    }

    @Test
    fun `a non-feed response is surfaced as not a feed`() = runBlocking {
        fetchOutcome = {
            throw IllegalArgumentException(
                "The provided XML is not supported. Only RSS and Atom feeds are supported",
            )
        }
        val viewModel = viewModel()
        viewModel.onUrlChange(VALID_URL)

        viewModel.onNext()

        val state = viewModel.awaitState { it.submitError != null }
        assertEquals(FeedSubmitError.NotAFeed, state.submitError)
        assertEquals(FeedFormStep.URL, state.step)
        assertEquals(0, repository.count())
    }

    @Test
    fun `a valid feed advances to the name step with the suggested name`() = runBlocking {
        fetchOutcome = { channel(title = "  Example Blog  ") }
        val viewModel = viewModel()
        val state = viewModel.advanceToNameStep()

        assertEquals("Example Blog", state.name)
        assertFalse(state.isVerifying)
        assertEquals(listOf(VALID_URL), fetchedUrls)
        assertEquals(0, repository.count())
    }

    @Test
    fun `a feed without a title leaves the name empty`() = runBlocking {
        fetchOutcome = { channel(title = null) }
        val viewModel = viewModel()
        val state = viewModel.advanceToNameStep()

        assertEquals("", state.name)
    }

    @Test
    fun `saving from the name step trims the fields without a second fetch`() = runBlocking {
        val viewModel = viewModel()
        viewModel.advanceToNameStep("  $VALID_URL  ")

        viewModel.onNameChange("  Example Blog  ")
        viewModel.save()

        val state = viewModel.awaitState { it.saved }
        assertTrue(state.saved)
        assertFalse(state.isSaving)
        assertEquals(listOf(VALID_URL), fetchedUrls)
        assertEquals(
            listOf("Example Blog" to VALID_URL),
            repository.getAll().map { it.name to it.url },
        )
    }

    @Test
    fun `adding a feed stores the articles from the verification fetch`() = runBlocking {
        fetchOutcome = {
            channel(
                items = listOf(
                    rssItem(link = "https://example.com/first", title = "First post"),
                ),
            )
        }
        val viewModel = viewModel()
        viewModel.advanceToNameStep()

        viewModel.save()

        viewModel.awaitState { it.saved }
        val feed = repository.getAll().single()
        assertEquals(1, articleRepository.countByFeed(feed.id))
        assertEquals(ADDED_AT, feed.lastFetchedAt)
        assertEquals(listOf(VALID_URL), fetchedUrls)
    }

    @Test
    fun `a blank suggested name must be filled before saving`() = runBlocking {
        fetchOutcome = { channel(title = null) }
        val viewModel = viewModel()
        viewModel.advanceToNameStep()

        viewModel.save()

        val state = viewModel.uiState.value
        assertEquals(FeedInputError.BLANK_NAME, state.nameError)
        assertEquals(FeedFormStep.NAME, state.step)
        assertEquals(0, repository.count())
    }

    @Test
    fun `back from the name step returns to the url step and keeps the draft`() = runBlocking {
        val viewModel = viewModel()
        viewModel.advanceToNameStep()

        assertTrue(viewModel.onBack())

        val state = viewModel.uiState.value
        assertEquals(FeedFormStep.URL, state.step)
        assertEquals(VALID_URL, state.url)
        assertFalse(viewModel.onBack())
    }

    @Test
    fun `an edited name survives revisiting an unchanged url`() = runBlocking {
        val viewModel = viewModel()
        viewModel.advanceToNameStep()
        viewModel.onNameChange("My name")
        viewModel.onBack()

        viewModel.onNext()

        val state = viewModel.awaitState { it.step == FeedFormStep.NAME }
        assertEquals("My name", state.name)
        assertEquals(listOf(VALID_URL), fetchedUrls)
    }

    @Test
    fun `changing the url invalidates the cached verification and suggestion`() = runBlocking {
        val viewModel = viewModel()
        viewModel.advanceToNameStep()
        viewModel.onBack()
        fetchOutcome = { channel(title = "Second Blog") }
        viewModel.onUrlChange("https://other.example.com/rss")

        viewModel.onNext()

        val state = viewModel.awaitState { it.step == FeedFormStep.NAME }
        assertEquals("Second Blog", state.name)
        assertEquals(
            listOf(VALID_URL, "https://other.example.com/rss"),
            fetchedUrls,
        )
    }

    @Test
    fun `a long suggested title is capped to the name limit`() = runBlocking {
        val title = "X".repeat(FeedInputValidator.MAX_NAME_LENGTH + 10)
        fetchOutcome = { channel(title = title) }
        val viewModel = viewModel()
        viewModel.advanceToNameStep()

        viewModel.save()
        viewModel.awaitState { it.saved }

        assertEquals("X".repeat(FeedInputValidator.MAX_NAME_LENGTH), repository.getAll().single().name)
    }

    @Test
    fun `next after reaching the name step does not fetch again`() = runBlocking {
        val viewModel = viewModel()
        viewModel.advanceToNameStep()

        viewModel.onNext()

        assertEquals(listOf(VALID_URL), fetchedUrls)
        assertEquals(FeedFormStep.NAME, viewModel.uiState.value.step)
    }

    @Test
    fun `a stale verification sends the user back to the url step with an error`() = runBlocking {
        val viewModel = viewModel()
        viewModel.advanceToNameStep()
        viewModel.onUrlChange(VALID_URL)

        viewModel.save()

        val state = viewModel.uiState.value
        assertEquals(FeedFormStep.URL, state.step)
        assertEquals(FeedSubmitError.Unknown, state.submitError)
        assertEquals(0, repository.count())
    }

    @Test
    fun `a duplicate discovered at save stays on the name step`() = runBlocking {
        val viewModel = viewModel()
        viewModel.advanceToNameStep()
        repository.add("Other", VALID_URL)

        viewModel.save()

        val state = viewModel.awaitState { it.submitError != null }
        assertEquals(FeedSubmitError.DuplicateUrl, state.submitError)
        assertEquals(FeedFormStep.NAME, state.step)
        assertEquals(1, repository.count())
    }

    @Test
    fun `changing the url clears a previous verification error`() = runBlocking {
        fetchOutcome = { throw UnknownHostException("offline") }
        val viewModel = viewModel()
        viewModel.onUrlChange(VALID_URL)
        viewModel.onNext()
        viewModel.awaitState { it.submitError != null }

        viewModel.onUrlChange(VALID_URL)

        assertNull(viewModel.uiState.value.submitError)
    }

    @Test
    fun `a changed url also stores the new feed's articles`() = runBlocking {
        val feed = repository.add("Name", EXISTING_URL)
        fetchOutcome = {
            channel(
                items = listOf(
                    rssItem(link = "https://other.example.com/first", title = "First post"),
                ),
            )
        }
        val viewModel = viewModel(feed.id)
        viewModel.awaitState { !it.isLoadingFeed }

        viewModel.onUrlChange("https://other.example.com/rss")
        viewModel.save()

        viewModel.awaitState { it.saved }
        assertEquals(1, articleRepository.countByFeed(feed.id))
        assertEquals(ADDED_AT, repository.findById(feed.id)?.lastFetchedAt)
    }

    @Test
    fun `renaming a feed does not fetch again`() = runBlocking {
        val feed = repository.add("Old name", EXISTING_URL)
        val viewModel = viewModel(feed.id)
        viewModel.awaitState { !it.isLoadingFeed }

        viewModel.onNameChange("New name")
        viewModel.save()

        viewModel.awaitState { it.saved }
        assertTrue(fetchedUrls.isEmpty())
        assertEquals("New name", repository.findById(feed.id)?.name)
    }

    @Test
    fun `a changed url is verified before saving`() = runBlocking {
        val feed = repository.add("Name", EXISTING_URL)
        fetchOutcome = { throw RssParsingException("not a feed", cause = null) }
        val viewModel = viewModel(feed.id)
        viewModel.awaitState { !it.isLoadingFeed }

        viewModel.onUrlChange("https://other.example.com/rss")
        viewModel.save()

        val state = viewModel.awaitState { it.submitError != null }
        assertEquals(FeedSubmitError.NotAFeed, state.submitError)
        assertEquals(listOf("https://other.example.com/rss"), fetchedUrls)
        assertEquals(EXISTING_URL, repository.findById(feed.id)?.url)
    }

    @Test
    fun `editing a feed that no longer exists reports it`() = runBlocking {
        val viewModel = viewModel(feedId = 99L)

        val state = viewModel.awaitState { it.submitError != null }
        assertEquals(FeedSubmitError.FeedMissing, state.submitError)
        assertFalse(state.isLoadingFeed)
    }

    @Test
    fun `onNext does nothing while editing`() = runBlocking {
        val feed = repository.add("Name", EXISTING_URL)
        val viewModel = viewModel(feed.id)
        viewModel.awaitState { !it.isLoadingFeed }

        viewModel.onNext()

        assertTrue(fetchedUrls.isEmpty())
        assertFalse(viewModel.onBack())
    }

    @Test
    fun `save waits for an in-flight tag creation and keeps both selections`() = runBlocking {
        val first = tagRepository.create("Tech")
        val createEntered = CompletableDeferred<Unit>()
        val releaseCreate = CompletableDeferred<Unit>()
        var savedTagIds: Set<Long> = emptySet()
        val viewModel = viewModel(
            createTag = { name ->
                createEntered.complete(Unit)
                releaseCreate.await()
                tagRepository.create(name)
            },
            saveFeedTags = { _, ids -> savedTagIds = ids },
        )
        viewModel.advanceToNameStep()
        viewModel.awaitState { it.availableTags.size == 1 }
        viewModel.onToggleTag(first.id)

        viewModel.onTagSearchChange("News")
        viewModel.onAddTag()
        withTimeout(AWAIT_TIMEOUT_MS) { createEntered.await() }
        assertTrue(viewModel.uiState.value.isAddingTag)

        // Tapping Save while the tag is still being created must not persist.
        viewModel.save()
        releaseCreate.complete(Unit)

        val withNewTag = viewModel.awaitState { it.availableTags.size == 2 }
        val second = withNewTag.availableTags.first { it.name == "News" }
        assertTrue(second.id in withNewTag.selectedTagIds)
        assertFalse(withNewTag.isAddingTag)

        viewModel.save()
        assertTrue(viewModel.awaitState { it.saved }.saved)
        assertEquals(setOf(first.id, second.id), savedTagIds)
    }

    @Test
    fun `adding a tag from the search field creates selects and clears the query`() = runBlocking {
        val viewModel = viewModel()
        viewModel.advanceToNameStep()

        viewModel.onTagSearchChange("  Tech ")
        viewModel.onAddTag()

        val state = viewModel.awaitState { it.availableTags.any { tag -> tag.name == "Tech" } }
        assertEquals("", state.tagSearch)
        assertNull(state.tagError)
        assertEquals(1, state.selectedTagIds.size)
        assertEquals("Tech", tagRepository.getAll().single().name)
    }

    @Test
    fun `adding an existing name with different case selects the same tag`() = runBlocking {
        val existing = tagRepository.create("Tech")
        val viewModel = viewModel()
        viewModel.advanceToNameStep()

        viewModel.onTagSearchChange("tech")
        viewModel.onAddTag()

        val state = viewModel.awaitState { existing.id in it.selectedTagIds }
        assertEquals(1, state.availableTags.size)
        assertEquals(1, tagRepository.getAll().size)
    }

    @Test
    fun `a blank tag name is reported without creating anything`() = runBlocking {
        val viewModel = viewModel()
        viewModel.advanceToNameStep()

        viewModel.onTagSearchChange("   ")
        viewModel.onAddTag()

        assertEquals(TagInputError.BLANK_NAME, viewModel.uiState.value.tagError)
        assertTrue(tagRepository.getAll().isEmpty())
    }

    @Test
    fun `toggling a tag changes the selection`() = runBlocking {
        val tag = tagRepository.create("News")
        val viewModel = viewModel()
        viewModel.awaitState { it.availableTags.any { it.id == tag.id } }

        viewModel.onToggleTag(tag.id)
        assertTrue(tag.id in viewModel.uiState.value.selectedTagIds)

        viewModel.onToggleTag(tag.id)
        assertTrue(viewModel.uiState.value.selectedTagIds.isEmpty())
    }

    @Test
    fun `selected tags are stored with a new feed`() = runBlocking {
        val tag = tagRepository.create("Tech")
        val viewModel = viewModel()
        viewModel.advanceToNameStep()
        viewModel.awaitState { it.availableTags.any { it.id == tag.id } }

        viewModel.onToggleTag(tag.id)
        viewModel.save()
        viewModel.awaitState { it.saved }

        val feed = repository.getAll().single()
        assertEquals(listOf(tag), tagRepository.getByFeed(feed.id))
    }

    @Test
    fun `editing loads the feed's tags and stores the new selection`() = runBlocking {
        val feed = repository.add("Name", EXISTING_URL)
        val tech = tagRepository.create("Tech")
        val news = tagRepository.create("News")
        tagRepository.setFeedTags(feed.id, setOf(tech.id))
        val viewModel = viewModel(feed.id)
        val loaded = viewModel.awaitState {
            !it.isLoadingFeed && it.availableTags.size == 2
        }
        assertEquals(setOf(tech.id), loaded.selectedTagIds)

        viewModel.onToggleTag(tech.id)
        viewModel.onToggleTag(news.id)
        viewModel.save()
        viewModel.awaitState { it.saved }

        assertEquals(listOf(news), tagRepository.getByFeed(feed.id))
    }

    private suspend fun FeedFormViewModel.advanceToNameStep(url: String = VALID_URL): FeedFormUiState {
        onUrlChange(url)
        onNext()
        return awaitState { it.step == FeedFormStep.NAME }
    }

    private suspend fun FeedFormViewModel.awaitState(
        predicate: (FeedFormUiState) -> Boolean,
    ): FeedFormUiState = withTimeout(AWAIT_TIMEOUT_MS) { uiState.first(predicate) }

    private fun channel(items: List<RssItem> = emptyList(), title: String? = "Example Blog") =
        RssChannel(
            title = title,
            link = null,
            description = null,
            image = null,
            lastBuildDate = null,
            updatePeriod = null,
            items = items,
            itunesChannelData = null,
            youtubeChannelData = null,
        )

    private companion object {
        const val ADDED_AT = 1_000L
        const val AWAIT_TIMEOUT_MS = 5_000L
        const val EXISTING_URL = "https://existing.example.com/rss"
        const val VALID_URL = "https://example.com/rss"
    }
}
