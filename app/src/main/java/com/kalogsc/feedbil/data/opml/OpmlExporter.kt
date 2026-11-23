package com.kalogsc.feedbil.data.opml

import com.kalogsc.feedbil.domain.model.Feed

/** Builds an OPML 2.0 subscription list from the stored feeds. */
object OpmlExporter {

    fun export(feeds: List<Feed>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""")
        append('\n')
        append("<opml version=\"2.0\">\n")
        append("  <head>\n")
        append("    <title>Feedbil</title>\n")
        append("  </head>\n")
        append("  <body>\n")
        feeds.forEach { feed ->
            val name = escape(feed.name)
            val url = escape(feed.url)
            append("    <outline type=\"rss\" text=\"$name\" title=\"$name\" xmlUrl=\"$url\"/>\n")
        }
        append("  </body>\n")
        append("</opml>\n")
    }

    /** Escapes attribute values and drops XML control characters. */
    private fun escape(value: String): String = buildString {
        value.forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\t', '\n', '\r' -> append(char)
                else -> if (char.code >= 0x20) append(char)
            }
        }
    }
}
