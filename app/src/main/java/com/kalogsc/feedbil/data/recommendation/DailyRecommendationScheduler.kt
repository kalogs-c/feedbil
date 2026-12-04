package com.kalogsc.feedbil.data.recommendation

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.google.common.util.concurrent.MoreExecutors
import com.kalogsc.feedbil.data.DailyRecommendationSettingsStore
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Common tag for every daily-recommendation work item. */
const val DAILY_WORK_TAG = "feedbil_daily_recommendation"

/** Unique name used by the pre-D14 single chain; cancelled on the first sync. */
const val LEGACY_DAILY_WORK_NAME = DAILY_WORK_TAG

const val DAILY_SLOT_MINUTES_KEY = "feedbil_daily_slot_minutes"
const val DAILY_SLOT_TARGET_KEY = "feedbil_daily_slot_target"
const val DAILY_ATTEMPT_TARGET_KEY = "feedbil_daily_attempt_target"

/**
 * One unique work item per (slot, attempt) pair. The unique name is the
 * idempotency key: `KEEP` makes repeated app starts, repeated sync calls and a
 * re-executed worker harmless, and there is no append chain to branch.
 */
fun dailyWorkName(slotMinutes: Int, attemptTargetEpochMillis: Long): String =
    "feedbil_daily_${slotMinutes}_$attemptTargetEpochMillis"

/** Small seam so settings and the worker can be tested without WorkManager. */
interface DailyRecommendationScheduler {
    /** Enqueue the next future occurrence of every current schedule. */
    fun sync()

    /** Enqueue one attempt for one slot occurrence. */
    fun enqueue(
        slotMinutes: Int,
        slotTargetEpochMillis: Long,
        attemptTargetEpochMillis: Long,
    )

    /** Disable path and legacy-chain cleanup. */
    fun cancelAll()
}

/**
 * WorkManager-backed scheduler for independent daily slots. There is no shared
 * chain: each schedule occurrence gets its own unique one-time work, so a
 * delayed slot never serializes or swallows another.
 *
 * On a zone-id change, pending (not running) daily work is cancelled and
 * re-targeted in the new zone. A running attempt is left to finish.
 */
class WorkManagerDailyRecommendationScheduler(
    private val workManager: () -> WorkManager,
    private val settings: DailyRecommendationSettingsStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) : DailyRecommendationScheduler {

    override fun sync() {
        // A disable may race with an app-start sync; re-read before enqueuing.
        if (!settings.isEnabled()) return
        val now = clock()
        // Upgrade path: the old one-chain worker is replaced by per-slot work.
        workManager().cancelUniqueWork(LEGACY_DAILY_WORK_NAME)

        when (settings.lastSyncedZoneId()) {
            zoneId.id -> enqueueAll(now)
            null -> {
                enqueueAll(now)
                settings.recordSyncedZoneId(zoneId.id)
            }
            else -> retargetAfterZoneChange(now)
        }
    }

    /**
     * Cancels pending work from the old zone before enqueuing the new targets.
     * The query is asynchronous, so this method never blocks the caller; the
     * cancellation completes before the new work is enqueued, so a later tag
     * sweep cannot cancel the fresh items.
     */
    private fun retargetAfterZoneChange(now: Long) {
        val manager = workManager()
        val infos = manager.getWorkInfosByTag(DAILY_WORK_TAG)
        infos.addListener(
            {
                if (!settings.isEnabled()) return@addListener
                val pending = runCatching { infos.get() }.getOrDefault(emptyList())
                    .filter {
                        it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED
                    }
                pending.forEach { manager.cancelWorkById(it.id) }
                enqueueAll(now)
                settings.recordSyncedZoneId(zoneId.id)
            },
            MoreExecutors.directExecutor(),
        )
    }

    private fun enqueueAll(now: Long) {
        val usedTargets = mutableSetOf<Long>()
        for (time in DailySchedulePolicy.normalize(settings.schedules())) {
            var target = DailySchedulePolicy.nextOccurrence(time, now, zoneId)
            // Two local times can collapse into one instant across a
            // spring-forward gap; deliver that instant once, but keep the
            // second slot's own chain alive from its next day.
            if (!usedTargets.add(target)) {
                target = DailySchedulePolicy.nextOccurrence(time, target, zoneId)
                usedTargets.add(target)
            }
            enqueue(DailySchedulePolicy.slotMinutes(time), target, target)
        }
    }

    override fun enqueue(
        slotMinutes: Int,
        slotTargetEpochMillis: Long,
        attemptTargetEpochMillis: Long,
    ) {
        require(DailySchedulePolicy.isValidSlotMinutes(slotMinutes)) {
            "slotMinutes must be a minute of the day"
        }
        require(slotTargetEpochMillis > 0L) { "slotTargetEpochMillis must be positive" }
        require(attemptTargetEpochMillis > 0L) { "attemptTargetEpochMillis must be positive" }

        val delay = (attemptTargetEpochMillis - clock()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<DailyRecommendationWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    DAILY_SLOT_MINUTES_KEY to slotMinutes,
                    DAILY_SLOT_TARGET_KEY to slotTargetEpochMillis,
                    DAILY_ATTEMPT_TARGET_KEY to attemptTargetEpochMillis,
                ),
            )
            .addTag(DAILY_WORK_TAG)
            .build()
        workManager().enqueueUniqueWork(
            dailyWorkName(slotMinutes, attemptTargetEpochMillis),
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override fun cancelAll() {
        val manager = workManager()
        manager.cancelAllWorkByTag(DAILY_WORK_TAG)
        manager.cancelUniqueWork(LEGACY_DAILY_WORK_NAME)
    }
}
