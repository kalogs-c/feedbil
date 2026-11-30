package com.kalogsc.feedbil.data.recommendation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class WorkManagerDailyRecommendationSchedulerTest {

    private lateinit var context: Context
    private lateinit var workManager: WorkManager
    private lateinit var store: FakeScheduleStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
        store = FakeScheduleStore()
    }

    @Test
    fun `repeated app starts keep a single chain`() {
        val scheduler = scheduler(ZoneOffset.UTC)

        scheduler.scheduleIfNeeded()
        scheduler.scheduleIfNeeded()

        assertEquals(1, infos().size)
    }

    @Test
    fun `a finished run appends exactly one successor`() {
        val scheduler = scheduler(ZoneOffset.UTC)

        scheduler.scheduleIfNeeded()
        scheduler.scheduleNext(60_000L, store.generation())

        assertEquals(2, infos().size)
    }

    @Test
    fun `cancelling removes the chain`() {
        val scheduler = scheduler(ZoneOffset.UTC)
        scheduler.scheduleIfNeeded()
        assertEquals(1, infos().size)

        scheduler.cancel()

        assertTrue(infos().isNotEmpty())
        assertTrue(infos().all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun `re-enabling replaces the chain with a fresh generation`() {
        val scheduler = scheduler(ZoneOffset.UTC)
        scheduler.scheduleIfNeeded()
        val previous = store.generation()

        scheduler.scheduleOnEnable()

        assertEquals(1, infos().size)
        assertTrue(store.generation() > previous)
    }

    @Test
    fun `a timezone change replaces the chain and records the new zone`() {
        scheduler(ZoneOffset.UTC).scheduleIfNeeded()

        scheduler(ZoneId.of("America/Sao_Paulo")).scheduleIfNeeded()

        assertEquals(1, infos().size)
        assertEquals("America/Sao_Paulo", store.zone)
    }

    private fun scheduler(zoneId: ZoneId) = WorkManagerDailyRecommendationScheduler(
        workManager = { workManager },
        store = store,
        clock = {
            LocalDateTime.of(2026, 11, 29, 7, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        },
        zoneId = zoneId,
    )

    private fun infos() = workManager.getWorkInfosByTag(DAILY_WORK_NAME).get()
}

private class FakeScheduleStore : DailyRecommendationScheduleStore {
    var zone: String? = null
        private set
    var offset: Int = Int.MIN_VALUE
        private set
    private var generationValue: Long = 0L

    override fun record(zoneId: ZoneId, epochMillis: Long) {
        zone = zoneId.id
        offset = Instant.ofEpochMilli(epochMillis).atZone(zoneId).offset.totalSeconds
    }

    override fun matches(zoneId: ZoneId, epochMillis: Long): Boolean =
        zone == zoneId.id &&
            offset == Instant.ofEpochMilli(epochMillis).atZone(zoneId).offset.totalSeconds

    override fun generation(): Long = generationValue

    override fun bumpGeneration(): Long = ++generationValue
}
