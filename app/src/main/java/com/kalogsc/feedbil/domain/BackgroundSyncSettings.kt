package com.kalogsc.feedbil.domain

/**
 * User configuration for periodic feed sync. Disabled by default: the app must
 * never start background network work until the user asks for it.
 *
 * [intervalMillis] is clamped to [MIN_INTERVAL_MILLIS] when loaded, because
 * WorkManager cannot schedule a periodic job more often than every 15 minutes.
 */
data class BackgroundSyncSettings(
    val enabled: Boolean = false,
    val intervalMillis: Long = DEFAULT_INTERVAL_MILLIS,
    val notify: Boolean = false,
) {
    companion object {
        const val MIN_INTERVAL_MILLIS = 15L * 60 * 1000
        const val DEFAULT_INTERVAL_MILLIS = 6L * 60 * 60 * 1000

        fun sanitizeInterval(intervalMillis: Long): Long =
            if (intervalMillis >= MIN_INTERVAL_MILLIS) intervalMillis else DEFAULT_INTERVAL_MILLIS
    }
}
