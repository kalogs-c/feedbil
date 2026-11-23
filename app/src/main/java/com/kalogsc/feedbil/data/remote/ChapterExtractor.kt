package com.kalogsc.feedbil.data.remote

import com.kalogsc.feedbil.domain.ArticleIdentity
import com.kalogsc.feedbil.domain.ChapterTimeParser
import com.kalogsc.feedbil.domain.HttpUrlValidator
import com.kalogsc.feedbil.domain.model.ChapterDraft
import com.kalogsc.feedbil.domain.model.ChapterSource
import com.prof18.rssparser.model.RssItem
import kotlinx.coroutines.CancellationException
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

/**
 * Extracts one chapter list per feed item using the approved precedence:
 *
 * 1. inline Podlove Simple Chapters from the raw feed XML;
 * 2. `00:03:35 - Title` lines from the stored description/content;
 * 3. Podcast Index JSON, fetched only when the first two yield nothing.
 *
 * Feed data is untrusted: titles are stripped of markup, bounded, deduplicated
 * by start time, and the list is capped. Parsing never throws for malformed
 * input, and a failed chapter-JSON fetch does not fail the feed refresh.
 */
object ChapterExtractor {

    private const val PODLOVE_NS = "http://podlove.org/simple-chapters"
    private const val PODCAST_INDEX_NS = "https://podcastindex.org/namespace/1.0"
    private const val MAX_CHAPTERS = 50
    private const val MAX_TITLE_CHARS = 120

