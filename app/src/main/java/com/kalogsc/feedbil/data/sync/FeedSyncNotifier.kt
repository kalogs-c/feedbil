package com.kalogsc.feedbil.data.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.kalogsc.feedbil.MainActivity
import com.kalogsc.feedbil.R

/** Posts the opt-in "new articles" notification on its own alerting channel. */
class FeedSyncNotifier(context: Context) {

    private val appContext = context.applicationContext
    private val manager: NotificationManager =
        appContext.getSystemService(NotificationManager::class.java)

    init {
        val channel = NotificationChannel(
            CHANNEL_ID,
            appContext.getString(R.string.sync_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(channel)
    }

    fun notification(newArticleCount: Int, tagNames: List<String>): Notification =
        NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(FeedSyncNotificationText.title(appContext.resources, newArticleCount))
            .setContentText(FeedSyncNotificationText.body(appContext.resources, tagNames))
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .build()

    fun post(notification: Notification) = manager.notify(NOTIFICATION_ID, notification)

    private fun contentIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private companion object {
        const val CHANNEL_ID = "feedbil_feed_sync"
        const val NOTIFICATION_ID = 3000
    }
}
