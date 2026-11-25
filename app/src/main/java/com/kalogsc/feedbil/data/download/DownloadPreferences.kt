package com.kalogsc.feedbil.data.download

import android.content.Context

/** One-time explanation before the notification permission is requested. */
interface DownloadPreferenceStore {
    fun shouldShowNotificationRationale(): Boolean
    fun markNotificationRationaleShown()
}

class DownloadPreferences(context: Context) : DownloadPreferenceStore {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun shouldShowNotificationRationale(): Boolean =
        preferences.getBoolean(KEY_RATIONALE_SHOWN, false).not()

    override fun markNotificationRationaleShown() {
        preferences.edit().putBoolean(KEY_RATIONALE_SHOWN, true).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "feedbil_downloads"
        const val KEY_RATIONALE_SHOWN = "notification_rationale_shown"
    }
}
