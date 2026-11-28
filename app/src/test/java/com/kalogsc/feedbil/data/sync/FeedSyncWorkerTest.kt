package com.kalogsc.feedbil.data.sync

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.RefreshSummary
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
import com.kalogsc.feedbil.ui.appPluralString
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
class FeedSyncWorkerTest {

    private lateinit var context: Context
    private lateinit var notifier: FeedSyncNotifier
    private var settings = BackgroundSyncSettings(enabled = true, notify = true)
    private var summary = RefreshSummary(
        feedCount = 1,
        newArticleCount = 3,
        failures = emptyList(),
        survivingNewArticleCount = 3,
        newArticleFeedIds = setOf(10L, 20L),
    )
    private var tags = mapOf(10L to listOf("Tech"), 20L to listOf("Games"))
    private var permissionGranted = true
    private var refreshCount = 0
    private var onRefresh: () -> Unit = {}

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        notifier = FeedSyncNotifier(context)
    }

    @Test
    fun `a disabled sync does not refresh or notify`() = runBlocking {
        settings = settings.copy(enabled = false)

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(0, refreshCount)
        assertNull(postedNotification())
    }

    @Test
    fun `notify off refresh runs but posts nothing`() = runBlocking {
        settings = settings.copy(notify = false)

        runWorker()

        assertEquals(1, refreshCount)
        assertNull(postedNotification())
    }

    @Test
    fun `zero surviving articles posts nothing`() = runBlocking {
        summary = summary.copy(survivingNewArticleCount = 0, newArticleFeedIds = emptySet())

        runWorker()

        assertNull(postedNotification())
    }

    @Test
    fun `denied permission posts nothing but keeps syncing`() = runBlocking {
        permissionGranted = false

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(1, refreshCount)
        assertNull(postedNotification())
    }

    @Test
    fun `notification uses the surviving count and resolved tags`() = runBlocking {
        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        val notification = postedNotification()!!
        assertEquals(
            appPluralString(R.plurals.sync_notification_title, 3, 3),
            notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString(),
        )
        assertEquals(
            "Nas tags Tech e Games",
            notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
    }

    @Test
    fun `switching sync off during the refresh suppresses the notification`() = runBlocking {
        onRefresh = { settings = settings.copy(enabled = false) }

        runWorker()

        assertEquals(1, refreshCount)
        assertNull(postedNotification())
    }

    @Test
    fun `a refresh error fails the work without posting`() = runBlocking {
        onRefresh = { error("network exploded") }

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Failure)
        assertNull(postedNotification())
    }

    private suspend fun runWorker(): ListenableWorker.Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = FeedSyncWorker(
                context = appContext,
                params = workerParameters,
                refreshAll = {
                    refreshCount++
                    onRefresh()
                    summary
                },
                tagNamesForFeed = { feedId -> tags[feedId].orEmpty() },
                settings = { settings },
                notifier = notifier,
                hasNotificationPermission = { permissionGranted },
            )
        }
        val worker = TestListenableWorkerBuilder<FeedSyncWorker>(context)
            .setWorkerFactory(factory)
            .build()
        return worker.doWork()
    }

    private fun postedNotification(): Notification? {
        val manager = context.getSystemService(NotificationManager::class.java)
        return Shadows.shadowOf(manager).getNotification(3000)
    }
}
