package com.kalogsc.feedbil.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kalogsc.feedbil.data.RefreshSummary
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
import kotlinx.coroutines.CancellationException

/**
 * Periodic, best-effort refresh of all feeds. It reuses the same refresh unit
 * as the launch and manual triggers, so storage, duplicate detection and
 * retention behave identically. A notification is opt-in and is skipped when
 * Android denied the notification permission.
 */
class FeedSyncWorker(
    context: Context,
    params: WorkerParameters,
    private val refreshAll: suspend () -> RefreshSummary,
    private val tagNamesForFeed: suspend (Long) -> List<String>,
    private val settings: () -> BackgroundSyncSettings,
    private val notifier: FeedSyncNotifier,
    private val hasNotificationPermission: () -> Boolean,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val config = settings()
            if (!config.enabled) {
                Result.success()
            } else {
                val summary = refreshAll()
                // Re-read before posting: the user may have switched sync off
                // while the refresh was in flight, and cancelling a running
                // worker is not guaranteed to interrupt this coroutine first.
                val current = settings()
                if (current.enabled && current.notify &&
                    summary.survivingNewArticleCount > 0 && hasNotificationPermission()
                ) {
                    val tagNames = summary.newArticleFeedIds.flatMap { tagNamesForFeed(it) }
                    notifier.post(notifier.notification(summary.survivingNewArticleCount, tagNames))
                }
                Result.success()
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            Result.failure()
        }
    }
}
