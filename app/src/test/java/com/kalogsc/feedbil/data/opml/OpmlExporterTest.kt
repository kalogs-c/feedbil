package com.kalogsc.feedbil.data.opml

import com.kalogsc.feedbil.domain.model.Feed
import org.junit.Assert.assertTrue
import org.junit.Test

class OpmlExporterTest {

    @Test
    fun `exports one outline per feed in subscription order`() {
        val xml = OpmlExporter.export(
            listOf(
                Feed(id = 1, name = "Kotlin Blog", url = "https://blog.example.com/rss", addedAt = 0),
                Feed(id = 2, name = "Android Weekly", url = "https://weekly.example.com/feed", addedAt = 1),
            ),
        )

        assertTrue(xml.startsWith("""<?xml version="1.0" encoding="UTF-8"?>"""))
        assertTrue(xml.contains("<opml version=\"2.0\">"))
        assertTrue(xml.contains("<title>Feedbil</title>"))
        assertTrue(
            xml.contains(
                "<outline type=\"rss\" text=\"Kotlin Blog\" title=\"Kotlin Blog\" " +
                    "xmlUrl=\"https://blog.example.com/rss\"/>",
            ),
        )
        assertTrue(xml.indexOf("Kotlin Blog") < xml.indexOf("Android Weekly"))
    }

    @Test
    fun `escapes attribute values and drops control characters`() {
        val xml = OpmlExporter.export(
            listOf(
                Feed(
                    id = 1,
                    name = "A & B \"quoted\" <tag> 'x' ${Char(0)}bad",
                    url = "https://example.com/rss?a=1&b=2",
                    addedAt = 0,
                ),
            ),
        )

        assertTrue(xml.contains("A &amp; B &quot;quoted&quot; &lt;tag&gt; &apos;x&apos;"))
        assertTrue(xml.contains("xmlUrl=\"https://example.com/rss?a=1&amp;b=2\""))
        assertTrue(xml.contains("&apos;x&apos; bad"))
        assertTrue(!xml.contains(Char(0).toString()))
    }

    @Test
    fun `writes encoded categories only for feeds that have tags`() {
        val xml = OpmlExporter.export(
            listOf(
                Feed(id = 1, name = "Tagged", url = "https://one.example.com/rss", addedAt = 0),
                Feed(id = 2, name = "Plain", url = "https://two.example.com/rss", addedAt = 1),
            ),
            mapOf(1L to listOf("News", "Tech, Tips", "A/B", "100%", "A & B")),
        )

        assertTrue(
            xml.contains("category=\"News,Tech%2C Tips,A%2FB,100%25,A &amp; B\""),
        )
        assertTrue(xml.lines().any { it.contains("Plain") && !it.contains("category=") })
    }

    @Test
    fun `an empty feed list produces an empty body`() {
        val xml = OpmlExporter.export(emptyList())

        assertTrue(xml.contains("<body>\n  </body>"))
        assertTrue(!xml.contains("<outline"))
    }
}
