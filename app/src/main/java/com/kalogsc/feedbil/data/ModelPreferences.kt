package com.kalogsc.feedbil.data

import android.content.Context
import com.kalogsc.feedbil.domain.model.ModelSelection

/** SharedPreferences-backed model selection, in the existing settings file. */
class ModelPreferences(context: Context) : ModelSelectionStore {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun load(): ModelSelection =
        if (preferences.getString(KEY_KIND, null) == KIND_CUSTOM) {
            loadCustom() ?: ModelSelection.Gemma
        } else {
            ModelSelection.Gemma
        }

    override fun loadCustom(): ModelSelection.Custom? {
        val name = preferences.getString(KEY_NAME, null)?.takeIf { it.isNotBlank() }
            ?: return null
        val bytes = preferences.getLong(KEY_BYTES, 0L).takeIf { it > 0 }
            ?: return null
        return ModelSelection.Custom(name, bytes)
    }

    override fun save(selection: ModelSelection) {
        preferences.edit().apply {
            putString(KEY_KIND, when (selection) {
                ModelSelection.Gemma -> KIND_GEMMA
                is ModelSelection.Custom -> KIND_CUSTOM
            })
            if (selection is ModelSelection.Custom) {
                putString(KEY_NAME, selection.name)
                putLong(KEY_BYTES, selection.bytes)
            }
            // Synchronous: a selection must never survive a quick process death
            // while the cached summaries it invalidates are already gone.
            commit()
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "feedbil_settings"
        const val KEY_KIND = "ai_model_kind"
        const val KEY_NAME = "ai_custom_model_name"
        const val KEY_BYTES = "ai_custom_model_bytes"
        const val KIND_GEMMA = "gemma"
        const val KIND_CUSTOM = "custom"
    }
}
