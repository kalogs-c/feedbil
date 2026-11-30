package com.kalogsc.feedbil.data.recommendation

import android.content.Context
import java.time.Instant
import java.time.ZoneId

/**
 * Remembers the local zone and UTC offset used when the pending chain was
 * enqueued. WorkManager delays are elapsed-time based, so a timezone change or
 * a DST transition needs a fresh request at the correct local hour (D9).
 *
 * The generation changes whenever a chain is replaced. A worker that was
 * cancelled by that replacement must not append its successor to the new chain.
 */
interface DailyRecommendationScheduleStore {
    fun record(zoneId: ZoneId, epochMillis: Long)
    fun matches(zoneId: ZoneId, epochMillis: Long): Boolean
    fun generation(): Long
    fun bumpGeneration(): Long
}

class DailyRecommendationSchedulePreferences(context: Context) :
    DailyRecommendationScheduleStore {

    private val preferences = context.applicationContext
        .getSharedPreferences("feedbil_settings", Context.MODE_PRIVATE)

    override fun record(zoneId: ZoneId, epochMillis: Long) {
        preferences.edit()
            .putString(KEY_ZONE, zoneId.id)
            .putInt(KEY_OFFSET, offsetAt(zoneId, epochMillis))
            .apply()
    }

    override fun matches(zoneId: ZoneId, epochMillis: Long): Boolean {
        val zone = preferences.getString(KEY_ZONE, null) ?: return false
        val offset = preferences.getInt(KEY_OFFSET, NO_OFFSET)
        return zone == zoneId.id && offset == offsetAt(zoneId, epochMillis)
    }

    override fun generation(): Long = preferences.getLong(KEY_GENERATION, 0L)

    override fun bumpGeneration(): Long {
        val next = generation() + 1L
        preferences.edit().putLong(KEY_GENERATION, next).apply()
        return next
    }

    private fun offsetAt(zoneId: ZoneId, epochMillis: Long): Int =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).offset.totalSeconds

    private companion object {
        const val KEY_ZONE = "daily_recommendation_schedule_zone"
        const val KEY_OFFSET = "daily_recommendation_schedule_offset"
        const val KEY_GENERATION = "daily_recommendation_generation"
        const val NO_OFFSET = Int.MIN_VALUE
    }
}
