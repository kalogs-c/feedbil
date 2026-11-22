package com.kalogsc.feedbil.data.remote

import com.kalogsc.feedbil.domain.ChapterTimeParser
import com.kalogsc.feedbil.domain.model.ChapterDraft
import com.kalogsc.feedbil.domain.model.ChapterSource
import org.json.JSONObject

/**
 * Reads the Podcast Index chapters JSON format (`application/json+chapters`).
 * `startTime` may be a number of seconds or a clock string such as `00:03:35`.
 * Uses `org.json` from the platform so no new dependency is needed.
 */
object PodcastIndexChapterParser {

    private const val MAX_CHAPTERS = 50

    fun parse(json: String): List<ChapterDraft> {
        val chapters = JSONObject(json).optJSONArray("chapters") ?: return emptyList()
        val drafts = mutableListOf<ChapterDraft>()
        for (index in 0 until minOf(chapters.length(), MAX_CHAPTERS)) {
            val item = chapters.optJSONObject(index) ?: continue
            val startMs = parseStartTime(item.opt("startTime")) ?: continue
            val title = ChapterExtractor.cleanTitle(item.optString("title")) ?: continue
            drafts += ChapterDraft(startMs, title, ChapterSource.PODCAST_INDEX)
        }
        return drafts.sortedBy { it.startMs }.distinctBy { it.startMs }
    }

    private fun parseStartTime(value: Any?): Long? = when (value) {
        is Number -> (value.toDouble() * 1_000L).toLong().takeIf { it >= 0 }
        is String -> value.toDoubleOrNull()
            ?.let { (it * 1_000L).toLong().takeIf { millis -> millis >= 0 } }
            ?: ChapterTimeParser.parse(value)
        else -> null
    }
}
