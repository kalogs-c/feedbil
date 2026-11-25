package com.kalogsc.feedbil.ui.feeds

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.data.local.FeedDao
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.entity.FeedEntity
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.data.opml.OpmlImportCandidate
import com.kalogsc.feedbil.data.opml.OpmlImportStatus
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
    private val tagRepository = TagRepository(database)

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `stored feeds are listed in subscription order`() = runBlocking {
        repository.add("First", "https://first.example.com/rss")
        repository.add("Second", "https://second.example.com/rss")

        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))

        val state = viewModel.awaitState { !it.isLoading }
        assertEquals(listOf("First", "Second"), state.feeds.map { it.name })
        assertFalse(state.loadFailed)
    }

    @Test
    fun `an empty database produces an empty list`() = runBlocking {
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))

        val state = viewModel.awaitState { !it.isLoading }
        assertTrue(state.feeds.isEmpty())
    }

    @Test
    fun `deleting a feed removes it from the list`() = runBlocking {
        val feed = repository.add("Example", "https://example.com/rss")
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))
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
    fun `a prepared preview selects new rows by default`() = runBlocking {
        repository.add("Existing", "https://existing.example.com/rss")
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))

        viewModel.prepareImport(importXml())

        val state = viewModel.awaitState { it.importCandidates.isNotEmpty() }
        assertTrue(state.isImportPreviewOpen)
        assertEquals(
            listOf(
                OpmlImportCandidate("First", "https://first.example.com/rss", OpmlImportStatus.NEW),
                OpmlImportCandidate("Second", "https://second.example.com/rss", OpmlImportStatus.NEW),
                OpmlImportCandidate(
                    "Existing",
                    "https://existing.example.com/rss",
                    OpmlImportStatus.DUPLICATE_IN_STORAGE,
                ),
                OpmlImportCandidate("Bad url", "ftp://example.com/rss", OpmlImportStatus.INVALID_URL),
            ),
            state.importCandidates,
        )
        assertEquals(setOf(0, 1), state.selectedImportIndices)
        assertEquals(listOf("Existing"), repository.getAll().map { it.name })
    }

    @Test
    fun `confirming stores only kept rows and reports skipped ones`() = runBlocking {
        repository.add("Existing", "https://existing.example.com/rss")
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))
        val received = async(Dispatchers.Main) { viewModel.events.first() }
        viewModel.prepareImport(importXml())
        viewModel.awaitState { it.importCandidates.isNotEmpty() }

        viewModel.toggleImport(1)
        viewModel.toggleImport(2) // A disabled row must stay excluded.
        viewModel.confirmImport()

        assertEquals(
            FeedListEvent.ImportSucceeded(imported = 1, skipped = 3),
            withTimeout(AWAIT_TIMEOUT_MS) { received.await() },
        )
        assertEquals(listOf("Existing", "First"), repository.getAll().map { it.name })
        assertEquals(emptySet<Int>(), viewModel.uiState.value.selectedImportIndices)
        assertFalse(viewModel.uiState.value.isImportPreviewOpen)
    }

    @Test
    fun `a preview carries tags and confirmation reports skipped tags`() = runBlocking {
        val overLong = "x".repeat(41)
        val xml = """
            <opml version="2.0"><body>
              <outline title="Tagged" xmlUrl="https://tagged.example.com/rss"
                       category="News,$overLong"/>
            </body></opml>
        """.trimIndent()
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))
        val received = async(Dispatchers.Main) { viewModel.events.first() }

        viewModel.prepareImport(xml)
        val state = viewModel.awaitState { it.importCandidates.isNotEmpty() }
        assertEquals(listOf("News"), state.importCandidates.single().tags)
        assertEquals(1, state.importCandidates.single().skippedTagCount)

        viewModel.confirmImport()

        assertEquals(
            FeedListEvent.ImportSucceeded(imported = 1, skipped = 0, skippedTags = 1),
            withTimeout(AWAIT_TIMEOUT_MS) { received.await() },
        )
        val feed = repository.getAll().single()
        assertEquals(listOf("News"), tagRepository.getByFeed(feed.id).map { it.name })
    }

    @Test
    fun `skipped tags count rows the user excluded too`() = runBlocking {
        val overLong = "x".repeat(41)
        val xml = """
            <opml version="2.0"><body>
              <outline title="Kept" xmlUrl="https://kept.example.com/rss" category="News"/>
              <outline title="Excluded" xmlUrl="https://excluded.example.com/rss" category="$overLong"/>
            </body></opml>
        """.trimIndent()
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))
        val received = async(Dispatchers.Main) { viewModel.events.first() }

        viewModel.prepareImport(xml)
        viewModel.awaitState { it.importCandidates.isNotEmpty() }
        viewModel.toggleImport(1)
        viewModel.confirmImport()

        assertEquals(
            FeedListEvent.ImportSucceeded(imported = 1, skipped = 1, skippedTags = 1),
            withTimeout(AWAIT_TIMEOUT_MS) { received.await() },
        )
    }

    @Test
    fun `cancelling the preview stores nothing`() = runBlocking {
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))
        viewModel.prepareImport(importXml())
        viewModel.awaitState { it.importCandidates.isNotEmpty() }

        viewModel.cancelImport()

        assertFalse(viewModel.uiState.value.isImportPreviewOpen)
        assertEquals(0, repository.count())
    }

    @Test
    fun `an empty OPML document emits an empty event`() = runBlocking {
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))
        val received = async(Dispatchers.Main) { viewModel.events.first() }

        viewModel.prepareImport("<opml version=\"2.0\"><body/></opml>")

        assertEquals(FeedListEvent.ImportEmpty, withTimeout(AWAIT_TIMEOUT_MS) { received.await() })
        assertFalse(viewModel.uiState.value.isImportPreviewOpen)
        assertEquals(0, repository.count())
    }

    @Test
    fun `an invalid OPML document emits an import failure`() = runBlocking {
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))
        val received = async(Dispatchers.Main) { viewModel.events.first() }

        viewModel.prepareImport("<opml><body>")

        assertEquals(FeedListEvent.ImportFailed, withTimeout(AWAIT_TIMEOUT_MS) { received.await() })
        assertEquals(0, repository.count())
    }

    @Test
    fun `repeated confirmations import the selection only once`() = runBlocking {
        val insertDao = CountingInsertDao(database.feedDao())
        val countingRepository = FeedRepository(insertDao) { ADDED_AT }
        val viewModel = FeedListViewModel(countingRepository, OpmlService(countingRepository, tagRepository))
        val received = async(Dispatchers.Main) { viewModel.events.first() }
        viewModel.prepareImport(importXml())
        viewModel.awaitState { it.importCandidates.isNotEmpty() }

        viewModel.confirmImport()
        viewModel.confirmImport()

        assertEquals(
            FeedListEvent.ImportSucceeded(imported = 3, skipped = 1),
            withTimeout(AWAIT_TIMEOUT_MS) { received.await() },
        )
        assertEquals(3, insertDao.calls)
        assertEquals(3, countingRepository.count())
    }

    private fun importXml(): String = """
        <opml version="2.0"><body>
          <outline title="First" xmlUrl="https://first.example.com/rss"/>
          <outline title="Second" xmlUrl="https://second.example.com/rss"/>
          <outline title="Existing" xmlUrl="https://existing.example.com/rss"/>
          <outline title="Bad url" xmlUrl="ftp://example.com/rss"/>
        </body></opml>
    """.trimIndent()

    @Test
    fun `export text contains the stored feeds`() = runBlocking {
        repository.add("Example", "https://example.com/rss")
        val viewModel = FeedListViewModel(repository, OpmlService(repository, tagRepository))

        val xml = viewModel.exportText()

        assertTrue(xml.contains("text=\"Example\""))
        assertTrue(xml.contains("xmlUrl=\"https://example.com/rss\""))
    }

    private fun failingViewModel(): FeedListViewModel {
        val repository = failingRepository()
        return FeedListViewModel(repository, OpmlService(repository, tagRepository))
    }

    private fun failingRepository(): FeedRepository =
        FeedRepository(ThrowingDeleteDao(database.feedDao())) { ADDED_AT }

    /** Delegates everything except deletion, which fails deterministically. */
    private class ThrowingDeleteDao(private val delegate: FeedDao) : FeedDao by delegate {
        override suspend fun deleteById(id: Long) {
            throw IOException("delete failed")
        }
    }

    /** Counts writes so a repeated confirmation cannot pass unnoticed. */
    private class CountingInsertDao(private val delegate: FeedDao) : FeedDao by delegate {
        var calls = 0
            private set

        override suspend fun insert(feed: FeedEntity): Long {
            calls++
            return delegate.insert(feed)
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
