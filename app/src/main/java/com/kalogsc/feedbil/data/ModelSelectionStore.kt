package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.domain.model.ModelSelection

/** Persists the active model across restarts. */
interface ModelSelectionStore {
    fun load(): ModelSelection

    /** Last imported file, kept even while Gemma is active so it can be reused. */
    fun loadCustom(): ModelSelection.Custom? = null

    fun save(selection: ModelSelection)
}
