package com.kalogsc.feedbil.data

import android.content.Context
import com.kalogsc.feedbil.domain.BackgroundSyncSettings

/** Shares the settings file used by retention and model preferences. */
class BackgroundSyncPreferences(context: Context) : BackgroundSyncSettingsStore {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun load(): BackgroundSyncSettings = BackgroundSyncSettings(
        enabled = preferences.getBoolean(KEY_ENABLED, false),
        intervalMillis = BackgroundSyncSettings.sanitizeInterval(
            preferences.getLong(KEY_INTERVAL_MILLIS, BackgroundSyncSettings.DEFAULT_INTERVAL_MILLIS),
        ),
        notify = preferences.getBoolean(KEY_NOTIFY, false),
    )

    override fun save(settings: BackgroundSyncSettings) {
        preferences.edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putLong(KEY_INTERVAL_MILLIS, settings.intervalMillis)
            .putBoolean(KEY_NOTIFY, settings.notify)
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "feedbil_settings"
        const val KEY_ENABLED = "background_sync_enabled"
        const val KEY_INTERVAL_MILLIS = "background_sync_interval_millis"
        const val KEY_NOTIFY = "background_sync_notify"
    }
}
