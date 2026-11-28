package com.kalogsc.feedbil.ui.settings

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.data.FakeRetentionSettingsStore
import com.kalogsc.feedbil.domain.RetentionSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RetentionSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `current settings are loaded from the store`() = runBlocking {
        val stored = RetentionSettings(maxAgeDays = 30, maxArticlesPerFeed = 25)

        val viewModel = RetentionSettingsViewModel(FakeRetentionSettingsStore(stored))

        assertEquals(stored, viewModel.uiState.first().retention)
    }

    @Test
    fun `changing the age limit saves it and posts one event`() = runBlocking {
        val store = FakeRetentionSettingsStore()
        val viewModel = RetentionSettingsViewModel(store)
        val posted = mutableListOf<RetentionEvent>()
        // Subscribe before saving: one-shot events are dropped for late collectors.
        val collector = launch(Dispatchers.Unconfined) {
            viewModel.events.take(1).toList(posted)
        }

        viewModel.setMaxAgeDays(60)
        collector.join()

        assertEquals(RetentionSettings(maxAgeDays = 60, maxArticlesPerFeed = 100), store.load())
        assertEquals(listOf(RetentionEvent.RetentionSaved), posted)
        assertEquals(1, store.saveCount)
    }

    @Test
    fun `changing the article limit keeps the age limit`() = runBlocking {
        val store = FakeRetentionSettingsStore(RetentionSettings(maxAgeDays = 14, maxArticlesPerFeed = 100))
        val viewModel = RetentionSettingsViewModel(store)

        viewModel.setMaxArticlesPerFeed(500)

        assertEquals(RetentionSettings(maxAgeDays = 14, maxArticlesPerFeed = 500), store.load())
    }

    @Test
    fun `a limit can be disabled independently`() = runBlocking {
        val store = FakeRetentionSettingsStore()
        val viewModel = RetentionSettingsViewModel(store)

        viewModel.setMaxAgeDays(null)

        assertEquals(RetentionSettings(maxAgeDays = null, maxArticlesPerFeed = 100), store.load())
    }
}