    private val timestamp = Regex(
        """(?<!\d)(?:(\d{1,2}):)?(\d{1,2}):(\d{2})\s*[-–—:]\s*([^<\n]{1,$MAX_TITLE_CHARS})""",
    )
    private val htmlTag = Regex("<[^>]*>")
    private val whitespace = Regex("\\s+")
    private val entityPattern = Regex("&(#x?[0-9A-Fa-f]+|[A-Za-z]+);")
    private val simpleEntities = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"",
        "apos" to "'", "nbsp" to " ", "39" to "'",
    )

    suspend fun extract(
        xml: String,
        items: List<RssItem>,
        fetchJson: suspend (String) -> String,
    ): Map<String, List<ChapterDraft>> {
        if (items.isEmpty()) return emptyMap()
        val inline = parseInline(xml)
        val result = LinkedHashMap<String, List<ChapterDraft>>()

        items.forEach { item ->
            val identity = ArticleIdentity.of(item.guid, item.link) ?: return@forEach
            val source = inline[identity] ?: InlineChapters()
            val chapters = source.psc.takeIf { it.isNotEmpty() }
                ?: fromDescription(item.content, item.description)
                ?: source.jsonUrl?.let { fetchSafely(it, fetchJson) }
                ?: emptyList()
            if (chapters.isNotEmpty()) result[identity] = chapters
        }
        return result
    }

    /**
     * Reads psc chapters and the Podcast Index URL per `<item>`, keyed by the
     * item's identity rather than its position. rssparser may skip a malformed
     * item, so a positional match could attach chapters to the wrong article.
     */
    private fun parseInline(xml: String): Map<String, InlineChapters> {
        val byIdentity = LinkedHashMap<String, InlineChapters>()
        try {
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
            parser.setInput(StringReader(xml))
            var inItem = false
            var collectingTag: String? = null
            var currentLink: String? = null
            var currentGuid: String? = null
            var psc = emptyList<ChapterDraft>()
            var jsonUrl: String? = null
            val identityText = StringBuilder()

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "item" -> {
                            inItem = true
                            collectingTag = null
                            currentLink = null
                            currentGuid = null
                            psc = emptyList()
                            jsonUrl = null
                        }

                        "link" -> if (inItem && currentLink == null) {
                            collectingTag = "link"
                            identityText.setLength(0)
                        }

                        "guid" -> if (inItem && currentGuid == null) {
                            collectingTag = "guid"
                            identityText.setLength(0)
                        }

                        "chapter" -> if (inItem && parser.namespace == PODLOVE_NS) {
                            val startMs = ChapterTimeParser.parse(parser.getAttributeValue(null, "start"))
                            val title = cleanTitle(parser.getAttributeValue(null, "title"))
                            if (startMs != null && title != null) {
                                psc = psc + ChapterDraft(startMs, title, ChapterSource.PODLOVE)
                            }
                        }

                        "chapters" -> if (inItem && parser.namespace == PODCAST_INDEX_NS) {
                            jsonUrl = parser.getAttributeValue(null, "url")
                        }
                    }

                    XmlPullParser.TEXT, XmlPullParser.CDSECT ->
                        if (collectingTag != null) identityText.append(parser.text)

                    XmlPullParser.END_TAG -> when (parser.name) {
                        "link" -> if (collectingTag == "link") {
                            collectingTag = null
                            currentLink = identityText.toString().trim().takeIf { it.isNotEmpty() }
                        }

                        "guid" -> if (collectingTag == "guid") {
                            collectingTag = null
                            currentGuid = identityText.toString().trim().takeIf { it.isNotEmpty() }
                        }

                        "item" -> {
                            ArticleIdentity.of(currentGuid, currentLink)?.let {
                                byIdentity[it] = InlineChapters(finish(psc), jsonUrl)
                            }
                            inItem = false
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            // A malformed feed must not lose its articles; chapters are optional.
        }
        return byIdentity
    }

    private fun fromDescription(vararg html: String?): List<ChapterDraft>? {
        val drafts = html.flatMap { it?.let(::fromText).orEmpty() }
        return finish(drafts).takeIf { it.isNotEmpty() }
    }

    private fun fromText(text: String): List<ChapterDraft> = buildList {
        timestamp.findAll(text).forEach { match ->
            val hours = match.groupValues[1]
            val clock = if (hours.isEmpty()) {
                "${match.groupValues[2]}:${match.groupValues[3]}"
            } else {
                "$hours:${match.groupValues[2]}:${match.groupValues[3]}"
            }
            val startMs = ChapterTimeParser.parse(clock) ?: return@forEach
            val title = cleanTitle(match.groupValues[4]) ?: return@forEach
            add(ChapterDraft(startMs, title, ChapterSource.DESCRIPTION))
        }
    }

    private suspend fun fetchSafely(url: String, fetchJson: suspend (String) -> String): List<ChapterDraft> {
        val safeUrl = HttpUrlValidator.sanitize(url) ?: return emptyList()
        return try {
            PodcastIndexChapterParser.parse(fetchJson(safeUrl))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Cleans feed-provided text and enforces the list boundary. */
    internal fun cleanTitle(raw: String?): String? {
        if (raw == null) return null
        var text = htmlTag.replace(raw, " ")
        text = entityPattern.replace(text) { match ->
            val name = match.groupValues[1]
            when {
                name.startsWith("#x", ignoreCase = true) ->
                    name.substring(2).toIntOrNull(16)?.let(::safeChar) ?: match.value
                name.startsWith("#") -> name.substring(1).toIntOrNull()?.let(::safeChar) ?: match.value
                else -> simpleEntities[name.lowercase()] ?: match.value
            }
        }
        return whitespace.replace(text, " ").trim().take(MAX_TITLE_CHARS).takeIf { it.isNotEmpty() }
    }

    private fun safeChar(codePoint: Int): String? =
        if (codePoint in 0..0x10FFFF && codePoint !in 0xD800..0xDFFF) {
            String(Character.toChars(codePoint))
        } else {
            null
        }

    private fun finish(drafts: List<ChapterDraft>): List<ChapterDraft> = drafts
        .sortedBy { it.startMs }
        .distinctBy { it.startMs }
        .take(MAX_CHAPTERS)

    private data class InlineChapters(
        val psc: List<ChapterDraft> = emptyList(),
        var jsonUrl: String? = null,
    )
}
