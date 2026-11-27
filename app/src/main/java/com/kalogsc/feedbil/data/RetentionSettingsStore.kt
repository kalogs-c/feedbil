package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.domain.RetentionSettings

/**
 * Storage for the global retention defaults. `ArticleRepository` reads the
 * current value at prune time, so a saved change takes effect on the next
 * refresh or startup without notifying any other layer.
 */
interface RetentionSettingsStore {
    fun load(): RetentionSettings
    fun save(settings: RetentionSettings)
}
