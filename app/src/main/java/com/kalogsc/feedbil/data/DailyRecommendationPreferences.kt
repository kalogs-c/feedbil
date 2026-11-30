package com.kalogsc.feedbil.data

import android.content.Context
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationDayStore
import com.kalogsc.feedbil.domain.recommendation.DailyRunState

/** Stores the local-day progress of the daily run in the existing settings file. */
class DailyRecommendationPreferences(context: Context) : DailyRecommendationDayStore {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun stateFor(localDate: String): DailyRunState {
        if (preferences.getString(KEY_DATE, null) != localDate) return DailyRunState.NONE
        val stored = preferences.getString(KEY_STATE, null) ?: return DailyRunState.NONE
        return runCatching { DailyRunState.valueOf(stored) }
            .getOrDefault(DailyRunState.NONE)
    }

    override fun mark(localDate: String, state: DailyRunState) {
        preferences.edit().apply {
            putString(KEY_DATE, localDate)
            putString(KEY_STATE, state.name)
            // All day states must survive a quick process death.
            commit()
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "feedbil_settings"
        const val KEY_DATE = "daily_recommendation_date"
        const val KEY_STATE = "daily_recommendation_state"
    }
}
