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
    fun `an empty feed list produces an empty body`() {
        val xml = OpmlExporter.export(emptyList())

        assertTrue(xml.contains("<body>\n  </body>"))
        assertTrue(!xml.contains("<outline"))
    }
}
