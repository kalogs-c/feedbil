package com.kalogsc.feedbil.data.download

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DownloadNotifierTest {

    private lateinit var context: Context
    private lateinit var manager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        manager = context.getSystemService(NotificationManager::class.java)
    }

    @Test
    fun `creates a low importance channel`() {
        DownloadNotifier(context)

        val channel = manager.getNotificationChannel(DownloadNotifier.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel!!.importance)
    }

    @Test
    fun `progress notification is ongoing and has a cancel action`() {
        val notifier = DownloadNotifier(context)
        val id = notifier.notificationId(7L)

        manager.notify(id, notifier.buildProgress("Episode", "Baixando… 40%", 40, pendingIntent()))

        val notification = Shadows.shadowOf(manager).getNotification(id)
        assertNotNull(notification)
        assertEquals("Episode", notification!!.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(1, notification.actions.size)
    }

    @Test
    fun `completion notification is auto cancelling and opens the content intent`() {
        val notifier = DownloadNotifier(context)
        val id = notifier.completionNotificationId(9L)

        notifier.postCompletion(id, notifier.buildComplete("Pronto", "Episódio baixado", pendingIntent()))

        val notification = Shadows.shadowOf(manager).getNotification(id)
        assertNotNull(notification)
        assertTrue(notification!!.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertNotNull(notification.contentIntent)
        assertEquals(notifier.completionNotificationId(9L), id)
    }

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent("com.kalogsc.feedbil.DOWNLOAD_TEST"),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
