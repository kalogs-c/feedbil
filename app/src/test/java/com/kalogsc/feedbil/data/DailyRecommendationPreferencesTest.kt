package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.recommendation.DailyRunState
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationPreferencesTest {

    @Test
    fun `an unknown stored state is treated as no attempt`() {
        val context = testContext()
        context.getSharedPreferences("feedbil_settings", 0).edit()
            .putString("daily_recommendation_date", "2026-12-02")
            .putString("daily_recommendation_state", "NOT_A_STATE")
            .commit()

        assertEquals(
            DailyRunState.NONE,
            DailyRecommendationPreferences(context).stateFor("2026-12-02"),
        )
    }

    @Test
    fun `progress survives a new store instance but is scoped to one local day`() {
        val store = DailyRecommendationPreferences(testContext())
        val date = "2026-11-30"

        assertEquals(DailyRunState.NONE, store.stateFor(date))
        store.mark(date, DailyRunState.RETRYABLE)
        assertEquals(DailyRunState.RETRYABLE, DailyRecommendationPreferences(testContext()).stateFor(date))
        assertEquals(DailyRunState.NONE, store.stateFor("2026-12-01"))

        store.mark(date, DailyRunState.DONE)
        assertEquals(DailyRunState.DONE, DailyRecommendationPreferences(testContext()).stateFor(date))
    }
}
