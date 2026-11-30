package com.kalogsc.feedbil.domain.recommendation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class NextRunCalculatorTest {

    private val utc = ZoneOffset.UTC

    @Test
    fun `before 08h30 targets the same day`() {
        assertEquals(90 * MINUTE, delayAt("2026-11-29T07:00"))
    }

    @Test
    fun `midnight targets 08h30 the same day`() {
        assertEquals(8 * HOUR + 30 * MINUTE, delayAt("2026-11-29T00:00"))
    }

    @Test
    fun `after 08h30 targets the next day`() {
        assertEquals(23 * HOUR + 30 * MINUTE, delayAt("2026-11-29T09:00"))
    }

    @Test
    fun `exactly 08h30 targets the next day`() {
        assertEquals(24 * HOUR, delayAt("2026-11-29T08:30"))
    }

    @Test
    fun `a retry before the cut-off is scheduled later the same day`() {
        val now = instant("2026-11-29T08:30")

        val delay = NextRunCalculator.millisUntilNextRun(now, utc, retryable = true)

        assertEquals(30 * MINUTE, delay)
    }

    @Test
    fun `a retry that would cross the cut-off is deferred to the next 08h30`() {
        val now = instant("2026-11-29T10:45")

        val delay = NextRunCalculator.millisUntilNextRun(now, utc, retryable = true)

        assertEquals(21 * HOUR + 45 * MINUTE, delay)
    }

    @Test
    fun `a retry landing exactly at the cut-off is deferred`() {
        val now = instant("2026-11-29T10:30")

        val delay = NextRunCalculator.millisUntilNextRun(now, utc, retryable = true)

        assertEquals(22 * HOUR, delay)
    }

    @Test
    fun `a retry after the cut-off is deferred`() {
        val now = instant("2026-11-29T11:30")

        val delay = NextRunCalculator.millisUntilNextRun(now, utc, retryable = true)

        assertEquals(21 * HOUR, delay)
    }

    @Test
    fun `a terminal outcome still targets the next 08h30`() {
        assertEquals(90 * MINUTE, delayAt("2026-11-29T07:00", retryable = false))
    }

    @Test
    fun `the same instant uses the device timezone`() {
        val now = instant("2026-11-29T07:00")
        val saoPaulo = ZoneId.of("America/Sao_Paulo")

        // 07:00 UTC is 04:00 in São Paulo, so 08h30 local is 4h30 away.
        assertEquals(4 * HOUR + 30 * MINUTE, NextRunCalculator.millisUntilNextRun(now, saoPaulo))
        assertEquals(90 * MINUTE, NextRunCalculator.millisUntilNextRun(now, utc))
    }

    @Test
    fun `a spring-forward gap moves the scheduled time forward`() {
        val zone = ZoneId.of("America/New_York")
        // On 2026-03-08 clocks jump 02:00 -> 03:00; 02:30 does not exist.
        val now = LocalDateTime.of(2026, 3, 8, 6, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val delay = NextRunCalculator.millisUntilNextRun(
            nowEpochMillis = now,
            zoneId = zone,
            scheduleHour = 2,
            scheduleMinute = 30,
        )

        // 02:30 resolves to 03:30 EDT = 07:30 UTC.
        assertEquals(90 * MINUTE, delay)
    }

    @Test
    fun `a fall-back overlap uses the earlier occurrence`() {
        val zone = ZoneId.of("America/New_York")
        // On 2026-11-01 clocks go 02:00 -> 01:00; 01:30 happens twice.
        val now = LocalDateTime.of(2026, 11, 1, 5, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val delay = NextRunCalculator.millisUntilNextRun(
            nowEpochMillis = now,
            zoneId = zone,
            scheduleHour = 1,
            scheduleMinute = 30,
        )

        // The first 01:30 is EDT = 05:30 UTC; the second would be 06:30 UTC.
        assertEquals(30 * MINUTE, delay)
    }

    @Test
    fun `invalid configuration is rejected`() {
        val now = instant("2026-11-29T07:00")
        assertThrows(IllegalArgumentException::class.java) {
            NextRunCalculator.millisUntilNextRun(now, utc, scheduleHour = 24)
        }
        assertThrows(IllegalArgumentException::class.java) {
            NextRunCalculator.millisUntilNextRun(now, utc, retryDelayMillis = 0L)
        }
    }

    private fun delayAt(localTime: String, retryable: Boolean = false): Long =
        NextRunCalculator.millisUntilNextRun(instant(localTime), utc, retryable = retryable)

    private fun instant(localTime: String): Long =
        LocalDateTime.parse(localTime).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
    }
}
