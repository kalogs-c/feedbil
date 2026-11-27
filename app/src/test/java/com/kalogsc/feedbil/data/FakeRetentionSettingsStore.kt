package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.domain.RetentionSettings

/** In-memory store so retention tests do not depend on Android preferences. */
class FakeRetentionSettingsStore(
    settings: RetentionSettings = RetentionSettings.DEFAULT,
) : RetentionSettingsStore {

    private var current = settings
    var saveCount: Int = 0
        private set

    override fun load(): RetentionSettings = current

    override fun save(settings: RetentionSettings) {
        current = settings
        saveCount++
    }
}
