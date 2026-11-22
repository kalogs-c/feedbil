package com.kalogsc.feedbil.domain

/**
 * Parses `HH:MM:SS`, `H:MM:SS` and `MM:SS` offsets into milliseconds. Used by
 * chapter extraction and by clickable timestamps in article content.
 */
object ChapterTimeParser {

    fun parse(value: String?): Long? {
        val parts = value?.trim()?.split(":") ?: return null
        val (hours, minutes, seconds) = when (parts.size) {
            3 -> Triple(parts[0].toLongOrNull() ?: return null, parts[1], parts[2])
            2 -> Triple(0L, parts[0], parts[1])
            else -> return null
        }
        val min = minutes.toLongOrNull() ?: return null
        val sec = seconds.toLongOrNull() ?: return null
        // Bounding hours keeps the millisecond multiplication well inside Long;
        // no real podcast chapter is anywhere near 100,000 hours in.
        if (hours < 0 || hours > 100_000 || min !in 0..59 || sec !in 0..59) return null
        return (hours * 3600 + min * 60 + sec) * 1_000L
    }
}
