package com.kalogsc.feedbil.ui.tags

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.TagInputError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class TagListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val database = createInMemoryDatabase(testContext())
    private val repository = TagRepository(database, Random(42))

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `stored tags are listed`() = runBlocking {
        repository.create("Tech")
        repository.create("News")

        val state = TagListViewModel(repository).awaitState { !it.isLoading }

        assertEquals(listOf("News", "Tech"), state.tags.map { it.name })
        assertEquals(listOf("News", "Tech"), state.visibleTags.map { it.name })
    }

    @Test
    fun `search filters the stored tags ignoring case`() = runBlocking {
        repository.create("Tech")
        repository.create("News")
        val viewModel = TagListViewModel(repository)
        viewModel.awaitState { !it.isLoading && it.tags.size == 2 }

        viewModel.onSearchChange("  tEc  ")

        assertEquals(listOf("Tech"), viewModel.uiState.first().visibleTags.map { it.name })
    }

    @Test
    fun `adding a tag stores it and clears the search`() = runBlocking {
        val viewModel = TagListViewModel(repository)
        viewModel.awaitState { !it.isLoading }

        viewModel.onSearchChange("  Tech  ")
        viewModel.onAddTag()

        val state = viewModel.awaitState { it.tags.any { tag -> tag.name == "Tech" } }
        assertEquals("", state.search)
        assertEquals(1, repository.getAll().size)
    }

    @Test
    fun `adding a tag with a blank name reports a validation error`() = runBlocking {
        val viewModel = TagListViewModel(repository)
        viewModel.awaitState { !it.isLoading }

        viewModel.onSearchChange("   ")
        viewModel.onAddTag()

        assertEquals(TagInputError.BLANK_NAME, viewModel.uiState.first().inputError)
        assertTrue(repository.getAll().isEmpty())
    }

    @Test
    fun `deleting a tag removes it from the observed list`() = runBlocking {
        val tag = repository.create("Tech")
        val viewModel = TagListViewModel(repository)
        viewModel.awaitState { it.tags.isNotEmpty() }

        viewModel.delete(tag.id)

        val state = viewModel.awaitState { it.tags.isEmpty() }
        assertTrue(state.tags.isEmpty())
        assertTrue(repository.getAll().isEmpty())
    }

    private suspend fun TagListViewModel.awaitState(
        predicate: (TagListUiState) -> Boolean,
    ): TagListUiState = withTimeout(AWAIT_TIMEOUT_MS) { uiState.first(predicate) }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 5_000L
    }
}
