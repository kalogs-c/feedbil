package com.kalogsc.feedbil.data.download

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.kalogsc.feedbil.FeedbilApplication
import com.kalogsc.feedbil.data.recommendation.DailyRecommendationWorker
import com.kalogsc.feedbil.data.sync.FeedSyncWorker
import java.time.ZoneId

/**
 * Connects WorkManager's workers to the app's manually constructed objects.
 * The container is resolved when a worker is created, not when WorkManager
 * initializes (which happens before Application.onCreate).
 */
class FeedbilWorkerFactory(appContext: Context) : WorkerFactory() {

    private val application = appContext.applicationContext as FeedbilApplication

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? {
        val container = application.container
        return when (workerClassName) {
            DownloadWorker::class.java.name -> DownloadWorker(
                context = appContext,
                params = workerParameters,
                repository = container.downloadRepository,
                notifier = container.downloadNotifier,
                downloader = container.backgroundFileDownloader,
            )

            FeedSyncWorker::class.java.name -> FeedSyncWorker(
                context = appContext,
                params = workerParameters,
                refreshAll = container.feedRefreshService::refreshAll,
                tagNamesForFeed = { feedId ->
                    container.tagRepository.getByFeed(feedId).map { it.name }
                },
                settings = container.backgroundSyncSettingsStore::load,
                notifier = container.feedSyncNotifier,
                hasNotificationPermission = container.hasSyncNotificationPermission,
            )

            DailyRecommendationWorker::class.java.name -> DailyRecommendationWorker(
                context = appContext,
                params = workerParameters,
                run = container.dailyRecommendationService::run,
                deliver = container.dailyRecommendationDelivery::deliver,
                scheduler = container.dailyRecommendationScheduler,
                scheduleStore = container.dailyRecommendationScheduleStore,
                isEnabled = container.dailyRecommendationSettingsStore::isEnabled,
                hasNotificationPermission = container.hasSyncNotificationPermission,
                clock = container.clock,
                zoneId = ZoneId.systemDefault(),
            )

            else -> null
        }
    }
}
