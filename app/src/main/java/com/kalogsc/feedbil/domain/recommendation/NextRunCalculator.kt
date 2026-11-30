package com.kalogsc.feedbil.domain.recommendation

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Pure calculation of the delay to the next daily-recommendation attempt.
 *
 * The normal target is the next local 08:30: later today if that instant is
 * still ahead, otherwise tomorrow. A retryable outcome that happens before the
 * 11:00 cut-off gets a same-day retry instead, so D11's retry window actually
 * has a trigger; if that retry would land at or after the cut-off, tomorrow's
 * 08:30 is used rather than a pointless late run.
 *
 * `ZonedDateTime.of` resolves a non-existent local time (a spring-forward gap)
 * by moving forward by the gap, and an ambiguous local time (a fall-back
 * overlap) to its earlier occurrence. Both are intentional: the day runs once,
 * at a deterministic instant derived from local time.
 */
object NextRunCalculator {

    const val DEFAULT_SCHEDULE_HOUR = 8
    const val DEFAULT_SCHEDULE_MINUTE = 30
    const val DEFAULT_RETRY_CUTOFF_HOUR = 11
    const val DEFAULT_RETRY_DELAY_MILLIS = 30 * 60 * 1_000L

    fun millisUntilNextRun(
        nowEpochMillis: Long,
        zoneId: ZoneId,
        retryable: Boolean = false,
        scheduleHour: Int = DEFAULT_SCHEDULE_HOUR,
        scheduleMinute: Int = DEFAULT_SCHEDULE_MINUTE,
        retryCutoffHour: Int = DEFAULT_RETRY_CUTOFF_HOUR,
        retryDelayMillis: Long = DEFAULT_RETRY_DELAY_MILLIS,
    ): Long {
        require(scheduleHour in 0..23) { "scheduleHour must be between 0 and 23" }
        require(scheduleMinute in 0..59) { "scheduleMinute must be between 0 and 59" }
        require(retryCutoffHour in 1..23) { "retryCutoffHour must be between 1 and 23" }
        require(retryDelayMillis > 0L) { "retryDelayMillis must be positive" }

        val now = Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId)
        val localDate = now.toLocalDate()

        if (retryable && now.hour < retryCutoffHour) {
            val retryAt = nowEpochMillis + retryDelayMillis
            val cutoff = localDate
                .atTime(LocalTime.of(retryCutoffHour, 0))
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            if (retryAt < cutoff) return retryAt - nowEpochMillis
        }

        val today = scheduledAt(localDate, zoneId, scheduleHour, scheduleMinute)
        if (today > nowEpochMillis) return today - nowEpochMillis
        return scheduledAt(localDate.plusDays(1), zoneId, scheduleHour, scheduleMinute) -
            nowEpochMillis
    }

    private fun scheduledAt(
        date: LocalDate,
        zoneId: ZoneId,
        hour: Int,
        minute: Int,
    ): Long = date.atTime(LocalTime.of(hour, minute)).atZone(zoneId).toInstant().toEpochMilli()
}
