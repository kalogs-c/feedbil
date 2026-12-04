package com.kalogsc.feedbil.data.recommendation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper
import com.kalogsc.feedbil.data.DailyRecommendationSettingsStore
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class WorkManagerDailyRecommendationSchedulerTest {

    private lateinit var context: Context
    private lateinit var workManager: WorkManager
    private lateinit var settings: FakeSettings

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
        settings = FakeSettings()
    }

    @Test
    fun `sync enqueues one work per schedule and is idempotent`() {
        settings.storedSchedules = mutableListOf(LocalTime.of(8, 30), LocalTime.of(20, 0))
        val scheduler = scheduler(ZoneOffset.UTC)

        scheduler.sync()
        scheduler.sync()

        assertEquals(2, activeInfos().size)
        assertEquals(ZoneOffset.UTC.id, settings.zone)
    }

    @Test
    fun `sync targets the next occurrence strictly after now`() {
        settings.storedSchedules = mutableListOf(LocalTime.of(8, 30))
        val scheduler = scheduler(ZoneOffset.UTC)

        scheduler.sync()

        val target = LocalDateTime.of(2026, 11, 29, 8, 30)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()
        val infos = workManager
            .getWorkInfosForUniqueWork(dailyWorkName(8 * 60 + 30, target))
            .get()
        assertEquals(1, infos.size)
        assertEquals(WorkInfo.State.ENQUEUED, infos.single().state)
    }

    @Test
    fun `enqueue keeps an existing attempt and adds a distinct retry attempt`() {
        val scheduler = scheduler(ZoneOffset.UTC)
        val target = instant("2026-11-29T08:30")

        scheduler.enqueue(8 * 60 + 30, target, target)
        scheduler.enqueue(8 * 60 + 30, target, target)

        assertEquals(1, activeInfos().size)

        scheduler.enqueue(8 * 60 + 30, target, instant("2026-11-29T09:00"))

        assertEquals(2, activeInfos().size)
    }

    @Test
    fun `cancelAll cancels every daily work item`() {
        settings.storedSchedules = mutableListOf(LocalTime.of(8, 30), LocalTime.of(20, 0))
        val scheduler = scheduler(ZoneOffset.UTC)
        scheduler.sync()

        scheduler.cancelAll()

        assertTrue(activeInfos().isEmpty())
        assertTrue(workManager.getWorkInfosByTag(DAILY_WORK_TAG).get().all {
            it.state == WorkInfo.State.CANCELLED
        })
    }

    @Test
    fun `a legacy single chain is cancelled on sync`() {
        workManager.enqueueUniqueWork(
            LEGACY_DAILY_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<LegacyWorker>()
                .setInitialDelay(1, TimeUnit.DAYS)
                .addTag(DAILY_WORK_TAG)
                .build(),
        )
        val scheduler = scheduler(ZoneOffset.UTC)

        scheduler.sync()

        val legacy = workManager.getWorkInfosForUniqueWork(LEGACY_DAILY_WORK_NAME).get().single()
        assertEquals(WorkInfo.State.CANCELLED, legacy.state)
        assertEquals(1, activeInfos().size)
    }

    @Test
    fun `a zone change cancels pending work and re-targets it`() {
        settings.storedSchedules = mutableListOf(LocalTime.of(8, 30))
        scheduler(ZoneOffset.UTC).sync()
        val old = activeInfos().single()

        scheduler(ZoneId.of("America/Sao_Paulo")).sync()

        val active = activeInfos()
        assertEquals(1, active.size)
        assertTrue(active.none { it.id == old.id })
        assertEquals("America/Sao_Paulo", settings.zone)
        assertEquals(
            1,
            workManager.getWorkInfosForUniqueWork(
                dailyWorkName(8 * 60 + 30, instant("2026-11-29T11:30")),
            ).get().size,
        )
    }

    @Test
    fun `adding a schedule keeps the existing work untouched`() {
        settings.storedSchedules = mutableListOf(LocalTime.of(8, 30))
        val scheduler = scheduler(ZoneOffset.UTC)
        scheduler.sync()
        val existing = activeInfos().single()

        settings.storedSchedules = mutableListOf(LocalTime.of(8, 30), LocalTime.of(20, 0))
        scheduler.sync()

        assertEquals(2, activeInfos().size)
        assertTrue(activeInfos().any { it.id == existing.id })
    }

    @Test
    fun `removing a schedule leaves its pending work to self-retire`() {
        settings.storedSchedules = mutableListOf(LocalTime.of(8, 30), LocalTime.of(20, 0))
        val scheduler = scheduler(ZoneOffset.UTC)
        scheduler.sync()

        settings.storedSchedules = mutableListOf(LocalTime.of(8, 30))
        scheduler.sync()

        // The removed slot is not cancelled here; its worker sees the missing
        // schedule and exits without posting or rescheduling.
        assertEquals(2, activeInfos().size)
    }

    private fun scheduler(zoneId: ZoneId) = WorkManagerDailyRecommendationScheduler(
        workManager = { workManager },
        settings = settings,
        clock = { CLOCK },
        zoneId = zoneId,
    )

    private fun activeInfos() = workManager.getWorkInfosByTag(DAILY_WORK_TAG).get()
        .filter {
            it.state == WorkInfo.State.ENQUEUED ||
                it.state == WorkInfo.State.BLOCKED ||
                it.state == WorkInfo.State.RUNNING
        }

    private fun instant(localDateTime: String): Long =
        LocalDateTime.parse(localDateTime).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        // 2026-11-29T07:00Z: the next 08:30 UTC is 90 minutes away.
        val CLOCK = LocalDateTime.of(2026, 11, 29, 7, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()
    }
}

private class FakeSettings(
    var storedSchedules: MutableList<LocalTime> = mutableListOf(LocalTime.of(8, 30)),
    var zone: String? = null,
) : DailyRecommendationSettingsStore {

    override fun isEnabled(): Boolean = true
    override fun setEnabled(enabled: Boolean) = Unit
    override fun shouldShowNotificationRationale(): Boolean = false
    override fun markNotificationRationaleShown() = Unit
    override fun isPermissionDenied(): Boolean = false
    override fun markPermissionDenied(denied: Boolean) = Unit

    override fun schedules(): List<LocalTime> = DailySchedulePolicy.normalize(storedSchedules)

    override fun setSchedules(schedules: List<LocalTime>) {
        storedSchedules = DailySchedulePolicy.normalizeForStorage(schedules).toMutableList()
    }

    override fun lastSyncedZoneId(): String? = zone
    override fun recordSyncedZoneId(zoneId: String) {
        zone = zoneId
    }
}

private class LegacyWorker(
    context: Context,
    params: WorkerParameters,
) : Worker(context, params) {
    override fun doWork(): Result = Result.success()
}
