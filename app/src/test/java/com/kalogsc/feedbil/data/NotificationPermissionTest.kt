package com.kalogsc.feedbil.data

import android.os.Build
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPermissionTest {

    @Test
    fun `before Android 13 the app-level notification switch decides`() {
        assertTrue(
            canPostNotifications(
                sdkInt = Build.VERSION_CODES.S,
                permissionGranted = false,
                notificationsEnabled = true,
            ),
        )
        assertFalse(
            canPostNotifications(
                sdkInt = Build.VERSION_CODES.S,
                permissionGranted = true,
                notificationsEnabled = false,
            ),
        )
    }

    @Test
    fun `from Android 13 the runtime permission decides`() {
        assertTrue(
            canPostNotifications(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                permissionGranted = true,
                notificationsEnabled = false,
            ),
        )
        assertFalse(
            canPostNotifications(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                permissionGranted = false,
                notificationsEnabled = true,
            ),
        )
    }
}
