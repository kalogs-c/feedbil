package com.kalogsc.feedbil.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Whether the app may currently post notifications.
 *
 * Android 13 introduced `POST_NOTIFICATIONS` as a runtime permission. Before it
 * the platform does not know the permission, so checking it would report every
 * pre-33 device as denied and block the feature permanently. On those versions
 * the user's app-level notification switch is the equivalent signal.
 */
fun canPostNotifications(context: Context): Boolean {
    val appContext = context.applicationContext
    return canPostNotifications(
        sdkInt = Build.VERSION.SDK_INT,
        permissionGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED,
        notificationsEnabled = NotificationManagerCompat.from(appContext)
            .areNotificationsEnabled(),
    )
}

internal fun canPostNotifications(
    sdkInt: Int,
    permissionGranted: Boolean,
    notificationsEnabled: Boolean,
): Boolean = if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
    permissionGranted
} else {
    notificationsEnabled
}
