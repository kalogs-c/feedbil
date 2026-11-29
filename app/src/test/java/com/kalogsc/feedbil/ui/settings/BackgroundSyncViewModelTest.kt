package com.kalogsc.feedbil.ui.settings

import com.kalogsc.feedbil.MainDispatcherRule
import com.kalogsc.feedbil.data.BackgroundSyncSettingsStore
import com.kalogsc.feedbil.data.sync.FeedSyncScheduler
import com.kalogsc.feedbil.data.sync.SyncNotificationPreferenceStore
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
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

private class FakeSettingsStore(
    initial: BackgroundSyncSettings = BackgroundSyncSettings(),
) : BackgroundSyncSettingsStore {
    var settings = initial
    var saveCount = 0

    override fun load(): BackgroundSyncSettings = settings

    override fun save(value: BackgroundSyncSettings) {
        settings = value
        saveCount++
    }
}

private class FakeScheduler : FeedSyncScheduler {
    var scheduledInterval: Long? = null
    var cancelCount = 0

    override fun enable(intervalMillis: Long) {
        scheduledInterval = intervalMillis
    }

    override fun disable() {
        cancelCount++
    }
}

private class FakeNotificationPreferences(
    private val showRationale: Boolean = false,
) : SyncNotificationPreferenceStore {
    var rationaleShown = false

    override fun shouldShowNotificationRationale(): Boolean =
        !rationaleShown && showRationale

    override fun markNotificationRationaleShown() {
        rationaleShown = true
    }
}

class BackgroundSyncViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `sync is off by default`() = runBlocking {
        val viewModel = viewModel(store = FakeSettingsStore())

        assertFalse(viewModel.uiState.first().settings.enabled)
        assertFalse(viewModel.uiState.first().settings.notify)
    }

    @Test
    fun `enabling schedules the chosen interval and disabling cancels it`() = runBlocking {
        val store = FakeSettingsStore(
            BackgroundSyncSettings(intervalMillis = 30 * 60 * 1000L),
        )
        val scheduler = FakeScheduler()
        val viewModel = viewModel(store = store, scheduler = scheduler)

        viewModel.setEnabled(true)
        assertEquals(30 * 60 * 1000L, scheduler.scheduledInterval)
        assertTrue(store.settings.enabled)

        viewModel.setEnabled(false)
        assertEquals(1, scheduler.cancelCount)
        assertFalse(store.settings.enabled)
    }

    @Test
    fun `battery warning appears on every activation and can be dismissed`() = runBlocking {
        val viewModel = viewModel()

        viewModel.setEnabled(true)
        assertTrue(viewModel.uiState.first().showBatteryWarning)

        viewModel.onBatteryWarningDismissed()
        assertFalse(viewModel.uiState.first().showBatteryWarning)

        viewModel.setEnabled(false)
        assertFalse(viewModel.uiState.first().showBatteryWarning)

        viewModel.setEnabled(true)
        assertTrue(viewModel.uiState.first().showBatteryWarning)
    }

    @Test
    fun `changing settings while enabled does not show the battery warning`() = runBlocking {
        val viewModel = viewModel(
            store = FakeSettingsStore(BackgroundSyncSettings(enabled = true)),
            permissionGranted = { true },
        )

        viewModel.setInterval(3 * 60 * 60 * 1000L)
        viewModel.setNotify(true)

        assertFalse(viewModel.uiState.first().showBatteryWarning)
    }

    @Test
    fun `changing the interval reschedules but changing notify does not`() = runBlocking {
        val scheduler = FakeScheduler()
        val viewModel = viewModel(
            store = FakeSettingsStore(BackgroundSyncSettings(enabled = true)),
            scheduler = scheduler,
            permissionGranted = { true },
        )

        viewModel.setInterval(3 * 60 * 60 * 1000L)
        assertEquals(3 * 60 * 60 * 1000L, scheduler.scheduledInterval)

        scheduler.scheduledInterval = null
        viewModel.setNotify(true)
        assertEquals(null, scheduler.scheduledInterval)
    }

    @Test
    fun `an interval below the floor is ignored`() = runBlocking {
        val store = FakeSettingsStore()
        val viewModel = viewModel(store = store)

        viewModel.setInterval(60_000L)

        assertEquals(BackgroundSyncSettings.DEFAULT_INTERVAL_MILLIS, store.settings.intervalMillis)
        assertEquals(0, store.saveCount)
    }

    @Test
    fun `turning notify on with permission granted saves immediately`() = runBlocking {
        val store = FakeSettingsStore()
        val viewModel = viewModel(store = store, permissionGranted = { true })

        viewModel.setNotify(true)

        assertTrue(store.settings.notify)
        assertFalse(viewModel.uiState.first().showNotificationRationale)
    }

    @Test
    fun `rationale is shown once before requesting permission`() = runBlocking {
        val preferences = FakeNotificationPreferences(showRationale = true)
        val store = FakeSettingsStore()
        val viewModel = viewModel(
            store = store,
            notificationPreferences = preferences,
            permissionGranted = { false },
        )

        viewModel.setNotify(true)
        assertTrue(viewModel.uiState.first().showNotificationRationale)
        assertFalse(store.settings.notify)

        viewModel.onNotificationRationaleAllowed()
        assertTrue(preferences.rationaleShown)
        assertFalse(viewModel.uiState.first().showNotificationRationale)
        assertTrue(viewModel.uiState.first().requestNotificationPermission)

        viewModel.onNotificationPermissionRequested()
        assertFalse(viewModel.uiState.first().requestNotificationPermission)

        viewModel.onNotificationPermissionResult(true)
        assertTrue(store.settings.notify)
    }

    @Test
    fun `denied permission keeps notifications off and posts a message`() = runBlocking {
        val store = FakeSettingsStore()
        val viewModel = viewModel(store = store, permissionGranted = { false })
        val posted = mutableListOf<BackgroundSyncEvent>()
        val collector = launch(Dispatchers.Unconfined) {
            viewModel.events.take(1).toList(posted)
        }

        viewModel.setNotify(true)
        viewModel.onNotificationPermissionResult(false)
        collector.join()

        assertFalse(store.settings.notify)
        assertEquals(listOf(BackgroundSyncEvent.NotificationDenied), posted)
    }

    private fun viewModel(
        store: FakeSettingsStore = FakeSettingsStore(),
        scheduler: FakeScheduler = FakeScheduler(),
        notificationPreferences: SyncNotificationPreferenceStore? = null,
        permissionGranted: () -> Boolean = { false },
    ) = BackgroundSyncViewModel(
        store = store,
        scheduler = scheduler,
        notificationPreferences = notificationPreferences,
        hasNotificationPermission = permissionGranted,
    )
}
