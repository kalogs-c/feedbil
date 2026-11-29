package com.kalogsc.feedbil.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class BatterySettingsOpenerTest {

    @Test
    fun `opens the battery allowlist with a new task`() {
        val context = RecordingContext()

        assertTrue(openBatterySettings(context))

        val intent = context.started.single()
        assertEquals(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, intent.action)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun `falls back to app details when the allowlist is unavailable`() {
        val context = RecordingContext(failCount = 1)

        assertTrue(openBatterySettings(context))

        val fallback = context.started.single()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, fallback.action)
        assertEquals("package:${context.packageName}", fallback.data.toString())
    }

    @Test
    fun `reports failure when neither screen can be opened`() {
        val context = RecordingContext(failCount = 2)

        assertFalse(openBatterySettings(context))
        assertTrue(context.started.isEmpty())
    }

    private class RecordingContext(
        private val failCount: Int = 0,
    ) : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {

        val started = mutableListOf<Intent>()
        private var attempts = 0

        override fun startActivity(intent: Intent) {
            attempts++
            if (attempts <= failCount) throw ActivityNotFoundException()
            started += intent
        }
    }
}
