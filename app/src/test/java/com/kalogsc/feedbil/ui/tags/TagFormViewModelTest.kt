package com.kalogsc.feedbil.ui.tags

import androidx.compose.ui.graphics.Color
import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.data.TagUpdateError
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.feedEntity
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.TagInputError
import com.kalogsc.feedbil.ui.theme.toTagColorHex
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class TagFormViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val database = createInMemoryDatabase(testContext())
    private val feedRepository = FeedRepository(database.feedDao())
    private val tagRepository = TagRepository(database, Random(42))

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `loads the stored tag with its name, colour and feeds`() = runBlocking {
        val feedId = database.feedDao().insert(feedEntity())
        val tag = tagRepository.create("Tech")
        tagRepository.setFeedTags(feedId, setOf(tag.id))

        val state = TagFormViewModel(tagRepository, feedRepository, tag.id).awaitState {
            !it.isLoading && it.feeds.size == 1
        }

        assertEquals("Tech", state.name)
        assertEquals(tag.colorHex, state.color.toTagColorHex())
        assertEquals(setOf(feedId), state.attachedFeedIds)
    }

    @Test
    fun `saving a renamed and recoloured tag persists the edit`() = runBlocking {
        val tag = tagRepository.create("Tech")
        val viewModel = TagFormViewModel(tagRepository, feedRepository, tag.id)
        viewModel.awaitState { !it.isLoading }

        viewModel.onNameChange("  News  ")
        viewModel.onHueChange(0f)
        viewModel.onSaturationChange(1f)
        viewModel.onValueChange(1f)
        viewModel.save()

        val state = viewModel.awaitState { it.saved }
        assertEquals(null, state.saveError)
        assertEquals(Color.Red.toTagColorHex(), state.color.toTagColorHex())
        val stored = tagRepository.getById(tag.id)!!
        assertEquals("News", stored.name)
        assertEquals("#FF0000", stored.colorHex)
    }

    @Test
    fun `duplicate names and blank names do not overwrite the tag`() = runBlocking {
        val tech = tagRepository.create("Tech")
        tagRepository.create("News")
        val viewModel = TagFormViewModel(tagRepository, feedRepository, tech.id)
        viewModel.awaitState { !it.isLoading }

        viewModel.onNameChange("news")
        viewModel.save()
        assertEquals(
            TagUpdateError.DUPLICATE_NAME,
            viewModel.awaitState { it.saveError != null }.saveError,
        )
        assertEquals("Tech", tagRepository.getById(tech.id)!!.name)

        viewModel.onNameChange("   ")
        viewModel.save()
        assertEquals(TagInputError.BLANK_NAME, viewModel.uiState.first().nameError)
        assertEquals("Tech", tagRepository.getById(tech.id)!!.name)
    }

    @Test
    fun `hue survives grey and black so the slider never snaps back`() = runBlocking {
        val tag = tagRepository.create("Tech")
        val viewModel = TagFormViewModel(tagRepository, feedRepository, tag.id)
        viewModel.awaitState { !it.isLoading }

        viewModel.onSaturationChange(0f)
        viewModel.onHueChange(120f)

        val grey = viewModel.uiState.first()
        assertEquals(120f, grey.hsv.hue, 0.001f)
        assertEquals(0f, grey.hsv.saturation, 0.001f)

        viewModel.onSaturationChange(1f)
        assertEquals("#00FF00", viewModel.uiState.first().color.toTagColorHex())

        viewModel.onValueChange(0f)
        viewModel.onHueChange(240f)
        assertEquals(240f, viewModel.uiState.first().hsv.hue, 0.001f)
    }

    @Test
    fun `toggling feeds in the picker persists the new attachment`() = runBlocking {
        val first = database.feedDao().insert(feedEntity(url = "https://one.example.com/rss"))
        val second = database.feedDao().insert(feedEntity(url = "https://two.example.com/rss"))
        val tag = tagRepository.create("Tech")
        val viewModel = TagFormViewModel(tagRepository, feedRepository, tag.id)
        viewModel.awaitState { !it.isLoading && it.feeds.size == 2 }

        viewModel.toggleFeed(first)
        viewModel.toggleFeed(second)
        awaitAttached(viewModel, setOf(first, second))
        awaitStoredFeedIds(tag.id, setOf(first, second))

        viewModel.toggleFeed(first)
        awaitAttached(viewModel, setOf(second))
        awaitStoredFeedIds(tag.id, setOf(second))
    }

    private suspend fun awaitAttached(viewModel: TagFormViewModel, ids: Set<Long>) = withTimeout(
        AWAIT_TIMEOUT_MS,
    ) {
        viewModel.uiState.first { it.attachedFeedIds == ids }
    }

    private suspend fun awaitStoredFeedIds(tagId: Long, ids: Set<Long>) = withTimeout(
        AWAIT_TIMEOUT_MS,
    ) {
        while (tagRepository.getFeedIds(tagId) != ids) delay(10L)
    }

    private suspend fun TagFormViewModel.awaitState(
        predicate: (TagFormUiState) -> Boolean,
    ): TagFormUiState = withTimeout(AWAIT_TIMEOUT_MS) { uiState.first(predicate) }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 5_000L
    }
}
