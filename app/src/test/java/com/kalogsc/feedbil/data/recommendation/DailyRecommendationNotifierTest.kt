package com.kalogsc.feedbil.data.recommendation

import android.app.Notification
import android.app.NotificationManager
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.download.DownloadIntents
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.recommendation.NotificationContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationNotifierTest {

    private val content = NotificationContent("Bom dia Feedbil", "Uma sugestão para hoje.")

    @Test
    fun `the dedicated channel uses a localized name`() {
        val context = testContext()

        DailyRecommendationNotifier(context)
        val channel = context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(DailyRecommendationNotifier.CHANNEL_ID)

        assertNotNull(channel)
        assertEquals(
            context.getString(R.string.daily_recommendation_channel_name),
            channel.name,
        )
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
    }

    @Test
    fun `the notification carries the generated text and a deep link`() {
        val context = testContext()

        val notification = DailyRecommendationNotifier(context).notification(42L, content)

        assertEquals(DailyRecommendationNotifier.CHANNEL_ID, notification.channelId)
        assertEquals(content.title, notification.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals(content.body, notification.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertEquals(content.body, notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
        assertEquals(R.drawable.ic_stat_feedbil, notification.smallIcon.resId)
        assertTrue((notification.flags and Notification.FLAG_AUTO_CANCEL) != 0)

        val intent = shadowOf(notification.contentIntent).savedIntent
        assertEquals(42L, intent.getLongExtra(DownloadIntents.EXTRA_ARTICLE_ID, -1L))
        assertTrue(DailyRecommendationIntents.isFromDailyRecommendation(intent))
    }

    @Test
    fun `a channel disabled by the user is reported as blocked`() {
        val context = testContext()
        val notifier = DailyRecommendationNotifier(context)
        val manager = context.getSystemService(NotificationManager::class.java)

        manager.getNotificationChannel(DailyRecommendationNotifier.CHANNEL_ID)!!.importance =
            NotificationManager.IMPORTANCE_NONE

        assertTrue(notifier.isChannelBlocked())
    }

    @Test
    fun `the default channel is not blocked`() {
        assertFalse(DailyRecommendationNotifier(testContext()).isChannelBlocked())
    }

    @Test
    fun `posting the same article replaces while another article adds`() {
        val context = testContext()
        val notifier = DailyRecommendationNotifier(context)
        val manager = context.getSystemService(NotificationManager::class.java)

        notifier.post(42L, content)
        notifier.post(42L, content)
        assertEquals(1, shadowOf(manager).size())
        assertNotNull(
            shadowOf(manager).getNotification(
                DailyRecommendationNotifier.notificationId(42L),
            ),
        )

        notifier.post(43L, content)
        assertEquals(2, shadowOf(manager).size())
    }
}
