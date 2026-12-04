package com.kalogsc.feedbil.data

import android.content.Context
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import java.time.LocalTime
import java.time.format.DateTimeParseException

/** Persisted opt-in and schedule list for the daily recommendation feature. */
interface DailyRecommendationSettingsStore {
    fun isEnabled(): Boolean
    fun setEnabled(enabled: Boolean)
    fun shouldShowNotificationRationale(): Boolean
    fun markNotificationRationaleShown()
    fun isPermissionDenied(): Boolean
    fun markPermissionDenied(denied: Boolean)

    /** Normalized, distinct and sorted schedules; never empty. */
    fun schedules(): List<LocalTime>
    fun setSchedules(schedules: List<LocalTime>)

    /** Last local zone id used to build the pending work items. */
    fun lastSyncedZoneId(): String?
    fun recordSyncedZoneId(zoneId: String)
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

    override fun schedules(): List<LocalTime> {
        val stored = preferences.getString(KEY_SCHEDULES, null)
            ?: return DailySchedulePolicy.DEFAULT_SCHEDULES
        val parsed = stored.split(',')
            .mapNotNull { entry -> parseSchedule(entry) }
        return DailySchedulePolicy.normalizeForStorage(parsed)
    }

    override fun setSchedules(schedules: List<LocalTime>) {
        val normalized = DailySchedulePolicy.normalizeForStorage(schedules)
        val csv = normalized.joinToString(",") { it.toString() }
        preferences.edit().putString(KEY_SCHEDULES, csv).apply()
    }

    override fun lastSyncedZoneId(): String? = preferences.getString(KEY_ZONE, null)

    override fun recordSyncedZoneId(zoneId: String) {
        // In-memory immediately; disk asynchronously so the settings page never
        // blocks the main thread. Losing this write only causes a harmless
        // re-sync via KEEP on the next launch.
        preferences.edit().putString(KEY_ZONE, zoneId).apply()
    }

    private fun parseSchedule(raw: String): LocalTime? =
        try {
            LocalTime.parse(raw.trim())
        } catch (error: DateTimeParseException) {
            null
        }

    private companion object {
        const val KEY_ENABLED = "daily_recommendation_enabled"
        const val KEY_RATIONALE_SHOWN = "daily_recommendation_rationale_shown"
        const val KEY_DENIED = "daily_recommendation_permission_denied"
        const val KEY_SCHEDULES = "daily_recommendation_schedules"
        const val KEY_ZONE = "daily_recommendation_schedule_zone"
    }
}
