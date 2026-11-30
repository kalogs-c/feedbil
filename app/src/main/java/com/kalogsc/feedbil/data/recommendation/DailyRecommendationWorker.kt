package com.kalogsc.feedbil.data.recommendation

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.NextRunCalculator
import kotlinx.coroutines.CancellationException
import java.time.ZoneId

/**
 * One daily attempt. It calls the UI-independent service, posts only a `Ready`
 * result through the existing delivery seam, and always enqueues its own
 * successor. Skips and failures finish with [Result.success] so WorkManager
 * never retries them on its own; D11 retries come from the calculator instead.
 */
class DailyRecommendationWorker(
    context: Context,
    params: WorkerParameters,
    private val run: suspend () -> DailyRecommendationResult,
    private val deliver: suspend (DailyRecommendationResult) -> Boolean,
    private val scheduler: DailyRecommendationScheduler,
    private val scheduleStore: DailyRecommendationScheduleStore,
    private val isEnabled: () -> Boolean,
    private val hasNotificationPermission: () -> Boolean,
    private val clock: () -> Long,
    private val zoneId: ZoneId,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // The chain is cancelled on disable, but a worker can start just after
        // the switch was turned off; do not spend a full run in that case.
        if (!isEnabled()) return Result.success()

        val retryable = attempt()
        scheduleSuccessor(retryable)
        return Result.success()
    }

    /** Runs once and reports whether a same-day retry could still help. */
    private suspend fun attempt(): Boolean {
        if (!hasNotificationPermission()) {
            // Delivery cannot post (permission revoked or channel blocked), so a
            // full ranking run would only waste on-device inference. Continue
            // the chain at the normal 08:30 in case it is restored by then.
            return false
        }
        return try {
            when (val result = run()) {
                // A Ready whose delivery failed leaves a persisted pending
                // row; a same-day retry can recover it before the cut-off.
                is DailyRecommendationResult.Ready -> !deliverySucceeded(result)
                is DailyRecommendationResult.Skipped -> {
                    // Skip reasons are kept in the typed result, not in the
                    // history table; a log line makes them diagnosable.
                    Log.i(TAG, "Daily recommendation skipped: ${result.reason}")
                    result.reason.isRetryable
                }
                is DailyRecommendationResult.Failed -> {
                    Log.w(TAG, "Daily recommendation failed: ${result.reason}")
                    true
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Log.w(TAG, "Daily recommendation run failed", error)
            true
        }
    }

    private fun scheduleSuccessor(retryable: Boolean) {
        // Settings cancels the chain on disable and re-enable replaces it. A
        // stale worker must never append its successor to the new chain.
        val generation = inputData.getLong(DAILY_GENERATION_KEY, NO_GENERATION)
        if (!isEnabled() || isStopped || generation != scheduleStore.generation()) return
        try {
            // Use the time at scheduling, not the start of a long run: a retry
            // must not be enqueued past the 11:00 cut-off.
            scheduler.scheduleNext(
                NextRunCalculator.millisUntilNextRun(clock(), zoneId, retryable = retryable),
                generation,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            // A failed enqueue is recoverable by KEEP on the next launch.
            Log.w(TAG, "Could not schedule the next daily run", error)
        }
    }

    private suspend fun deliverySucceeded(result: DailyRecommendationResult.Ready): Boolean =
        try {
            deliver(result)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Log.w(TAG, "Daily recommendation delivery failed", error)
            false
        }

    private companion object {
        const val TAG = "DailyRecommendationWorker"
        const val NO_GENERATION = -1L
    }
}
