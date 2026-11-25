package com.kalogsc.feedbil.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.kalogsc.feedbil.R

/**
 * Owns the app's download notification channel and builds its two states:
 * an ongoing progress notification (required while the foreground service
 * runs) and a completion notification. The caller supplies the title/text and
 * the PendingIntents, so this class has no dependency on a particular download.
 *
 * The worker passes the progress notification to `setForegroundAsync`, which
 * owns that notification; only the completion notification is posted here.
 */
class DownloadNotifier(context: Context) {

    private val appContext = context.applicationContext
    private val manager: NotificationManager =
        appContext.getSystemService(NotificationManager::class.java)

    init {
        val channel = NotificationChannel(
            CHANNEL_ID,
            appContext.getString(R.string.download_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
    }

    /** Used by WorkManager for the ongoing foreground notification. */
    fun notificationId(downloadId: Long): Int = NOTIFICATION_ID_BASE + downloadId.toInt() * 2

    /** Separate id: WorkManager cancels the foreground notification on finish. */
    fun completionNotificationId(downloadId: Long): Int = notificationId(downloadId) + 1

    fun buildProgress(
        title: String,
        text: String,
        percent: Int?,
        cancelIntent: PendingIntent,
    ): Notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_download_notification)
        .setContentTitle(title)
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .apply {
            if (percent == null) {
                setProgress(0, 0, true)
            } else {
                setProgress(100, percent.coerceIn(0, 100), false)
            }
        }
        .addAction(0, appContext.getString(R.string.download_action_cancel), cancelIntent)
        .build()

    fun buildComplete(
        title: String,
        text: String,
        contentIntent: PendingIntent,
    ): Notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_download_notification)
        .setContentTitle(title)
        .setContentText(text)
        .setContentIntent(contentIntent)
        .setAutoCancel(true)
        .build()

    fun postCompletion(notificationId: Int, notification: Notification) =
        manager.notify(notificationId, notification)

    fun cancel(notificationId: Int) = manager.cancel(notificationId)

    companion object {
        const val CHANNEL_ID = "feedbil_downloads"
        private const val NOTIFICATION_ID_BASE = 2000
    }
}
