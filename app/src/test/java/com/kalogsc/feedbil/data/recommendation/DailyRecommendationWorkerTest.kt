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
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationWorkerTest {

    private lateinit var context: Context

    private val ready = DailyRecommendationResult.Ready(42L, "Pode interessar.", 0.9)
    private var now = instant("2026-11-29T08:30")
    private var schedules = mutableListOf(LocalTime.of(8, 30))
    private var outcome: suspend (Long, Long) -> DailyRecommendationResult = { _, _ -> ready }
    private var deliverResult = true
    private var throwOnDeliver = false
    private var enabled = true
    private var canPost = true
    private var runs = 0
    private val delivered = mutableListOf<DailyRecommendationResult>()
    private val enqueued = mutableListOf<Enqueued>()
    private var onRun: (suspend () -> Unit)? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        now = instant("2026-11-29T08:30")
        schedules = mutableListOf(LocalTime.of(8, 30))
        outcome = { _, _ -> ready }
        deliverResult = true
        throwOnDeliver = false
        enabled = true
        canPost = true
        runs = 0
        onRun = null
        delivered.clear()
        enqueued.clear()
    }

    @Test
    fun `a ready result is delivered and schedules the next occurrence`() = runBlocking {
        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(listOf(ready), delivered)
        assertEquals(1, enqueued.size)
        assertEquals(SLOT, enqueued.single().slotMinutes)
        assertEquals(instant("2026-11-30T08:30"), enqueued.single().slotTarget)
        assertEquals(enqueued.single().slotTarget, enqueued.single().attemptTarget)
    }

    @Test
    fun `a first attempt passes the slot window to the service`() = runBlocking {
        var seenSlotTarget = 0L
        var seenSlotEnd = 0L
        outcome = { slotTarget, slotEnd ->
            seenSlotTarget = slotTarget
            seenSlotEnd = slotEnd
            ready
        }

        runWorker()

        assertEquals(instant("2026-11-29T08:30"), seenSlotTarget)
        assertEquals(instant("2026-11-30T08:30"), seenSlotEnd)
    }

    @Test
    fun `a ready result whose delivery fails gets a grid-aligned retry`() = runBlocking {
        now = instant("2026-11-29T09:00")
        deliverResult = false

        val result = runWorker(attemptTarget = now)

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(1, enqueued.size)
        assertEquals(instant("2026-11-29T09:30"), enqueued.single().attemptTarget)
        assertEquals(instant("2026-11-29T08:30"), enqueued.single().slotTarget)
    }

    @Test
    fun `a run finishing at 08h31 retries at 09h00 rather than 09h01`() = runBlocking {
        now = instant("2026-11-29T08:31")
        outcome = { _, _ -> DailyRecommendationResult.Skipped(DailySkipReason.NO_CANDIDATES) }

        runWorker()

        assertEquals(instant("2026-11-29T09:00"), enqueued.single().attemptTarget)
    }

    @Test
    fun `a terminal skip schedules only the next occurrence`() = runBlocking {
        outcome = { _, _ ->
            DailyRecommendationResult.Skipped(DailySkipReason.ALREADY_PROCESSED_FOR_SLOT)
        }

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertTrue(delivered.isEmpty())
        assertEquals(instant("2026-11-30T08:30"), enqueued.single().slotTarget)
    }

    @Test
    fun `a failure retries on the grid without a notification`() = runBlocking {
        now = instant("2026-11-29T09:10")
        outcome = { _, _ -> DailyRecommendationResult.Failed(DailyFailureReason.INFERENCE_FAILED) }

        runWorker(attemptTarget = instant("2026-11-29T09:00"))

        assertTrue(delivered.isEmpty())
        assertEquals(instant("2026-11-29T09:30"), enqueued.single().attemptTarget)
    }

    @Test
    fun `a thrown run still succeeds and retries`() = runBlocking {
        outcome = { _, _ -> error("offline") }

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(instant("2026-11-29T09:00"), enqueued.single().attemptTarget)
    }

    @Test
    fun `a thrown delivery still succeeds and retries`() = runBlocking {
        throwOnDeliver = true

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(instant("2026-11-29T09:00"), enqueued.single().attemptTarget)
    }

    @Test
    fun `a disabled worker does not run or resurrect its chain`() = runBlocking {
        enabled = false

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(0, runs)
        assertTrue(enqueued.isEmpty())
    }

    @Test
    fun `a blocked notification gate skips inference and schedules the next occurrence`() =
        runBlocking {
            canPost = false

            val result = runWorker()

            assertTrue(result is ListenableWorker.Result.Success)
            assertEquals(0, runs)
            assertTrue(delivered.isEmpty())
            assertEquals(instant("2026-11-30T08:30"), enqueued.single().slotTarget)
        }

    @Test
    fun `cancellation propagates and does not schedule a successor`() = runBlocking {
        outcome = { _, _ -> throw CancellationException("disabled") }

        val thrown = runCatching { runWorker() }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        assertTrue(enqueued.isEmpty())
    }

    @Test
    fun `a removed slot does not run and gets no successor`() = runBlocking {
        schedules = mutableListOf(LocalTime.of(20, 0))

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(0, runs)
        assertTrue(enqueued.isEmpty())
    }

    @Test
    fun `a slot removed during the run is not delivered and gets no successor`() = runBlocking {
        onRun = { schedules.clear() }

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertTrue(delivered.isEmpty())
        assertTrue(enqueued.isEmpty())
    }

    @Test
    fun `a first attempt delayed past 2h30 is skipped`() = runBlocking {
        now = instant("2026-11-29T11:30")

        runWorker()

        assertEquals(0, runs)
        assertEquals(instant("2026-11-30T08:30"), enqueued.single().slotTarget)
    }

    @Test
    fun `a retry after its deadline is skipped`() = runBlocking {
        schedules = mutableListOf(LocalTime.of(8, 30), LocalTime.of(11, 0))
        now = instant("2026-11-29T10:31")

        runWorker(attemptTarget = instant("2026-11-29T10:30"))

        assertEquals(0, runs)
        assertEquals(instant("2026-11-30T08:30"), enqueued.single().slotTarget)
    }

    @Test
    fun `an attempt that starts at the next slot is skipped`() = runBlocking {
        schedules = mutableListOf(LocalTime.of(8, 30), LocalTime.of(9, 0))
        now = instant("2026-11-29T09:00")

        runWorker()

        assertEquals(0, runs)
        assertEquals(instant("2026-11-30T08:30"), enqueued.single().slotTarget)
    }

    @Test
    fun `a 23h30 slot can retry after midnight with its original target`() = runBlocking {
        schedules = mutableListOf(LocalTime.of(23, 30), LocalTime.of(8, 30))
        val slotTarget = instant("2026-11-29T23:30")
        now = instant("2026-11-30T00:10")
        var seenSlotTarget = 0L
        outcome = { target, _ ->
            seenSlotTarget = target
            DailyRecommendationResult.Skipped(DailySkipReason.NO_CANDIDATES)
        }

        runWorker(slotTarget = slotTarget, attemptTarget = slotTarget)

        assertEquals(slotTarget, seenSlotTarget)
        assertEquals(slotTarget, enqueued.single().slotTarget)
        assertEquals(instant("2026-11-30T00:30"), enqueued.single().attemptTarget)
    }

    @Test
    fun `an attempt before its slot target does not run or record`() = runBlocking {
        now = instant("2026-11-29T08:29")

        val result = runWorker()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(0, runs)
        assertTrue(enqueued.isEmpty())
    }

    @Test
    fun `a zone change during the run leaves the successor to the sync`() = runBlocking {
        val result = runWorker(currentZone = { ZoneId.of("America/Sao_Paulo") })

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(listOf(ready), delivered)
        assertTrue(enqueued.isEmpty())
    }

    @Test
    fun `legacy work without slot inputs exits without running`() = runBlocking {
        val result = runWorker(withInputs = false)

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(0, runs)
        assertTrue(enqueued.isEmpty())
    }

    private suspend fun runWorker(
        slotTarget: Long = instant("2026-11-29T08:30"),
        attemptTarget: Long = slotTarget,
        withInputs: Boolean = true,
        currentZone: () -> ZoneId = { ZoneOffset.UTC },
    ): ListenableWorker.Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = DailyRecommendationWorker(
                context = appContext,
                params = workerParameters,
                run = { target, end ->
                    runs++
                    onRun?.invoke()
                    outcome(target, end)
                },
                deliver = { result ->
                    delivered.add(result)
                    if (throwOnDeliver) error("post failed")
                    deliverResult
                },
                scheduler = object : DailyRecommendationScheduler {
                    override fun sync() = Unit
                    override fun enqueue(
                        slotMinutes: Int,
                        slotTargetEpochMillis: Long,
                        attemptTargetEpochMillis: Long,
                    ) {
                        enqueued += Enqueued(
                            slotMinutes,
                            slotTargetEpochMillis,
                            attemptTargetEpochMillis,
                        )
                    }
                    override fun cancelAll() = Unit
                },
                schedules = { schedules.toList() },
                isEnabled = { enabled },
                canPostNotifications = { canPost },
                clock = { now },
                zoneId = ZoneOffset.UTC,
                currentZoneId = currentZone,
            )
        }
        val builder = TestListenableWorkerBuilder<DailyRecommendationWorker>(context)
            .setWorkerFactory(factory)
        if (withInputs) {
            builder.setInputData(
                workDataOf(
                    DAILY_SLOT_MINUTES_KEY to SLOT,
                    DAILY_SLOT_TARGET_KEY to slotTarget,
                    DAILY_ATTEMPT_TARGET_KEY to attemptTarget,
                ),
            )
        }
        return builder.build().doWork()
    }

    private data class Enqueued(
        val slotMinutes: Int,
        val slotTarget: Long,
        val attemptTarget: Long,
    )

    private companion object {
        const val SLOT = 8 * 60 + 30

        fun instant(localDateTime: String): Long =
            LocalDateTime.parse(localDateTime).toInstant(ZoneOffset.UTC).toEpochMilli()
    }
}
