package com.kalogsc.feedbil.ui.settings

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.data.DailyRecommendationSettingsStore
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalTime

private class FakeDailyRecommendationSettingsStore(
    enabled: Boolean = false,
    private val showRationale: Boolean = true,
    denied: Boolean = false,
) : DailyRecommendationSettingsStore {
    var enabled = enabled
        private set
    var rationaleShown = false
        private set
    var denied = denied
        private set
    var downloadStarts = 0

    override fun isEnabled(): Boolean = enabled

    override fun setEnabled(value: Boolean) {
        enabled = value
    }

    override fun shouldShowNotificationRationale(): Boolean = !rationaleShown && showRationale

    override fun markNotificationRationaleShown() {
        rationaleShown = true
    }

    override fun isPermissionDenied(): Boolean = denied

    override fun markPermissionDenied(value: Boolean) {
        denied = value
    }

    override fun schedules(): List<LocalTime> = DailySchedulePolicy.DEFAULT_SCHEDULES

    override fun setSchedules(schedules: List<LocalTime>) = Unit

    override fun lastSyncedZoneId(): String? = null

    override fun recordSyncedZoneId(zoneId: String) = Unit
}

class DailyRecommendationSettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `the feature is off by default`() = runBlocking {
        val viewModel = viewModel()

        assertFalse(viewModel.uiState.first().enabled)
    }

    @Test
    fun `enabling with permission starts the embedding download`() = runBlocking {
        val store = FakeDailyRecommendationSettingsStore(showRationale = false)
        val viewModel = viewModel(store = store, permissionGranted = { true })

        viewModel.setEnabled(true)

        assertTrue(store.enabled)
        assertEquals(1, store.downloadStarts)
        assertFalse(viewModel.uiState.first().showNotificationRationale)
    }

    @Test
    fun `enabling schedules the daily work and disabling cancels it`() = runBlocking {
        val store = FakeDailyRecommendationSettingsStore(showRationale = false)
        var schedules = 0
        var cancellations = 0
        val viewModel = viewModel(
            store = store,
            permissionGranted = { true },
            schedule = { schedules++ },
            cancel = { cancellations++ },
        )

        viewModel.setEnabled(true)
        assertEquals(1, schedules)
        assertEquals(0, cancellations)

        viewModel.setEnabled(false)
        assertEquals(1, schedules)
        assertEquals(1, cancellations)
    }

    @Test
    fun `rationale is shown once before requesting permission`() = runBlocking {
        val store = FakeDailyRecommendationSettingsStore(showRationale = true)
        val viewModel = viewModel(store = store)

        viewModel.setEnabled(true)
        assertTrue(viewModel.uiState.first().showNotificationRationale)
        assertFalse(viewModel.uiState.first().requestNotificationPermission)
        assertFalse(store.enabled)

        viewModel.onRationaleAllowed()
        assertTrue(store.rationaleShown)
        assertFalse(viewModel.uiState.first().showNotificationRationale)
        assertTrue(viewModel.uiState.first().requestNotificationPermission)

        viewModel.onPermissionRequested()
        assertFalse(viewModel.uiState.first().requestNotificationPermission)

        viewModel.onPermissionResult(true)
        assertTrue(store.enabled)
        assertEquals(1, store.downloadStarts)
    }

    @Test
    fun `dismissing the rationale does not enable the feature`() = runBlocking {
        val store = FakeDailyRecommendationSettingsStore(showRationale = true)
        val viewModel = viewModel(store = store)

        viewModel.setEnabled(true)
        viewModel.onRationaleDismissed()
        viewModel.onPermissionResult(true)

        assertFalse(store.enabled)
        assertEquals(0, store.downloadStarts)
        assertTrue(store.rationaleShown)
    }

    @Test
    fun `a denial is remembered and never prompts again`() = runBlocking {
        val store = FakeDailyRecommendationSettingsStore(showRationale = true)
        var schedules = 0
        val viewModel = viewModel(store = store, schedule = { schedules++ })
        val events = mutableListOf<DailyRecommendationSettingsEvent>()
        val collector = launch(Dispatchers.Unconfined) {
            viewModel.events.take(1).toList(events)
        }

        viewModel.setEnabled(true)
        viewModel.onRationaleAllowed()
        viewModel.onPermissionResult(false)
        collector.join()

        assertFalse(store.enabled)
        assertTrue(store.denied)
        assertEquals(0, store.downloadStarts)
        assertEquals(0, schedules)
        assertEquals(
            listOf(DailyRecommendationSettingsEvent.PermissionDenied),
            events,
        )

        viewModel.setEnabled(true)
        assertFalse(viewModel.uiState.first().showNotificationRationale)
        assertFalse(viewModel.uiState.first().requestNotificationPermission)
        assertFalse(store.enabled)
    }

    @Test
    fun `a permission granted later in system settings can turn the feature on`() = runBlocking {
        val store = FakeDailyRecommendationSettingsStore(denied = true, showRationale = false)
        val viewModel = viewModel(store = store, permissionGranted = { true })

        viewModel.setEnabled(true)

        assertTrue(store.enabled)
        assertFalse(store.denied)
        assertEquals(1, store.downloadStarts)
    }

    @Test
    fun `the download rationale is shown even when permission is already granted`() = runBlocking {
        val store = FakeDailyRecommendationSettingsStore(showRationale = true)
        val viewModel = viewModel(store = store, permissionGranted = { true })

        viewModel.setEnabled(true)
        assertTrue(viewModel.uiState.first().showNotificationRationale)
        assertFalse(viewModel.uiState.first().requestNotificationPermission)
        assertFalse(store.enabled)

        viewModel.onRationaleAllowed()

        assertTrue(store.enabled)
        assertEquals(1, store.downloadStarts)
        assertFalse(viewModel.uiState.first().requestNotificationPermission)
    }

    @Test
    fun `disabling persists the choice`() = runBlocking {
        val store = FakeDailyRecommendationSettingsStore(enabled = true)
        val viewModel = viewModel(store = store)

        viewModel.setEnabled(false)

        assertFalse(store.enabled)
        assertFalse(viewModel.uiState.first().enabled)
    }

    @Test
    fun `a failed download reports an event without disabling the feature`() = runBlocking {
        val store = FakeDailyRecommendationSettingsStore(showRationale = false)
        val viewModel = viewModel(
            store = store,
            permissionGranted = { true },
            startDownload = { error("offline") },
        )
        val events = mutableListOf<DailyRecommendationSettingsEvent>()
        val collector = launch(Dispatchers.Unconfined) {
            viewModel.events.take(2).toList(events)
        }

        viewModel.setEnabled(true)
        collector.join()

        assertTrue(store.enabled)
        assertTrue(
            events.containsAll(
                listOf(
                    DailyRecommendationSettingsEvent.Enabled,
                    DailyRecommendationSettingsEvent.DownloadFailed,
                ),
            ),
        )
    }

    private fun viewModel(
        store: FakeDailyRecommendationSettingsStore = FakeDailyRecommendationSettingsStore(),
        permissionGranted: () -> Boolean = { false },
        startDownload: suspend () -> Unit = { store.downloadStarts++ },
        schedule: () -> Unit = {},
        cancel: () -> Unit = {},
    ) = DailyRecommendationSettingsViewModel(
        store = store,
        hasNotificationPermission = permissionGranted,
        startEmbeddingDownload = startDownload,
        schedule = schedule,
        cancel = cancel,
    )
}
