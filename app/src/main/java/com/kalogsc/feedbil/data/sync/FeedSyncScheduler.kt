package com.kalogsc.feedbil.data.sync

import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Small seam so settings code can be tested without starting WorkManager. */
interface FeedSyncScheduler {
    fun enable(intervalMillis: Long)
    fun disable()
}

class WorkManagerFeedSyncScheduler(
    private val workManager: () -> WorkManager,
) : FeedSyncScheduler {

    override fun enable(intervalMillis: Long) {
        val request = PeriodicWorkRequestBuilder<FeedSyncWorker>(
            intervalMillis,
            TimeUnit.MILLISECONDS,
        )
            // A fresh schedule starts a full period later: the launch refresh
            // has just run, so the first background sync should not follow it
            // immediately. REPLACE also resets the old enqueue time when the
            // user shortens the interval.
            .setInitialDelay(intervalMillis, TimeUnit.MILLISECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        workManager().enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.REPLACE,
            request,
        )
    }

    override fun disable() {
        workManager().cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    private companion object {
        const val UNIQUE_WORK_NAME = "feedbil_feed_sync"
    }
}
