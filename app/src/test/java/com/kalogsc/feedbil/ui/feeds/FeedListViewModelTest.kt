package com.kalogsc.feedbil.ui.feeds

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.local.FeedDao
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.data.opml.OpmlService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FeedListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val database: FeedbilDatabase = createInMemoryDatabase(testContext())
    private val repository = FeedRepository(database.feedDao()) { ADDED_AT }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `stored feeds are listed in subscription order`() = runBlocking {
        repository.add("First", "https://first.example.com/rss")
        repository.add("Second", "https://second.example.com/rss")

        val viewModel = FeedListViewModel(repository, OpmlService(repository))

        val state = viewModel.awaitState { !it.isLoading }
        assertEquals(listOf("First", "Second"), state.feeds.map { it.name })
        assertFalse(state.loadFailed)
    }

    @Test
    fun `an empty database produces an empty list`() = runBlocking {
        val viewModel = FeedListViewModel(repository, OpmlService(repository))

        val state = viewModel.awaitState { !it.isLoading }
        assertTrue(state.feeds.isEmpty())
    }

    @Test
    fun `deleting a feed removes it from the list`() = runBlocking {
        val feed = repository.add("Example", "https://example.com/rss")
        val viewModel = FeedListViewModel(repository, OpmlService(repository))
        viewModel.awaitState { it.feeds.isNotEmpty() }

        viewModel.delete(feed.id)

        val state = viewModel.awaitState { it.feeds.isEmpty() }
        assertTrue(state.feeds.isEmpty())
        assertEquals(0, repository.count())
    }

    @Test
    fun `a delete failure is emitted as an event`() = runBlocking {
        val viewModel = failingViewModel()
        // Collect on the test's Main dispatcher, the one viewModelScope uses. A collector on
        // runBlocking's single thread would deadlock the unconfined emit.
        val received = async(Dispatchers.Main) { viewModel.events.first() }

        viewModel.delete(1L)

        assertEquals(FeedListEvent.DeleteFailed, withTimeout(AWAIT_TIMEOUT_MS) { received.await() })
    }

    @Test
    fun `repeated delete failures emit repeated events`() = runBlocking {
        val viewModel = failingViewModel()
        val received = async(Dispatchers.Main) { viewModel.events.take(2).toList() }

        viewModel.delete(1L)
        viewModel.delete(2L)

        assertEquals(
            listOf(FeedListEvent.DeleteFailed, FeedListEvent.DeleteFailed),
            withTimeout(AWAIT_TIMEOUT_MS) { received.await() },
        )
    }

    @Test
    fun `importing OPML emits counts and stores feeds`() = runBlocking {
        val viewModel = FeedListViewModel(repository, OpmlService(repository))
        val received = async(Dispatchers.Main) { viewModel.events.first() }
        val xml = """
            <opml version="2.0"><body>
              <outline title="Imported" xmlUrl="https://imported.example.com/rss"/>
            </body></opml>
        """.trimIndent()

        viewModel.importOpml(xml)

        assertEquals(
            FeedListEvent.ImportSucceeded(imported = 1, duplicates = 0, invalid = 0),
            withTimeout(AWAIT_TIMEOUT_MS) { received.await() },
        )
        assertEquals(1, repository.count())
    }

    @Test
    fun `an invalid OPML document emits an import failure`() = runBlocking {
        val viewModel = FeedListViewModel(repository, OpmlService(repository))
        val received = async(Dispatchers.Main) { viewModel.events.first() }

        viewModel.importOpml("<opml><body>")

        assertEquals(FeedListEvent.ImportFailed, withTimeout(AWAIT_TIMEOUT_MS) { received.await() })
        assertEquals(0, repository.count())
    }

    @Test
    fun `export text contains the stored feeds`() = runBlocking {
        repository.add("Example", "https://example.com/rss")
        val viewModel = FeedListViewModel(repository, OpmlService(repository))

        val xml = viewModel.exportText()

        assertTrue(xml.contains("text=\"Example\""))
        assertTrue(xml.contains("xmlUrl=\"https://example.com/rss\""))
    }

    private fun failingViewModel(): FeedListViewModel {
        val repository = failingRepository()
        return FeedListViewModel(repository, OpmlService(repository))
    }

    private fun failingRepository(): FeedRepository =
        FeedRepository(ThrowingDeleteDao(database.feedDao())) { ADDED_AT }

    /** Delegates everything except deletion, which fails deterministically. */
    private class ThrowingDeleteDao(private val delegate: FeedDao) : FeedDao by delegate {
        override suspend fun deleteById(id: Long) {
            throw IOException("delete failed")
        }
    }

    private suspend fun FeedListViewModel.awaitState(
        predicate: (FeedListUiState) -> Boolean,
    ): FeedListUiState = withTimeout(AWAIT_TIMEOUT_MS) { uiState.first(predicate) }

    private companion object {
        const val ADDED_AT = 1_000L
        const val AWAIT_TIMEOUT_MS = 5_000L
    }
}
