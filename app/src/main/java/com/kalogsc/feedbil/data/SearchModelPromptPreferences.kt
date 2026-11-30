package com.kalogsc.feedbil.data

import android.content.Context

/** Remembers that the one-time semantic-search model offer was dismissed. */
interface SearchModelPromptStore {
    fun isDismissed(): Boolean
    fun markDismissed()
}

class SearchModelPromptPreferences(context: Context) : SearchModelPromptStore {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun isDismissed(): Boolean = preferences.getBoolean(KEY_DISMISSED, false)

    override fun markDismissed() {
        preferences.edit().putBoolean(KEY_DISMISSED, true).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "feedbil_settings"
        const val KEY_DISMISSED = "search_model_prompt_dismissed"
    }
}
