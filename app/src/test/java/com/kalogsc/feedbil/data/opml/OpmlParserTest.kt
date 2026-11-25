package com.kalogsc.feedbil.data.opml

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class OpmlParserTest {

    @Test
    fun `parses feeds from nested folders`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <opml version="2.0"><head><title>Feeds</title></head><body>
              <outline text="Technology">
                <outline type="rss" text="Android" title="Android Weekly" xmlUrl="https://example.com/rss"/>
              </outline>
              <outline type="atom" title="Atom Feed" xmlUrl="https://atom.example.com/feed"/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlParseResult.Success(
                listOf(
                    OpmlOutline("Android Weekly", "https://example.com/rss"),
                    OpmlOutline("Atom Feed", "https://atom.example.com/feed"),
                ),
            ),
            OpmlParser.parse(xml),
        )
    }

    @Test
    fun `falls back to text when title is missing`() {
        val xml = """
            <opml version="2.0"><body>
              <outline text="Fallback Name" xmlUrl="https://example.com/rss"/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlParseResult.Success(listOf(OpmlOutline("Fallback Name", "https://example.com/rss"))),
            OpmlParser.parse(xml),
        )
    }

    @Test
    fun `blank title falls back to text`() {
        val xml = """
            <opml version="2.0"><body>
              <outline title="   " text="Fallback Name" xmlUrl="https://example.com/rss"/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlParseResult.Success(listOf(OpmlOutline("Fallback Name", "https://example.com/rss"))),
            OpmlParser.parse(xml),
        )
    }

    @Test
    fun `skips outlines without a usable url`() {
        val xml = """
            <opml version="2.0"><body>
              <outline title="No url" text="No url"/>
              <outline title="Blank url" xmlUrl="   "/>
              <outline title="Has url" xmlUrl=" https://example.com/rss "/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlParseResult.Success(listOf(OpmlOutline("Has url", "https://example.com/rss"))),
            OpmlParser.parse(xml),
        )
    }

    @Test
    fun `decodes escaped attribute values`() {
        val xml = """
            <opml version="2.0"><body>
              <outline title="A &amp; B &quot;Feed&quot;" xmlUrl="https://example.com/rss?a=1&amp;b=2"/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlParseResult.Success(listOf(OpmlOutline("A & B \"Feed\"", "https://example.com/rss?a=1&b=2"))),
            OpmlParser.parse(xml),
        )
    }

    @Test
    fun `reads the category attribute without decoding it`() {
        val xml = """
            <opml version="2.0"><body>
              <outline title="Feed" xmlUrl="https://example.com/rss" category="News,Tech%2C Tips"/>
              <outline title="Blank" xmlUrl="https://blank.example.com/rss" category="   "/>
            </body></opml>
        """.trimIndent()

        assertEquals(
            OpmlParseResult.Success(
                listOf(
                    OpmlOutline(
                        name = "Feed",
                        url = "https://example.com/rss",
                        categories = "News,Tech%2C Tips",
                    ),
                    OpmlOutline(name = "Blank", url = "https://blank.example.com/rss"),
                ),
            ),
            OpmlParser.parse(xml),
        )
    }

    @Test
    fun `an empty body produces no outlines`() {
        assertEquals(
            OpmlParseResult.Success(emptyList()),
            OpmlParser.parse("<opml version=\"2.0\"><head/><body/></opml>"),
        )
    }

    @Test
    fun `malformed XML is rejected`() {
        assertEquals(OpmlParseResult.InvalidDocument, OpmlParser.parse("<opml><body><outline></opml>"))
    }

    @Test
    fun `an unclosed root is rejected`() {
        val xml = """
            <opml version="2.0"><body>
              <outline xmlUrl="https://example.com/rss"/>
            </body>
        """.trimIndent()

        assertEquals(OpmlParseResult.InvalidDocument, OpmlParser.parse(xml))
    }

    @Test
    fun `a different root element is rejected`() {
        assertEquals(
            OpmlParseResult.InvalidDocument,
            OpmlParser.parse("<rss><outline xmlUrl=\"https://example.com/rss\"/></rss>"),
        )
    }

    @Test
    fun `DOCTYPE declarations are rejected`() {
        val xml = """
            <!DOCTYPE opml [<!ENTITY secret "boom">]>
            <opml version="2.0"><body><outline title="&secret;" xmlUrl="https://example.com/rss"/></body></opml>
        """.trimIndent()

        assertEquals(OpmlParseResult.InvalidDocument, OpmlParser.parse(xml))
    }

    @Test
    fun `oversized documents are rejected`() {
        assertEquals(OpmlParseResult.InvalidDocument, OpmlParser.parse("x".repeat(2 * 1024 * 1024 + 1)))
    }
}
