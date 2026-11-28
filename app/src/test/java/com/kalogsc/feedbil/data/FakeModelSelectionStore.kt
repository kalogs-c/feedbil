package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.domain.model.ModelSelection

/** In-memory selection store for manager and ViewModel tests. */
internal class FakeModelSelectionStore(
    initial: ModelSelection = ModelSelection.Gemma,
) : ModelSelectionStore {

    private var selection: ModelSelection = initial
    var saveCount = 0

    override fun load(): ModelSelection = selection

    override fun loadCustom(): ModelSelection.Custom? = selection as? ModelSelection.Custom

    override fun save(selection: ModelSelection) {
        this.selection = selection
        saveCount++
    }
}
