package com.kalogsc.feedbil.data.opml

import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.TagRepository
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
    private val tagRepository = TagRepository(database)
    private val service = OpmlService(repository, tagRepository)

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `prepare classifies new, duplicate and invalid entries without storing`() = runBlocking {
        repository.add("Existing", "https://existing.example.com/rss")
        val xml = """
            <opml version="2.0"><body>
              <outline title="New Feed" xmlUrl="https://new.example.com/rss"/>
              <outline title="Duplicate" xmlUrl="https://existing.example.com/rss"/>
              <outline title="Bad url" xmlUrl="ftp://example.com/rss"/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlPrepareResult.Candidates(
                listOf(
                    OpmlImportCandidate("New Feed", "https://new.example.com/rss", OpmlImportStatus.NEW),
                    OpmlImportCandidate(
                        "Duplicate",
                        "https://existing.example.com/rss",
                        OpmlImportStatus.DUPLICATE_IN_STORAGE,
                    ),
                    OpmlImportCandidate("Bad url", "ftp://example.com/rss", OpmlImportStatus.INVALID_URL),
                ),
            ),
            service.prepare(xml),
        )
        assertEquals(listOf("Existing"), repository.getAll().map { it.name })
    }

    @Test
    fun `a url repeated inside the file is a duplicate after the first`() = runBlocking {
        val xml = """
            <opml version="2.0"><body>
              <outline title="First" xmlUrl="https://example.com/rss"/>
              <outline title="Second" xmlUrl="https://example.com/rss"/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlPrepareResult.Candidates(
                listOf(
                    OpmlImportCandidate("First", "https://example.com/rss", OpmlImportStatus.NEW),
                    OpmlImportCandidate(
                        "Second",
                        "https://example.com/rss",
                        OpmlImportStatus.DUPLICATE_IN_FILE,
                    ),
                ),
            ),
            service.prepare(xml),
        )
        assertEquals(0, repository.count())
    }

    @Test
    fun `importSelected stores only the selected importable rows`() = runBlocking {
        val xml = """
            <opml version="2.0"><body>
              <outline title="First" xmlUrl="https://first.example.com/rss"/>
              <outline title="Second" xmlUrl="https://second.example.com/rss"/>
              <outline title="Duplicate" xmlUrl="https://first.example.com/rss"/>
            </body></opml>
        """.trimIndent()
        val candidates = candidatesFor(xml)

        val imported = service.importSelected(listOf(candidates[0], candidates[2]))

        assertEquals(1, imported)
        assertEquals(listOf("First"), repository.getAll().map { it.name })
    }

    @Test
    fun `a missing name falls back to the url host`() = runBlocking {
        val xml = """
            <opml version="2.0"><body>
              <outline xmlUrl="https://blog.example.com/rss"/>
            </body></opml>
        """.trimIndent()

        val candidates = candidatesFor(xml)

        assertEquals("blog.example.com", candidates.single().name)
        service.importSelected(candidates)
        assertEquals("blog.example.com", repository.getAll().single().name)
    }

    @Test
    fun `an over-long name falls back to the url host`() = runBlocking {
        val xml = """
            <opml version="2.0"><body>
              <outline title="${"x".repeat(81)}" xmlUrl="https://blog.example.com/rss"/>
            </body></opml>
        """.trimIndent()

        val candidates = candidatesFor(xml)

        assertEquals("blog.example.com", candidates.single().name)
        service.importSelected(candidates)
        assertEquals("blog.example.com", repository.getAll().single().name)
    }

    @Test
    fun `an over-long fallback host is an invalid name`() = runBlocking {
        val host = "a".repeat(81)
        val xml = """
            <opml version="2.0"><body>
              <outline xmlUrl="https://$host.com/rss"/>
            </body></opml>
        """.trimIndent()

        val candidates = candidatesFor(xml)

        assertEquals(OpmlImportStatus.INVALID_NAME, candidates.single().status)
        assertEquals(0, service.importSelected(candidates))
        assertEquals(0, repository.count())
    }

    @Test
    fun `prepare decodes valid tags and counts invalid or repeated ones`() = runBlocking {
        val overLong = "x".repeat(41)
        val xml = """
            <opml version="2.0"><body>
              <outline title="Feed" xmlUrl="https://example.com/rss"
                       category="News, news ,Tech%2C Tips,$overLong,Malformed%zz"/>
            </body></opml>
        """.trimIndent()

        val candidate = candidatesFor(xml).single()

        assertEquals(listOf("News", "Tech, Tips", "Malformed%zz"), candidate.tags)
        assertEquals(2, candidate.skippedTagCount)
        assertEquals(0, tagRepository.getAll().size)
    }

    @Test
    fun `importSelected reuses tags by name and attaches them only to new feeds`() = runBlocking {
        val existingTag = tagRepository.create("Existing")
        repository.add("Stored", "https://stored.example.com/rss")
        val xml = """
            <opml version="2.0"><body>
              <outline title="First" xmlUrl="https://first.example.com/rss" category="Existing,News"/>
              <outline title="Second" xmlUrl="https://second.example.com/rss" category="news"/>
              <outline title="Stored" xmlUrl="https://stored.example.com/rss" category="Other"/>
            </body></opml>
        """.trimIndent()

        assertEquals(2, service.importSelected(candidatesFor(xml)))
        assertEquals(listOf("Existing", "News"), tagRepository.getAll().map { it.name })

        val first = repository.getAll().single { it.name == "First" }
        val second = repository.getAll().single { it.name == "Second" }
        val stored = repository.getAll().single { it.name == "Stored" }
        assertEquals(listOf("Existing", "News"), tagRepository.getByFeed(first.id).map { it.name })
        assertEquals(listOf("News"), tagRepository.getByFeed(second.id).map { it.name })
        assertEquals(emptyList<String>(), tagRepository.getByFeed(stored.id).map { it.name })
        assertEquals(existingTag.id, tagRepository.getAll().single { it.name == "Existing" }.id)
    }

    @Test
    fun `a malformed document cannot be previewed or stored`() = runBlocking {
        assertEquals(OpmlPrepareResult.InvalidDocument, service.prepare("<opml><body>"))

        assertEquals(0, repository.count())
    }

    private suspend fun candidatesFor(xml: String): List<OpmlImportCandidate> =
        (service.prepare(xml) as OpmlPrepareResult.Candidates).items

    @Test
    fun `export contains every stored feed`() = runBlocking {
        repository.add("One", "https://one.example.com/rss")
        repository.add("Two", "https://two.example.com/rss")

        val xml = service.export()

        assertTrue(xml.contains("text=\"One\""))
        assertTrue(xml.contains("xmlUrl=\"https://two.example.com/rss\""))
    }

    @Test
    fun `export writes each feed's tags as a category`() = runBlocking {
        val feed = repository.add("Tagged", "https://tagged.example.com/rss")
        val tag = tagRepository.create("News")
        tagRepository.setFeedTags(feed.id, setOf(tag.id))

        val xml = service.export()

        assertTrue(xml.contains("xmlUrl=\"https://tagged.example.com/rss\" category=\"News\""))
    }

    @Test
    fun `exported categories round trip through prepare with special names`() = runBlocking {
        val feed = repository.add("Feed", "https://feed.example.com/rss")
        val names = listOf(
            "Comma, Tag",
            "Slash/Tag",
            "100%",
            "A & B",
            "Quote \"Tag\"",
            "Line\nBreak",
            "Tab\tHere",
        )
        val ids = names.map { tagRepository.create(it).id }.toSet()
        tagRepository.setFeedTags(feed.id, ids)
        val expected = tagRepository.getByFeed(feed.id).map { it.name }

        val candidate = candidatesFor(service.export()).single()

        assertEquals(expected, candidate.tags)
        assertEquals(0, candidate.skippedTagCount)
    }
}
