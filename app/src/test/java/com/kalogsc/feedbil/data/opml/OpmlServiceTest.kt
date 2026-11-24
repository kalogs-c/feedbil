package com.kalogsc.feedbil.data.opml

import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.testContext
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpmlServiceTest {

    private val database: FeedbilDatabase = createInMemoryDatabase(testContext())
    private val repository = FeedRepository(database.feedDao()) { 1_000L }
    private val service = OpmlService(repository)

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `imports valid feeds and reports skipped entries`() = runBlocking {
        repository.add("Existing", "https://existing.example.com/rss")
        val xml = """
            <opml version="2.0"><body>
              <outline title="New Feed" xmlUrl="https://new.example.com/rss"/>
              <outline title="Duplicate" xmlUrl="https://existing.example.com/rss"/>
              <outline title="Bad url" xmlUrl="ftp://example.com/rss"/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlImportResult.Success(imported = 1, duplicates = 1, invalid = 1),
            service.import(xml),
        )
        assertEquals(listOf("Existing", "New Feed"), repository.getAll().map { it.name })
    }

    @Test
    fun `a url repeated inside the file is imported once`() = runBlocking {
        val xml = """
            <opml version="2.0"><body>
              <outline title="First" xmlUrl="https://example.com/rss"/>
              <outline title="Second" xmlUrl="https://example.com/rss"/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlImportResult.Success(imported = 1, duplicates = 1, invalid = 0),
            service.import(xml),
        )
        assertEquals(1, repository.count())
    }

    @Test
    fun `a missing name falls back to the url host`() = runBlocking {
        val xml = """
            <opml version="2.0"><body>
              <outline xmlUrl="https://blog.example.com/rss"/>
            </body></opml>
        """.trimIndent()

        assertEquals(OpmlImportResult.Success(1, 0, 0), service.import(xml))
        assertEquals("blog.example.com", repository.getAll().single().name)
    }

    @Test
    fun `an over-long name falls back to the url host`() = runBlocking {
        val xml = """
            <opml version="2.0"><body>
              <outline title="${"x".repeat(81)}" xmlUrl="https://blog.example.com/rss"/>
            </body></opml>
        """.trimIndent()

        assertEquals(OpmlImportResult.Success(1, 0, 0), service.import(xml))
        assertEquals("blog.example.com", repository.getAll().single().name)
    }

    @Test
    fun `an over-long fallback host is counted as invalid`() = runBlocking {
        val host = "a".repeat(81)
        val xml = """
            <opml version="2.0"><body>
              <outline xmlUrl="https://$host.com/rss"/>
            </body></opml>
        """.trimIndent()

        assertEquals(OpmlImportResult.Success(0, 0, 1), service.import(xml))
        assertEquals(0, repository.count())
    }

    @Test
    fun `a malformed document changes nothing`() = runBlocking {
        assertEquals(OpmlImportResult.InvalidDocument, service.import("<opml><body>"))

        assertEquals(0, repository.count())
    }

    @Test
    fun `export contains every stored feed`() = runBlocking {
        repository.add("One", "https://one.example.com/rss")
        repository.add("Two", "https://two.example.com/rss")

        val xml = service.export()

        assertTrue(xml.contains("text=\"One\""))
        assertTrue(xml.contains("xmlUrl=\"https://two.example.com/rss\""))
    }
}
