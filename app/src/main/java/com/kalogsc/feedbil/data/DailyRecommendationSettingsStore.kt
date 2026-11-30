package com.kalogsc.feedbil.data

import android.content.Context

/** Persisted opt-in for the daily recommendation feature (D3). */
interface DailyRecommendationSettingsStore {
    fun isEnabled(): Boolean
    fun setEnabled(enabled: Boolean)
    fun shouldShowNotificationRationale(): Boolean
    fun markNotificationRationaleShown()
    fun isPermissionDenied(): Boolean
    fun markPermissionDenied(denied: Boolean)
}

class DailyRecommendationSettingsPreferences(context: Context) :
    DailyRecommendationSettingsStore {

    private val preferences = context.applicationContext
        .getSharedPreferences("feedbil_settings", Context.MODE_PRIVATE)

    override fun isEnabled(): Boolean = preferences.getBoolean(KEY_ENABLED, false)

    override fun setEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    override fun shouldShowNotificationRationale(): Boolean =
        !preferences.getBoolean(KEY_RATIONALE_SHOWN, false)

    override fun markNotificationRationaleShown() {
        preferences.edit().putBoolean(KEY_RATIONALE_SHOWN, true).apply()
    }

    override fun isPermissionDenied(): Boolean = preferences.getBoolean(KEY_DENIED, false)

    override fun markPermissionDenied(denied: Boolean) {
        preferences.edit().putBoolean(KEY_DENIED, denied).apply()
    }

    private companion object {
        const val KEY_ENABLED = "daily_recommendation_enabled"
        const val KEY_RATIONALE_SHOWN = "daily_recommendation_rationale_shown"
        const val KEY_DENIED = "daily_recommendation_permission_denied"
    }
}
