package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.domain.BackgroundSyncSettings

/** Persistence seam for the background-sync settings screen. */
interface BackgroundSyncSettingsStore {
    fun load(): BackgroundSyncSettings
    fun save(settings: BackgroundSyncSettings)
}
