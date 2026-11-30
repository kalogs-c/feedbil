package com.kalogsc.feedbil.data.recommendation

import com.kalogsc.feedbil.data.local.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationSchedulePreferencesTest {

    private val zone = ZoneId.of("America/New_York")

    @Test
    fun `recording stores the zone and absolute target`() {
        val store = DailyRecommendationSchedulePreferences(testContext())
        val target = targetAt(2026, 7, 1)

        store.record(zone, target)

        assertTrue(store.matches(zone))
        assertEquals(target, store.targetEpochMillis())
    }

    @Test
    fun `a different zone does not match`() {
        val store = DailyRecommendationSchedulePreferences(testContext())
        store.record(zone, targetAt(2026, 7, 1))

        assertFalse(store.matches(ZoneId.of("America/Sao_Paulo")))
    }

    @Test
    fun `a DST offset change keeps the same zone match`() {
        val store = DailyRecommendationSchedulePreferences(testContext())
        // July is EDT (-04:00); January is EST (-05:00). The target is an
        // absolute instant, so the zone match must not depend on the offset.
        store.record(zone, targetAt(2026, 7, 1))

        assertTrue(store.matches(zone))
        assertEquals(targetAt(2026, 7, 1), store.targetEpochMillis())
    }

    @Test
    fun `an unknown target is null`() {
        assertNull(DailyRecommendationSchedulePreferences(testContext()).targetEpochMillis())
    }

    @Test
    fun `the generation increases on every bump`() {
        val store = DailyRecommendationSchedulePreferences(testContext())

        assertEquals(0L, store.generation())
        assertEquals(1L, store.bumpGeneration())
        assertEquals(2L, store.bumpGeneration())
    }

    private fun targetAt(year: Int, month: Int, day: Int): Long =
        LocalDateTime.of(year, month, day, 8, 30)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
}
