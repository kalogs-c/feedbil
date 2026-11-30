package com.kalogsc.feedbil.data.recommendation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.recommendation.NotificationContent

/** Abstraction over the platform notifier so delivery can be tested in isolation. */
interface DailyRecommendationNotificationPoster {
    fun post(articleId: Long, content: NotificationContent)
}

/** Posts the "Bom dia Feedbil" notification on its own dedicated channel. */
class DailyRecommendationNotifier(context: Context) : DailyRecommendationNotificationPoster {

    private val appContext = context.applicationContext
    private val manager: NotificationManager =
        appContext.getSystemService(NotificationManager::class.java)

    init {
        val channel = NotificationChannel(
            CHANNEL_ID,
            appContext.getString(R.string.daily_recommendation_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(channel)
    }

    fun notification(articleId: Long, content: NotificationContent): Notification =
        NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_feedbil)
            .setContentTitle(content.title)
            .setContentText(content.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.body))
            .setContentIntent(DailyRecommendationIntents.contentIntent(appContext, articleId))
            .setAutoCancel(true)
            .build()

    override fun post(articleId: Long, content: NotificationContent) {
        manager.notify(notificationId(articleId), notification(articleId, content))
    }

    /**
     * True when the user turned this feature's channel off. Posting would be
     * silently dropped, so the daily run must treat it like a revoked
     * permission instead of spending inference on a notification that cannot
     * appear.
     */
    fun isChannelBlocked(): Boolean =
        manager.getNotificationChannel(CHANNEL_ID)?.importance ==
            NotificationManager.IMPORTANCE_NONE

    companion object {
        const val CHANNEL_ID = "feedbil_daily_recommendation"

        /** Stable so a retry replaces the earlier notification. */
        fun notificationId(articleId: Long): Int = DailyRecommendationIntents.stableId(articleId)
    }
}
