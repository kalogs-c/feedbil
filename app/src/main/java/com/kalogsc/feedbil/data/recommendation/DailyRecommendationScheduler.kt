package com.kalogsc.feedbil.data.recommendation

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.kalogsc.feedbil.domain.recommendation.NextRunCalculator
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Unique work name and input key for the isolated daily chain. */
const val DAILY_WORK_NAME = "feedbil_daily_recommendation"
const val DAILY_GENERATION_KEY = "feedbil_daily_generation"

/** Small seam so settings and the worker can be tested without WorkManager. */
interface DailyRecommendationScheduler {
    /**
     * App-start scheduling: keeps an existing chain unless the local zone or
     * its DST offset changed, in which case the target 08:30 is recomputed.
     */
    fun scheduleIfNeeded()

    /** Re-enable always installs a fresh chain; a running worker may not. */
    fun scheduleOnEnable()

    /** Enqueue exactly one successor after a finished run of [generation]. */
    fun scheduleNext(delayMillis: Long, generation: Long)

    fun cancel()
}

/**
 * Isolated one-time chain for the 08:30 recommendation (D9). The initial and
 * successor requests share a unique name but no other WorkManager feature does.
 * There is no network constraint: an offline run still ranks stored articles.
 *
 * [ExistingWorkPolicy.KEEP] is used from app start so repeated launches never
 * create a second chain. The worker uses [ExistingWorkPolicy.APPEND] instead:
 * KEEP would see its own still-running request and silently drop the successor.
 */
class WorkManagerDailyRecommendationScheduler(
    private val workManager: () -> WorkManager,
    private val store: DailyRecommendationScheduleStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : DailyRecommendationScheduler {

    override fun scheduleIfNeeded() {
        val now = clock()
        val policy = if (store.matches(zoneId, now)) {
            ExistingWorkPolicy.KEEP
        } else {
            ExistingWorkPolicy.REPLACE
        }
        val generation = if (policy == ExistingWorkPolicy.REPLACE) {
            store.bumpGeneration()
        } else {
            store.generation()
        }
        enqueue(policy, NextRunCalculator.millisUntilNextRun(now, zoneId), generation)
        store.record(zoneId, now)
    }

    override fun scheduleOnEnable() {
        val now = clock()
        val generation = store.bumpGeneration()
        enqueue(
            ExistingWorkPolicy.REPLACE,
            NextRunCalculator.millisUntilNextRun(now, zoneId),
            generation,
        )
        store.record(zoneId, now)
    }

    override fun scheduleNext(delayMillis: Long, generation: Long) {
        enqueue(ExistingWorkPolicy.APPEND, delayMillis, generation)
        store.record(zoneId, clock())
    }

    override fun cancel() {
        workManager().cancelUniqueWork(DAILY_WORK_NAME)
    }

    private fun enqueue(policy: ExistingWorkPolicy, delayMillis: Long, generation: Long) {
        workManager().enqueueUniqueWork(DAILY_WORK_NAME, policy, request(delayMillis, generation))
    }

    private fun request(delayMillis: Long, generation: Long) =
        OneTimeWorkRequestBuilder<DailyRecommendationWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(DAILY_GENERATION_KEY to generation))
            .addTag(DAILY_WORK_NAME)
            .build()
}
