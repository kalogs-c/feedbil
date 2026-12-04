package com.kalogsc.feedbil.domain.recommendation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class DailySchedulePolicyTest {

    private val utc = ZoneOffset.UTC

    @Test
    fun `normalization truncates to minutes, dedupes and sorts`() {
        val input = listOf(
            LocalTime.of(20, 0),
            LocalTime.of(8, 30, 45),
            LocalTime.of(8, 30),
            LocalTime.of(12, 0, 59),
        )

        assertEquals(
            listOf(LocalTime.of(8, 30), LocalTime.of(12, 0), LocalTime.of(20, 0)),
            DailySchedulePolicy.normalize(input),
        )
    }

    @Test
    fun `storage normalization falls back to 08h30 and caps at ten`() {
        assertEquals(
            DailySchedulePolicy.DEFAULT_SCHEDULES,
            DailySchedulePolicy.normalizeForStorage(emptyList()),
        )

        val eleven = (0 until 11).map { LocalTime.of(it, 0) }
        assertEquals(10, DailySchedulePolicy.normalizeForStorage(eleven).size)
    }

    @Test
    fun `storage normalization drops times closer than thirty minutes`() {
        assertEquals(
            listOf(LocalTime.of(8, 30), LocalTime.of(12, 0)),
            DailySchedulePolicy.normalizeForStorage(
                listOf(LocalTime.of(8, 30), LocalTime.of(8, 45), LocalTime.of(12, 0)),
            ),
        )
    }

    @Test
    fun `storage normalization checks the midnight wrap`() {
        assertEquals(
            listOf(LocalTime.of(0, 10)),
            DailySchedulePolicy.normalizeForStorage(
                listOf(LocalTime.of(0, 10), LocalTime.of(23, 50)),
            ),
        )
    }

    @Test
    fun `a duplicate is rejected`() {
        assertEquals(
            DailySchedulePolicy.AddError.DUPLICATE,
            DailySchedulePolicy.addError(listOf(LocalTime.of(8, 30)), LocalTime.of(8, 30)),
        )
    }

    @Test
    fun `a time closer than thirty minutes is rejected`() {
        assertEquals(
            DailySchedulePolicy.AddError.TOO_CLOSE,
            DailySchedulePolicy.addError(listOf(LocalTime.of(8, 30)), LocalTime.of(8, 45)),
        )
        assertEquals(
            DailySchedulePolicy.AddError.TOO_CLOSE,
            DailySchedulePolicy.addError(listOf(LocalTime.of(8, 30)), LocalTime.of(8, 10)),
        )
    }

    @Test
    fun `the gap wraps around midnight`() {
        assertEquals(
            DailySchedulePolicy.AddError.TOO_CLOSE,
            DailySchedulePolicy.addError(listOf(LocalTime.of(23, 50)), LocalTime.of(0, 10)),
        )
    }

    @Test
    fun `a valid time needs thirty minutes on both sides`() {
        assertNull(
            DailySchedulePolicy.addError(listOf(LocalTime.of(8, 30)), LocalTime.of(9, 0)),
        )
        assertNull(
            DailySchedulePolicy.addError(listOf(LocalTime.of(8, 30)), LocalTime.of(8, 0)),
        )
    }

    @Test
    fun `a full list rejects another schedule`() {
        val ten = (0 until 10).map { LocalTime.of(it, 0) }

        assertEquals(
            DailySchedulePolicy.AddError.LIMIT_REACHED,
            DailySchedulePolicy.addError(ten, LocalTime.of(23, 0)),
        )
    }

    @Test
    fun `the next occurrence is later today or tomorrow`() {
        val slot = LocalTime.of(8, 30)

        assertEquals(
            instant("2026-11-29T08:30"),
            DailySchedulePolicy.nextOccurrence(slot, instant("2026-11-29T07:00"), utc),
        )
        assertEquals(
            instant("2026-11-30T08:30"),
            DailySchedulePolicy.nextOccurrence(slot, instant("2026-11-29T08:30"), utc),
        )
        assertEquals(
            instant("2026-11-30T08:30"),
            DailySchedulePolicy.nextOccurrence(slot, instant("2026-11-29T09:00"), utc),
        )
    }

    @Test
    fun `a spring-forward gap moves the occurrence forward`() {
        val zone = ZoneId.of("America/New_York")
        val now = LocalDateTime.of(2026, 3, 8, 6, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val occurrence = DailySchedulePolicy.nextOccurrence(LocalTime.of(2, 30), now, zone)

        // 02:30 does not exist; it resolves to 03:30 EDT = 07:30 UTC.
        assertEquals(LocalDateTime.of(2026, 3, 8, 7, 30).toInstant(ZoneOffset.UTC).toEpochMilli(), occurrence)
    }

    @Test
    fun `a fall-back overlap uses the earlier occurrence`() {
        val zone = ZoneId.of("America/New_York")
        val now = LocalDateTime.of(2026, 11, 1, 5, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val occurrence = DailySchedulePolicy.nextOccurrence(LocalTime.of(1, 30), now, zone)

        // The first 01:30 is EDT = 05:30 UTC.
        assertEquals(LocalDateTime.of(2026, 11, 1, 5, 30).toInstant(ZoneOffset.UTC).toEpochMilli(), occurrence)
    }

    @Test
    fun `the next configured slot is later the same day`() {
        val target = instant("2026-11-29T08:30")

        assertEquals(
            instant("2026-11-29T11:00"),
            DailySchedulePolicy.nextSlotAfter(
                slotTargetEpochMillis = target,
                schedules = listOf(LocalTime.of(8, 30), LocalTime.of(11, 0)),
                zoneId = utc,
            ),
        )
    }

    @Test
    fun `the next configured slot after the last one is tomorrow's first`() {
        val target = instant("2026-11-29T23:30")

        assertEquals(
            instant("2026-11-30T08:30"),
            DailySchedulePolicy.nextSlotAfter(
                slotTargetEpochMillis = target,
                schedules = listOf(LocalTime.of(23, 30), LocalTime.of(8, 30)),
                zoneId = utc,
            ),
        )
    }

    @Test
    fun `the next configured slot of a single schedule is tomorrow`() {
        assertEquals(
            instant("2026-11-30T08:30"),
            DailySchedulePolicy.nextSlotAfter(
                slotTargetEpochMillis = instant("2026-11-29T08:30"),
                schedules = listOf(LocalTime.of(8, 30)),
                zoneId = utc,
            ),
        )
    }

    @Test
    fun `a spring-forward inversion still bounds the slot window by instant`() {
        val zone = ZoneId.of("America/New_York")
        val threeOClock = LocalDateTime.of(2026, 3, 8, 7, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()

        // 03:00 EDT is 07:00 UTC. The 02:30 slot resolves forward to 03:30 EDT
        // (07:30 UTC), so it is the real next boundary even though it is
        // earlier in local-time order.
        assertEquals(
            LocalDateTime.of(2026, 3, 8, 7, 30)
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli(),
            DailySchedulePolicy.nextSlotAfter(
                slotTargetEpochMillis = threeOClock,
                schedules = listOf(LocalTime.of(2, 30), LocalTime.of(3, 0)),
                zoneId = zone,
            ),
        )

        // From the 02:30 slot (07:30 UTC), the next occurrence is tomorrow's
        // 02:30 (06:30 UTC), not today's already-past 03:00.
        assertEquals(
            LocalDateTime.of(2026, 3, 9, 6, 30)
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli(),
            DailySchedulePolicy.nextSlotAfter(
                slotTargetEpochMillis = LocalDateTime.of(2026, 3, 8, 7, 30)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli(),
                schedules = listOf(LocalTime.of(2, 30), LocalTime.of(3, 0)),
                zoneId = zone,
            ),
        )
    }

    @Test
    fun `the retry deadline is the earlier of 2h30 and thirty minutes before the next slot`() {
        val target = instant("2026-11-29T08:30")

        assertEquals(
            instant("2026-11-29T10:30"),
            DailySchedulePolicy.retryDeadline(target, instant("2026-11-29T11:00")),
        )
        assertEquals(
            instant("2026-11-29T09:30"),
            DailySchedulePolicy.retryDeadline(target, instant("2026-11-29T10:00")),
        )
    }

    @Test
    fun `retries align to the slot grid`() {
        val target = instant("2026-11-29T08:30")
        val deadline = instant("2026-11-29T10:30")

        assertEquals(
            instant("2026-11-29T09:00"),
            DailySchedulePolicy.nextRetryPoint(target, deadline, instant("2026-11-29T08:31")),
        )
        assertEquals(
            instant("2026-11-29T09:30"),
            DailySchedulePolicy.nextRetryPoint(target, deadline, instant("2026-11-29T09:00")),
        )
        assertEquals(
            instant("2026-11-29T10:30"),
            DailySchedulePolicy.nextRetryPoint(target, deadline, instant("2026-11-29T10:29")),
        )
    }

    @Test
    fun `a retry exactly at the deadline is still allowed and the next one is not`() {
        val target = instant("2026-11-29T08:30")
        val deadline = instant("2026-11-29T10:30")

        assertEquals(
            instant("2026-11-29T10:30"),
            DailySchedulePolicy.nextRetryPoint(target, deadline, instant("2026-11-29T10:00")),
        )
        assertNull(
            DailySchedulePolicy.nextRetryPoint(target, deadline, instant("2026-11-29T10:30")),
        )
    }

    @Test
    fun `a close next slot leaves no retry points`() {
        val target = instant("2026-11-29T08:30")
        val deadline = DailySchedulePolicy.retryDeadline(target, instant("2026-11-29T09:00"))

        assertEquals(target, deadline)
        assertNull(
            DailySchedulePolicy.nextRetryPoint(target, deadline, instant("2026-11-29T08:31")),
        )
    }

    @Test
    fun `a late-night slot can retry after midnight until 02h00`() {
        val target = instant("2026-11-29T23:30")
        val deadline = DailySchedulePolicy.retryDeadline(target, instant("2026-11-30T08:30"))

        assertEquals(instant("2026-11-30T02:00"), deadline)
        assertEquals(
            instant("2026-11-30T00:30"),
            DailySchedulePolicy.nextRetryPoint(target, deadline, instant("2026-11-30T00:10")),
        )
        assertEquals(
            instant("2026-11-30T02:00"),
            DailySchedulePolicy.nextRetryPoint(target, deadline, instant("2026-11-30T01:31")),
        )
        assertNull(
            DailySchedulePolicy.nextRetryPoint(target, deadline, instant("2026-11-30T02:00")),
        )
    }

    @Test
    fun `a clock before the slot target has no retry point`() {
        assertNull(
            DailySchedulePolicy.nextRetryPoint(
                slotTargetEpochMillis = instant("2026-11-29T08:30"),
                retryDeadlineEpochMillis = instant("2026-11-29T10:30"),
                nowEpochMillis = instant("2026-11-29T08:00"),
            ),
        )
    }

    @Test
    fun `slot minutes round-trip`() {
        assertEquals(8 * 60 + 30, DailySchedulePolicy.slotMinutes(LocalTime.of(8, 30)))
        assertEquals(LocalTime.of(8, 30), DailySchedulePolicy.localTimeOf(8 * 60 + 30))
        assertEquals(false, DailySchedulePolicy.isValidSlotMinutes(-1))
        assertEquals(false, DailySchedulePolicy.isValidSlotMinutes(24 * 60))
        assertEquals(true, DailySchedulePolicy.isValidSlotMinutes(0))
    }

    private fun instant(localDateTime: String): Long =
        LocalDateTime.parse(localDateTime).toInstant(ZoneOffset.UTC).toEpochMilli()
}
