package com.kalogsc.feedbil.data

import android.content.Context
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationSettingsPreferencesTest {

    @Test
    fun `the feature is off with no rationale or denial by default`() {
        val store = DailyRecommendationSettingsPreferences(testContext())

        assertFalse(store.isEnabled())
        assertTrue(store.shouldShowNotificationRationale())
        assertFalse(store.isPermissionDenied())
        assertEquals(DailySchedulePolicy.DEFAULT_SCHEDULES, store.schedules())
        assertNull(store.lastSyncedZoneId())
    }

    @Test
    fun `enablement and rationale survive a new store instance`() {
        val store = DailyRecommendationSettingsPreferences(testContext())
        store.setEnabled(true)
        store.markNotificationRationaleShown()

        val reloaded = DailyRecommendationSettingsPreferences(testContext())
        assertTrue(reloaded.isEnabled())
        assertFalse(reloaded.shouldShowNotificationRationale())
    }

    @Test
    fun `a denial is persisted until the user enables the permission manually`() {
        val store = DailyRecommendationSettingsPreferences(testContext())
        store.markPermissionDenied(true)

        assertTrue(DailyRecommendationSettingsPreferences(testContext()).isPermissionDenied())

        store.markPermissionDenied(false)
        assertFalse(store.isPermissionDenied())
    }

    @Test
    fun `schedules are normalized, deduped and sorted`() {
        val store = DailyRecommendationSettingsPreferences(testContext())

        store.setSchedules(
            listOf(
                LocalTime.of(20, 0),
                LocalTime.of(8, 30, 45),
                LocalTime.of(8, 30),
                LocalTime.of(12, 0),
            ),
        )

        assertEquals(
            listOf(LocalTime.of(8, 30), LocalTime.of(12, 0), LocalTime.of(20, 0)),
            DailyRecommendationSettingsPreferences(testContext()).schedules(),
        )
    }

    @Test
    fun `an empty list falls back to the default schedule`() {
        val store = DailyRecommendationSettingsPreferences(testContext())

        store.setSchedules(emptyList())

        assertEquals(DailySchedulePolicy.DEFAULT_SCHEDULES, store.schedules())
    }

    @Test
    fun `malformed entries are dropped and valid ones survive`() {
        rawPreferences(testContext()).edit()
            .putString(
                "daily_recommendation_schedules",
                "08:30, not-a-time, 12:00, 25:00, 08:30, 20:00:15",
            )
            .commit()

        assertEquals(
            listOf(LocalTime.of(8, 30), LocalTime.of(12, 0), LocalTime.of(20, 0)),
            DailyRecommendationSettingsPreferences(testContext()).schedules(),
        )
    }

    @Test
    fun `an absent, empty or fully corrupt value falls back to 08h30`() {
        val context = testContext()
        val store = DailyRecommendationSettingsPreferences(context)

        rawPreferences(context).edit()
            .putString("daily_recommendation_schedules", "")
            .commit()
        assertEquals(DailySchedulePolicy.DEFAULT_SCHEDULES, store.schedules())

        rawPreferences(context).edit()
            .putString("daily_recommendation_schedules", "nope,also-nope")
            .commit()
        assertEquals(DailySchedulePolicy.DEFAULT_SCHEDULES, store.schedules())
    }

    @Test
    fun `times closer than thirty minutes are dropped on read`() {
        rawPreferences(testContext()).edit()
            .putString("daily_recommendation_schedules", "08:30,08:45,12:00")
            .commit()

        assertEquals(
            listOf(LocalTime.of(8, 30), LocalTime.of(12, 0)),
            DailyRecommendationSettingsPreferences(testContext()).schedules(),
        )
    }

    @Test
    fun `the stored list is capped at ten schedules`() {
        val store = DailyRecommendationSettingsPreferences(testContext())

        store.setSchedules((0 until 12).map { LocalTime.of(it, 0) })

        assertEquals(10, store.schedules().size)
        assertEquals(LocalTime.of(0, 0), store.schedules().first())
        assertEquals(LocalTime.of(9, 0), store.schedules().last())
    }

    @Test
    fun `the last synced zone id survives a new instance`() {
        val store = DailyRecommendationSettingsPreferences(testContext())

        store.recordSyncedZoneId("America/Sao_Paulo")

        assertEquals(
            "America/Sao_Paulo",
            DailyRecommendationSettingsPreferences(testContext()).lastSyncedZoneId(),
        )
    }

    private fun rawPreferences(context: Context) =
        context.getSharedPreferences("feedbil_settings", Context.MODE_PRIVATE)
}
