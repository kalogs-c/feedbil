package com.kalogsc.feedbil.ui.common

/** Formats an audio offset as `M:SS` or `H:MM:SS` for player labels. */
object PlaybackTimeFormatter {

    fun format(positionMs: Long): String {
        val totalSeconds = (positionMs / 1_000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        val paddedSeconds = seconds.toString().padStart(2, '0')
        return if (hours > 0) {
            "$hours:${minutes.toString().padStart(2, '0')}:$paddedSeconds"
        } else {
            "$minutes:$paddedSeconds"
        }
    }
}
