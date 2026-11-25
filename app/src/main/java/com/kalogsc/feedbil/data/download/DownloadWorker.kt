package com.kalogsc.feedbil.data.download

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.model.DownloadKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Thin WorkManager shell: loads the persisted row, streams through the shared
 * downloader, and mirrors progress into both the row and the foreground
 * notification. All decisions live in [DownloadRepository] and the downloader.
 */
class DownloadWorker(
    context: Context,
    params: WorkerParameters,
    private val repository: DownloadRepository,
    private val notifier: DownloadNotifier,
    private val downloader: BackgroundFileDownloader,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(KEY_DOWNLOAD_ID, INVALID_ID)
        if (id == INVALID_ID) return Result.failure()
        val row = repository.get(id) ?: return Result.failure()
        val target = repository.target(id) ?: return Result.failure()
        val notificationId = notifier.notificationId(id)
        val completionId = notifier.completionNotificationId(id)
        var latestBytes = 0L

        repository.markDownloading(id)
        return try {
            val progressTitle = if (row.kind == DownloadKind.MODEL.name) {
                applicationContext.getString(R.string.ai_summary_download_title)
            } else {
                row.title
            }
            showProgress(progressTitle, notificationId, 0L, row.expectedBytes)
            when (val outcome = downloader.download(target, onProgress = { bytes, total ->
                latestBytes = bytes
                showProgress(progressTitle, notificationId, bytes, total)
            })) {
                is DownloadOutcome.Success -> {
                    repository.complete(id, outcome.bytes)
                    val titleRes = when (row.kind) {
                        DownloadKind.MODEL.name -> R.string.download_complete_model
                        else -> R.string.download_complete_episode
                    }
                    val text = if (row.kind == DownloadKind.MODEL.name) {
                        applicationContext.getString(R.string.ai_summary_download_title)
                    } else {
                        row.title
                    }
                    notifier.postCompletion(
                        completionId,
                        notifier.buildComplete(
                            applicationContext.getString(titleRes),
                            text,
                            DownloadIntents.contentIntent(applicationContext, row.kind, row.articleId),
                        ),
                    )
                    Result.success()
                }

                is DownloadOutcome.Failure -> {
                    repository.fail(id, outcome.reason)
                    notifier.cancel(notificationId)
                    Result.success()
                }
            }
        } catch (cancellation: CancellationException) {
            // A notification Cancel tap marks the work CANCELLED and must remove
            // it for good; a system stop only interrupts and can be resumed.
            val explicitlyCancelled = withContext(NonCancellable) {
                WorkManager.getInstance(applicationContext)
                    .getWorkInfoById(this@DownloadWorker.id).get()?.state == WorkInfo.State.CANCELLED
            }
            withContext(NonCancellable) {
                if (explicitlyCancelled) {
                    repository.cancel(id)
                } else {
                    repository.markInterrupted(id, latestBytes)
                }
                notifier.cancel(notificationId)
            }
            throw cancellation
        }
    }

    private suspend fun showProgress(
        title: String,
        notificationId: Int,
        bytes: Long,
        total: Long?,
    ) {
        val percent = total?.takeIf { it > 0L }?.let { ((bytes * 100) / it).toInt().coerceIn(0, 100) }
        val text = if (percent == null) {
            applicationContext.getString(R.string.download_progress_unknown)
        } else {
            applicationContext.getString(R.string.download_progress, percent)
        }
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(this.id)
        val notification = notifier.buildProgress(title, text, percent, cancelIntent)
        val foregroundInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
        setForeground(foregroundInfo)
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "downloadId"
        private const val INVALID_ID = Long.MIN_VALUE
    }
}
