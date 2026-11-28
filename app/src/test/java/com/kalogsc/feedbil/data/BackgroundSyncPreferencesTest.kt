package com.kalogsc.feedbil.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackgroundSyncPreferencesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        preferences().edit().clear().commit()
    }

    @Test
    fun `sync starts disabled with no notification`() {
        val loaded = BackgroundSyncPreferences(context).load()

        assertFalse(loaded.enabled)
        assertFalse(loaded.notify)
        assertEquals(BackgroundSyncSettings.DEFAULT_INTERVAL_MILLIS, loaded.intervalMillis)
    }

    @Test
    fun `saved values survive a new store instance`() {
        val settings = BackgroundSyncSettings(
            enabled = true,
            intervalMillis = 15 * 60 * 1000L,
            notify = true,
        )

        BackgroundSyncPreferences(context).save(settings)

        assertEquals(settings, BackgroundSyncPreferences(context).load())
    }

    @Test
    fun `an interval below the WorkManager floor is replaced by the default`() {
        preferences().edit().putLong("background_sync_interval_millis", 60_000L).commit()

        val loaded = BackgroundSyncPreferences(context).load()

        assertEquals(BackgroundSyncSettings.DEFAULT_INTERVAL_MILLIS, loaded.intervalMillis)
    }

    private fun preferences() =
        context.getSharedPreferences("feedbil_settings", Context.MODE_PRIVATE)
}
