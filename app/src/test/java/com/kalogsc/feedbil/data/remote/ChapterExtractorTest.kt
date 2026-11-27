package com.kalogsc.feedbil.data.remote

import com.kalogsc.feedbil.domain.ChapterTimeParser
import com.kalogsc.feedbil.domain.model.ChapterDraft
import com.kalogsc.feedbil.domain.model.ChapterSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Deterministic fixtures for the approved psc → description → JSON precedence. */
@RunWith(RobolectricTestRunner::class)
class ChapterExtractorTest {

    private val descriptionWithBlocks =
        "<strong>Blocos</strong><ul><li>00:03:35 - Barbenheimer</li>" +
            "<li>00:58:17 - Shin Kamen Rider</li></ul>"
    private val descriptionWithSpiderMan = "<li>1:12:33 - Spider-man: Across The Spider-verse</li>"
    private val descriptionWithoutChapters = "Sem capítulos."

    private val xml = """
        <rss version="2.0" xmlns:podcast="https://podcastindex.org/namespace/1.0">
          <channel>
            <item>
              <title>Ep 1</title><link>https://example.com/ep1</link>
              <description><![CDATA[$descriptionWithBlocks]]></description>
              <psc:chapters version="1.2" xmlns:psc="http://podlove.org/simple-chapters">
                <psc:chapter start="00:00:00" title="Introdução" />
                <psc:chapter start="00:03:35" title="Barbenheimer &amp; friends" />
              </psc:chapters>
              <podcast:chapters url="https://example.com/chapters1.json" type="application/json+chapters" />
            </item>
            <item>
              <title>Ep 2</title><link>https://example.com/ep2</link>
              <description><![CDATA[$descriptionWithSpiderMan]]></description>
              <podcast:chapters url="https://example.com/chapters2.json" type="application/json+chapters" />
            </item>
            <item>
              <title>Ep 3</title><link>https://example.com/ep3</link>
              <description>$descriptionWithoutChapters</description>
              <podcast:chapters url="https://example.com/chapters3.json" type="application/json+chapters" />
            </item>
          </channel>
        </rss>
    """.trimIndent()

    private val items = listOf(
        rssItem(link = "https://example.com/ep1", description = descriptionWithBlocks),
        rssItem(link = "https://example.com/ep2", description = descriptionWithSpiderMan),
        rssItem(link = "https://example.com/ep3", description = descriptionWithoutChapters),
    )

    private val chaptersJson = """
        {"version":"1.2.0","chapters":[
          {"startTime":0,"title":"Intro"},
          {"startTime":"00:01:05","title":"Tema"}
        ]}
    """.trimIndent()

    @Test
    fun `psc chapters win and suppress the JSON request`() = runBlocking {
        val requested = mutableListOf<String>()

        val result = ChapterExtractor.extract(xml, items) { url ->
            requested += url
            chaptersJson
        }

        assertEquals(
            listOf(
                ChapterDraft(0L, "Introdução", ChapterSource.PODLOVE),
                ChapterDraft(215_000L, "Barbenheimer & friends", ChapterSource.PODLOVE),
            ),
            result["l:https://example.com/ep1"],
        )
        assertTrue("psc should avoid the JSON fetch", "https://example.com/chapters1.json" !in requested)
    }

    @Test
    fun `description timestamps are used when psc is absent`() = runBlocking {
        val requested = mutableListOf<String>()

        val result = ChapterExtractor.extract(xml, items) { url ->
            requested += url
            chaptersJson
        }

        assertEquals(
            listOf(ChapterDraft(4_353_000L, "Spider-man: Across The Spider-verse", ChapterSource.DESCRIPTION)),
            result["l:https://example.com/ep2"],
        )
        assertTrue("description should avoid the JSON fetch", "https://example.com/chapters2.json" !in requested)
    }

    @Test
    fun `podcast index json is fetched only as the last fallback`() = runBlocking {
        val requested = mutableListOf<String>()

        val result = ChapterExtractor.extract(xml, items) { url ->
            requested += url
            chaptersJson
        }

        assertEquals(
            listOf(
                ChapterDraft(0L, "Intro", ChapterSource.PODCAST_INDEX),
                ChapterDraft(65_000L, "Tema", ChapterSource.PODCAST_INDEX),
            ),
            result["l:https://example.com/ep3"],
        )
        assertEquals(listOf("https://example.com/chapters3.json"), requested)
    }

    @Test
    fun `a failed json fetch leaves the article without chapters`() = runBlocking {
        val result = ChapterExtractor.extract(xml, items) { throw IllegalStateException("offline") }

        assertEquals(null, result["l:https://example.com/ep3"])
        assertEquals(2, result.size)
    }

    @Test
    fun `malformed xml falls back to description chapters and bad json adds nothing`() = runBlocking {
        val result = ChapterExtractor.extract("<rss><channel><item>", items) { "{not json" }

        assertEquals(
            listOf(
                ChapterDraft(215_000L, "Barbenheimer", ChapterSource.DESCRIPTION),
                ChapterDraft(3_497_000L, "Shin Kamen Rider", ChapterSource.DESCRIPTION),
            ),
            result["l:https://example.com/ep1"],
        )
        assertEquals(
            listOf(ChapterDraft(4_353_000L, "Spider-man: Across The Spider-verse", ChapterSource.DESCRIPTION)),
            result["l:https://example.com/ep2"],
        )
        assertEquals(null, result["l:https://example.com/ep3"])
    }

    @Test
    fun `cancellation during the json fallback is not swallowed`() = runBlocking {
        val result = runCatching {
            ChapterExtractor.extract(xml, items) { throw CancellationException("cancelled") }
        }

        assertTrue(result.exceptionOrNull() is CancellationException)
    }

    @Test
    fun `chapters attach to an item that has a guid but no link`() = runBlocking {
        val guidOnlyXml = """
            <rss version="2.0">
              <channel>
                <item><guid>ep-guid-only</guid></item>
              </channel>
            </rss>
        """.trimIndent()
        val item = rssItem(guid = "ep-guid-only", description = descriptionWithBlocks)

        val result = ChapterExtractor.extract(guidOnlyXml, listOf(item)) { error("no json needed") }

        assertEquals(
            listOf(
                ChapterDraft(215_000L, "Barbenheimer", ChapterSource.DESCRIPTION),
                ChapterDraft(3_497_000L, "Shin Kamen Rider", ChapterSource.DESCRIPTION),
            ),
            result["g:ep-guid-only"],
        )
    }

    @Test
    fun `clock formats and sanitized titles are parsed`() = runBlocking {
        val clean = ChapterExtractor.cleanTitle("<b>Foo &amp; Bar</b>  &#39;ok&#39;")

        assertEquals("Foo & Bar 'ok'", clean)
        assertEquals(215_000L, ChapterTimeParser.parse("00:03:35"))
        assertEquals(215_000L, ChapterTimeParser.parse("3:35"))
        assertEquals(null, ChapterTimeParser.parse("00:75:00"))
    }

    @Test
    fun `chapter titles decode the same named entities as article content`() {
        assertEquals(
            "Música é … ©",
            ChapterExtractor.cleanTitle("Música &eacute; &hellip; &copy;"),
        )
    }

    @Test
    fun `a non-breaking space in a chapter title is preserved`() {
        assertEquals("Música\u00A0é", ChapterExtractor.cleanTitle("Música&nbsp;é"))
    }
}
