package com.kalogsc.feedbil.data.recommendation

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import kotlinx.coroutines.CancellationException
import java.time.LocalTime
import java.time.ZoneId

/**
 * One attempt for one schedule occurrence. It calls the UI-independent service,
 * posts only a `Ready` result through the existing delivery seam, and decides
 * the successor for every runnable path. Skips and failures finish with
 * [Result.success] so WorkManager never retries them on its own; retries come
 * from the slot grid instead.
 *
 * The original slot target travels in the input even when the attempt runs
 * after midnight, so the retry window and the greeting stay tied to the
 * occurrence, not to the current date.
 */
class DailyRecommendationWorker(
    context: Context,
    params: WorkerParameters,
    private val run: suspend (Long, Long) -> DailyRecommendationResult,
    private val deliver: suspend (DailyRecommendationResult) -> Boolean,
    private val scheduler: DailyRecommendationScheduler,
    private val schedules: () -> List<LocalTime>,
    private val isEnabled: () -> Boolean,
    private val canPostNotifications: () -> Boolean,
    private val clock: () -> Long,
    private val zoneId: ZoneId,
    private val currentZoneId: () -> ZoneId = ZoneId::systemDefault,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!isEnabled()) return Result.success()

        val slotMinutes = inputData.getInt(DAILY_SLOT_MINUTES_KEY, NO_SLOT)
        val slotTarget = inputData.getLong(DAILY_SLOT_TARGET_KEY, NO_TARGET)
        val attemptTarget = inputData.getLong(DAILY_ATTEMPT_TARGET_KEY, NO_TARGET)
        if (!DailySchedulePolicy.isValidSlotMinutes(slotMinutes) ||
            slotTarget <= 0L ||
            attemptTarget <= 0L
        ) {
            // A request left over from the old single chain has no slot input.
            Log.i(TAG, "Ignoring daily work without slot inputs")
            return Result.success()
        }

        val currentSchedules = schedules()
        if (!currentSchedules.containsSlot(slotMinutes)) {
            // The user removed or changed this time; the request self-retires.
            Log.i(TAG, "Daily slot $slotMinutes is no longer configured")
            return Result.success()
        }

        val now = clock()
        if (now < slotTarget) {
            // The wall clock moved backwards. Do not record outside the slot
            // window, and do not re-arm the same unique name while this work
            // is still running; the next app-start sync will re-enqueue it.
            Log.i(TAG, "Daily slot $slotMinutes is before its target; waiting for the next sync")
            return Result.success()
        }
        val nextSlot = DailySchedulePolicy.nextSlotAfter(
            slotTargetEpochMillis = slotTarget,
            schedules = currentSchedules,
            zoneId = zoneId,
        )
        val runDeadline = if (attemptTarget > slotTarget) {
            DailySchedulePolicy.retryDeadline(slotTarget, nextSlot)
        } else {
            slotTarget + DailySchedulePolicy.RETRY_WINDOW_MILLIS
        }
        if (now >= nextSlot || now > runDeadline) {
            // The slot window is over (or this retry is past its deadline):
            // never write into the next slot's window or deliver a stale slot.
            finish(slotMinutes, slotTarget, retryable = false)
            return Result.success()
        }
        if (!canPostNotifications()) {
            // Delivery cannot post (permission revoked or channel blocked), so
            // inference would only be wasted. Continue at the next occurrence
            // in case the notification gate is restored by then.
            Log.i(TAG, "Daily slot $slotMinutes skipped: notifications blocked")
            finish(slotMinutes, slotTarget, retryable = false)
            return Result.success()
        }

        val outcome = attempt(slotTarget, nextSlot)

        // The user may have removed the slot while the run was in progress.
        if (!schedules().containsSlot(slotMinutes)) {
            Log.i(TAG, "Daily slot $slotMinutes was removed during the run")
            return Result.success()
        }

        val retryable = when (outcome) {
            null -> true
            is DailyRecommendationResult.Ready -> !deliverySucceeded(outcome)
            is DailyRecommendationResult.Skipped -> {
                Log.i(TAG, "Daily recommendation skipped: ${outcome.reason}")
                outcome.reason.isRetryable
            }
            is DailyRecommendationResult.Failed -> {
                Log.w(TAG, "Daily recommendation failed: ${outcome.reason}")
                true
            }
        }
        finish(slotMinutes, slotTarget, retryable)
        return Result.success()
    }

    private suspend fun attempt(
        slotTarget: Long,
        nextSlot: Long,
    ): DailyRecommendationResult? =
        try {
            run(slotTarget, nextSlot)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Log.w(TAG, "Daily recommendation run failed", error)
            null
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

    /**
     * Enqueues exactly one successor: a grid-aligned retry inside the slot
     * window, or the next occurrence of the same slot. A removed slot or a
     * disabled feature gets none; the settings page resyncs on enable.
     */
    private fun finish(
        slotMinutes: Int,
        slotTarget: Long,
        retryable: Boolean,
    ) {
        if (!isEnabled() || isStopped) return
        if (currentZoneId() != zoneId) {
            // The zone changed while this attempt was running. The settings
            // sync owns the re-targeted successor.
            Log.i(TAG, "Daily slot $slotMinutes left its successor to the zone sync")
            return
        }

        val currentSchedules = schedules()
        if (!currentSchedules.containsSlot(slotMinutes)) return

        val nextSlot = DailySchedulePolicy.nextSlotAfter(
            slotTargetEpochMillis = slotTarget,
            schedules = currentSchedules,
            zoneId = zoneId,
        )
        val deadline = DailySchedulePolicy.retryDeadline(slotTarget, nextSlot)
        val now = clock()
        val retryPoint = if (retryable) {
            DailySchedulePolicy.nextRetryPoint(slotTarget, deadline, now)
        } else {
            null
        }
        try {
            if (retryPoint != null) {
                scheduler.enqueue(slotMinutes, slotTarget, retryPoint)
            } else {
                val next = DailySchedulePolicy.nextOccurrence(
                    time = DailySchedulePolicy.localTimeOf(slotMinutes),
                    nowEpochMillis = now,
                    zoneId = zoneId,
                )
                scheduler.enqueue(slotMinutes, next, next)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            // A failed enqueue is recoverable by KEEP on the next launch.
            Log.w(TAG, "Could not schedule the next daily run", error)
        }
    }

    private companion object {
        const val TAG = "DailyRecommendationWorker"
        const val NO_SLOT = -1
        const val NO_TARGET = -1L
    }
}

private fun List<LocalTime>.containsSlot(slotMinutes: Int): Boolean =
    any { DailySchedulePolicy.slotMinutes(it) == slotMinutes }
