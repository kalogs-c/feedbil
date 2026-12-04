package com.kalogsc.feedbil.domain.recommendation

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.min

/**
 * Pure rules for the daily recommendation schedule list.
 *
 * Every configured time repeats daily. Each occurrence gets its own work item,
 * so one late slot cannot swallow another. Retries are aligned to the slot's
 * 30-minute grid and stop at 2h30 or 30 minutes before the next configured
 * slot, whichever comes first.
 *
 * Local times are resolved with the zone rules: a spring-forward gap moves
 * forward by the gap (as `ZonedDateTime.of` does), and a fall-back overlap uses
 * the earlier occurrence. Callers dedupe equal instants.
 */
object DailySchedulePolicy {

    val DEFAULT_SCHEDULES: List<LocalTime> = listOf(LocalTime.of(8, 30))

    const val MAX_SCHEDULES = 10
    const val MIN_GAP_MINUTES = 30

    const val RETRY_INTERVAL_MILLIS = 30 * 60 * 1_000L
    const val RETRY_WINDOW_MILLIS = 150 * 60 * 1_000L
    const val NEXT_SLOT_BUFFER_MILLIS = 30 * 60 * 1_000L

    private const val MINUTES_PER_DAY = 24 * 60

    /** Truncates to whole minutes, removes duplicates and sorts ascending. */
    fun normalize(schedules: List<LocalTime>): List<LocalTime> =
        schedules
            .map { it.truncatedTo(ChronoUnit.MINUTES) }
            .distinct()
            .sorted()

    /**
     * Applies the read normalization, the 30-minute separation rule and the
     * hard safety cap. An empty or corrupt input falls back to the single
     * default schedule.
     */
    fun normalizeForStorage(schedules: List<LocalTime>): List<LocalTime> {
        val normalized = normalize(schedules)
        if (normalized.isEmpty()) return DEFAULT_SCHEDULES

        val spaced = mutableListOf(normalized.first())
        for (time in normalized.drop(1)) {
            if (circularMinutesBetween(spaced.last(), time) >= MIN_GAP_MINUTES) {
                spaced += time
            }
        }
        // The last and first entries are adjacent across midnight.
        if (spaced.size > 1 &&
            circularMinutesBetween(spaced.last(), spaced.first()) < MIN_GAP_MINUTES
        ) {
            spaced.removeAt(spaced.lastIndex)
        }
        return spaced.take(MAX_SCHEDULES)
    }

    enum class AddError {
        DUPLICATE,
        TOO_CLOSE,
        LIMIT_REACHED,
    }

    /**
     * Checks whether [candidate] may be added to [existing]. The gap is
     * circular, so 23:50 and 00:10 count as 20 minutes apart.
     */
    fun addError(existing: List<LocalTime>, candidate: LocalTime): AddError? {
        val normalizedExisting = normalize(existing)
        val normalizedCandidate = candidate.truncatedTo(ChronoUnit.MINUTES)
        if (normalizedCandidate in normalizedExisting) return AddError.DUPLICATE
        if (normalizedExisting.size >= MAX_SCHEDULES) return AddError.LIMIT_REACHED
        if (normalizedExisting.any { circularMinutesBetween(it, normalizedCandidate) < MIN_GAP_MINUTES }) {
            return AddError.TOO_CLOSE
        }
        return null
    }

    fun circularMinutesBetween(first: LocalTime, second: LocalTime): Int {
        val difference = abs(slotMinutes(first) - slotMinutes(second))
        return min(difference, MINUTES_PER_DAY - difference)
    }

    fun slotMinutes(time: LocalTime): Int = time.hour * 60 + time.minute

    /**
     * The next occurrence of [time] strictly after [nowEpochMillis]. A slot
     * exactly at `now` targets the next local day.
     */
    fun nextOccurrence(time: LocalTime, nowEpochMillis: Long, zoneId: ZoneId): Long {
        val slot = time.truncatedTo(ChronoUnit.MINUTES)
        val now = Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId)
        val today = scheduledAt(now.toLocalDate(), slot, zoneId)
        return if (today > nowEpochMillis) {
            today
        } else {
            scheduledAt(now.toLocalDate().plusDays(1), slot, zoneId)
        }
    }

    /**
     * The first configured occurrence strictly after [slotTarget], chosen by
     * instant. Using instants instead of local-time order keeps the windows
     * disjoint when a spring-forward gap reorders two slots.
     */
    fun nextSlotAfter(
        slotTargetEpochMillis: Long,
        schedules: List<LocalTime>,
        zoneId: ZoneId,
    ): Long {
        val date = Instant.ofEpochMilli(slotTargetEpochMillis).atZone(zoneId).toLocalDate()
        val normalized = normalize(schedules)
        if (normalized.isEmpty()) {
            return scheduledAt(date.plusDays(1), DEFAULT_SCHEDULES.first(), zoneId)
        }

        var next = Long.MAX_VALUE
        for (dayOffset in 0L..1L) {
            for (time in normalized) {
                val occurrence = scheduledAt(date.plusDays(dayOffset), time, zoneId)
                if (occurrence > slotTargetEpochMillis && occurrence < next) {
                    next = occurrence
                }
            }
        }
        return if (next == Long.MAX_VALUE) {
            scheduledAt(date.plusDays(1), normalized.first(), zoneId)
        } else {
            next
        }
    }

    /** Retries end at 2h30 or 30 minutes before the next slot, whichever is first. */
    fun retryDeadline(slotTargetEpochMillis: Long, nextSlotEpochMillis: Long): Long = minOf(
        slotTargetEpochMillis + RETRY_WINDOW_MILLIS,
        nextSlotEpochMillis - NEXT_SLOT_BUFFER_MILLIS,
    )

    /**
     * The first 30-minute grid point after [nowEpochMillis] that is still
     * inside the retry deadline, or null when the window is exhausted.
     */
    fun nextRetryPoint(
        slotTargetEpochMillis: Long,
        retryDeadlineEpochMillis: Long,
        nowEpochMillis: Long,
    ): Long? {
        if (retryDeadlineEpochMillis <= slotTargetEpochMillis) return null
        val elapsed = nowEpochMillis - slotTargetEpochMillis
        if (elapsed < 0L) return null
        val points = elapsed / RETRY_INTERVAL_MILLIS + 1
        val point = slotTargetEpochMillis + points * RETRY_INTERVAL_MILLIS
        return point.takeIf { it <= retryDeadlineEpochMillis }
    }

    fun isValidSlotMinutes(slotMinutes: Int): Boolean = slotMinutes in 0 until MINUTES_PER_DAY

    fun localTimeOf(slotMinutes: Int): LocalTime =
        LocalTime.of(slotMinutes / 60, slotMinutes % 60)

    private fun scheduledAt(
        date: java.time.LocalDate,
        time: LocalTime,
        zoneId: ZoneId,
    ): Long = ZonedDateTime.of(date, time, zoneId).toInstant().toEpochMilli()
}
