package com.kalogsc.feedbil.data.download

import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

/** Small seam so the repository can be tested without starting WorkManager. */
interface DownloadScheduler {
    fun enqueue(id: Long)
    fun cancel(id: Long)
}

class WorkManagerDownloadScheduler(
    private val workManager: () -> WorkManager,
) : DownloadScheduler {

    override fun enqueue(id: Long) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_DOWNLOAD_ID to id))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        workManager().enqueueUniqueWork(uniqueName(id), ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel(id: Long) {
        workManager().cancelUniqueWork(uniqueName(id))
    }

    private fun uniqueName(id: Long) = "feedbil_download_$id"
}
