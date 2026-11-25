package com.kalogsc.feedbil.data.download

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.kalogsc.feedbil.FeedbilApplication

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
        if (workerClassName != DownloadWorker::class.java.name) return null
        val container = application.container
        return DownloadWorker(
            context = appContext,
            params = workerParameters,
            repository = container.downloadRepository,
            notifier = container.downloadNotifier,
            downloader = container.backgroundFileDownloader,
        )
    }
}
