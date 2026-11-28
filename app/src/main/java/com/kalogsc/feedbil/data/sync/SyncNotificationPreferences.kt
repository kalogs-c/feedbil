package com.kalogsc.feedbil.data.sync

import android.content.Context

/** One-time rationale for the sync notification permission, separate from downloads. */
interface SyncNotificationPreferenceStore {
    fun shouldShowNotificationRationale(): Boolean
    fun markNotificationRationaleShown()
}

class SyncNotificationPreferences(context: Context) : SyncNotificationPreferenceStore {

    private val preferences = context.applicationContext
        .getSharedPreferences("feedbil_settings", Context.MODE_PRIVATE)

    override fun shouldShowNotificationRationale(): Boolean =
        preferences.getBoolean(KEY_RATIONALE_SHOWN, false).not()

    override fun markNotificationRationaleShown() {
        preferences.edit().putBoolean(KEY_RATIONALE_SHOWN, true).apply()
    }

    private companion object {
        const val KEY_RATIONALE_SHOWN = "sync_notification_rationale_shown"
    }
}
