package com.kalogsc.feedbil.data

import android.content.Context
import com.kalogsc.feedbil.domain.RetentionSettings

/** SharedPreferences-backed global retention defaults. */
class RetentionPreferences(context: Context) : RetentionSettingsStore {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun load(): RetentionSettings = RetentionSettings(
        maxAgeDays = readLimit(KEY_MAX_AGE_DAYS, RetentionSettings.DEFAULT.maxAgeDays),
        maxArticlesPerFeed = readLimit(KEY_MAX_ARTICLES, RetentionSettings.DEFAULT.maxArticlesPerFeed),
    )

    override fun save(settings: RetentionSettings) {
        preferences.edit()
            .putInt(KEY_MAX_AGE_DAYS, settings.maxAgeDays ?: DISABLED)
            .putInt(KEY_MAX_ARTICLES, settings.maxArticlesPerFeed ?: DISABLED)
            .apply()
    }

    /** A missing key keeps the product default; [DISABLED] means no limit. */
    private fun readLimit(key: String, default: Int?): Int? {
        val stored = preferences.all[key] as? Int ?: return default
        return when {
            stored == DISABLED -> null
            stored > 0 -> stored
            else -> default
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "feedbil_settings"
        const val KEY_MAX_AGE_DAYS = "retention_max_age_days"
        const val KEY_MAX_ARTICLES = "retention_max_articles_per_feed"
        const val DISABLED = -1
    }
}
