package com.kalogsc.feedbil.data.recommendation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.kalogsc.feedbil.domain.recommendation.DailyFailureReason
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.DailySkipReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationWorkerTest {

    private lateinit var context: Context

    private val ready = DailyRecommendationResult.Ready(42L, "Pode interessar.", 0.9)
    private var outcome: suspend () -> DailyRecommendationResult = { ready }
    private var deliverResult = true
    private var throwOnDeliver = false
    private var enabled = true
    private var canPost = true
    private var runs = 0
    private val scheduleStore = FakeGenerationStore(generation = 1L)
    private val delivered = mutableListOf<DailyRecommendationResult>()
    private val scheduledDelays = mutableListOf<Long>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        delivered.clear()
        scheduledDelays.clear()
        outcome = { ready }
        deliverResult = true
        throwOnDeliver = false
        enabled = true
        canPost = true
        runs = 0
        scheduleStore.generation = 1L
    }

    @Test
    fun `a ready result is delivered and reschedules for the next 08h30`() = runBlocking {
        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(listOf(ready), delivered)
        assertEquals(listOf(90 * MINUTE), scheduledDelays)
    }

    @Test
    fun `a ready result whose delivery fails gets a same-day retry`() = runBlocking {
        deliverResult = false

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(listOf(30 * MINUTE), scheduledDelays)
    }

    @Test
    fun `a retryable skip is not delivered and gets a same-day retry`() = runBlocking {
        outcome = { DailyRecommendationResult.Skipped(DailySkipReason.NO_CANDIDATES) }

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertTrue(delivered.isEmpty())
        assertEquals(listOf(30 * MINUTE), scheduledDelays)
    }

    @Test
    fun `a terminal skip reschedules for the next day only`() = runBlocking {
        outcome = { DailyRecommendationResult.Skipped(DailySkipReason.ALREADY_PROCESSED_TODAY) }

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertTrue(delivered.isEmpty())
        assertEquals(listOf(90 * MINUTE), scheduledDelays)
    }

    @Test
    fun `a failure reschedules a same-day retry without a notification`() = runBlocking {
        outcome = { DailyRecommendationResult.Failed(DailyFailureReason.INFERENCE_FAILED) }

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertTrue(delivered.isEmpty())
        assertEquals(listOf(30 * MINUTE), scheduledDelays)
    }

    @Test
    fun `a thrown run still succeeds and reschedules`() = runBlocking {
        outcome = { error("offline") }

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(listOf(30 * MINUTE), scheduledDelays)
    }

    @Test
    fun `a thrown delivery still succeeds and reschedules`() = runBlocking {
        throwOnDeliver = true

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(listOf(30 * MINUTE), scheduledDelays)
    }

    @Test
    fun `a disabled worker does not run or resurrect its chain`() = runBlocking {
        enabled = false

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(0, runs)
        assertTrue(scheduledDelays.isEmpty())
    }

    @Test
    fun `a blocked notification gate skips inference but keeps the chain`() = runBlocking {
        canPost = false

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(0, runs)
        assertTrue(delivered.isEmpty())
        assertEquals(listOf(90 * MINUTE), scheduledDelays)
    }

    @Test
    fun `cancellation propagates and does not schedule a successor`() = runBlocking {
        outcome = { throw CancellationException("disabled") }

        val thrown = runCatching { runWorker() }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        assertTrue(scheduledDelays.isEmpty())
    }

    @Test
    fun `a worker from a replaced chain does not append a successor`() = runBlocking {
        scheduleStore.generation = 2L

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertTrue(scheduledDelays.isEmpty())
    }

    private suspend fun runWorker(): ListenableWorker.Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = DailyRecommendationWorker(
                context = appContext,
                params = workerParameters,
                run = { runs++; outcome() },
                deliver = { result ->
                    delivered.add(result)
                    if (throwOnDeliver) error("post failed")
                    deliverResult
                },
                scheduler = object : DailyRecommendationScheduler {
                    override fun scheduleIfNeeded() = Unit
                    override fun scheduleOnEnable() = Unit
                    override fun scheduleNext(delayMillis: Long, generation: Long) {
                        scheduledDelays.add(delayMillis)
                    }
                    override fun cancel() = Unit
                },
                scheduleStore = scheduleStore,
                isEnabled = { enabled },
                hasNotificationPermission = { canPost },
                clock = { NOW },
                zoneId = ZoneOffset.UTC,
            )
        }
        val worker = TestListenableWorkerBuilder<DailyRecommendationWorker>(context)
            .setInputData(workDataOf(DAILY_GENERATION_KEY to 1L))
            .setWorkerFactory(factory)
            .build()
        return worker.doWork()
    }

    private companion object {
        // 07:00 UTC: a normal run targets 08h30 (90 min), a retry 30 min.
        val NOW = LocalDateTime.of(2026, 11, 29, 7, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()
        const val MINUTE = 60_000L
    }
}

private class FakeGenerationStore(var generation: Long) : DailyRecommendationScheduleStore {
    override fun record(zoneId: ZoneId, targetEpochMillis: Long) = Unit

    override fun matches(zoneId: ZoneId): Boolean = false

    override fun targetEpochMillis(): Long? = null

    override fun generation(): Long = generation

    override fun bumpGeneration(): Long = ++generation
}
