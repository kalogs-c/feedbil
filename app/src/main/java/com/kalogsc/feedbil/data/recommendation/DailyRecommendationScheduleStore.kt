package com.kalogsc.feedbil.data.recommendation

import android.content.Context
import java.time.ZoneId

/**
 * Remembers the local zone and absolute target of the pending chain.
 *
 * The target is computed with the zone's rules at scheduling time, so a later
 * DST offset change does not invalidate it; only a different zone id does. App
 * start may replace the chain when the zone changed, but it must never replace
 * a request that is already due or running: that would cancel today's run.
 * The generation changes whenever a chain is replaced. A worker that was
 * cancelled by that replacement must not append its successor to the new chain.
 */
interface DailyRecommendationScheduleStore {
    fun record(zoneId: ZoneId, targetEpochMillis: Long)
    fun matches(zoneId: ZoneId): Boolean
    fun targetEpochMillis(): Long?
    fun generation(): Long
    fun bumpGeneration(): Long
}

class DailyRecommendationSchedulePreferences(context: Context) :
    DailyRecommendationScheduleStore {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun record(zoneId: ZoneId, targetEpochMillis: Long) {
        preferences.edit()
            .putString(KEY_ZONE, zoneId.id)
            .putLong(KEY_TARGET, targetEpochMillis)
            .apply()
    }

    override fun matches(zoneId: ZoneId): Boolean =
        preferences.getString(KEY_ZONE, null) == zoneId.id

    override fun targetEpochMillis(): Long? =
        if (preferences.contains(KEY_TARGET)) preferences.getLong(KEY_TARGET, 0L) else null

    override fun generation(): Long = preferences.getLong(KEY_GENERATION, 0L)

    override fun bumpGeneration(): Long {
        val next = generation() + 1L
        preferences.edit().putLong(KEY_GENERATION, next).apply()
        return next
    }

    private companion object {
        const val PREFERENCES_NAME = "feedbil_settings"
        const val KEY_ZONE = "daily_recommendation_schedule_zone"
        const val KEY_TARGET = "daily_recommendation_schedule_target"
        const val KEY_GENERATION = "daily_recommendation_generation"
    }
}
