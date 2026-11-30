package com.kalogsc.feedbil.ai

import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchIndexCoordinatorTest {

    @Test
    fun `stops after the configured number of batches`() = runBlocking {
        var calls = 0
        val coordinator = SearchIndexCoordinator(
            fillBatch = {
                calls++
                EmbeddingCacheResult.Stored(it)
            },
            modelAvailable = { true },
            batchSize = 20,
            maxBatchesPerSession = 3,
        )

        coordinator.ensureIndexed()

        assertEquals(3, calls)
    }

    @Test
    fun `stops when nothing is left to index`() = runBlocking {
        var calls = 0
        val coordinator = SearchIndexCoordinator(
            fillBatch = {
                calls++
                if (calls == 1) EmbeddingCacheResult.Stored(20) else EmbeddingCacheResult.Skipped
            },
            modelAvailable = { true },
        )

        coordinator.ensureIndexed()

        assertEquals(2, calls)
    }

    @Test
    fun `stops on the first failure`() = runBlocking {
        var calls = 0
        val coordinator = SearchIndexCoordinator(
            fillBatch = {
                calls++
                if (calls == 1) {
                    EmbeddingCacheResult.Stored(20)
                } else {
                    EmbeddingCacheResult.Failed(EmbeddingFailure.INFERENCE_FAILED)
                }
            },
            modelAvailable = { true },
        )

        coordinator.ensureIndexed()

        assertEquals(2, calls)
    }

    @Test
    fun `does nothing without the model`() = runBlocking {
        var calls = 0
        val coordinator = SearchIndexCoordinator(
            fillBatch = {
                calls++
                EmbeddingCacheResult.Stored(it)
            },
            modelAvailable = { false },
        )

        coordinator.ensureIndexed()

        assertEquals(0, calls)
    }

    @Test
    fun `a session with nothing left makes later calls cheap until forced`() = runBlocking {
        var calls = 0
        val coordinator = SearchIndexCoordinator(
            fillBatch = {
                calls++
                EmbeddingCacheResult.Skipped
            },
            modelAvailable = { true },
        )

        coordinator.ensureIndexed()
        coordinator.ensureIndexed()
        assertEquals(1, calls)

        coordinator.ensureIndexed(force = true)
        assertEquals(2, calls)
    }

    @Test
    fun `a missing and restored model starts a fresh session`() = runBlocking {
        var calls = 0
        var available = true
        val coordinator = SearchIndexCoordinator(
            fillBatch = {
                calls++
                EmbeddingCacheResult.Skipped
            },
            modelAvailable = { available },
        )

        coordinator.ensureIndexed()
        assertEquals(1, calls)

        available = false
        coordinator.ensureIndexed()
        available = true
        coordinator.ensureIndexed()

        assertEquals(2, calls)
    }

    @Test
    fun `a second session is skipped while one is running`() = runBlocking {
        var calls = 0
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val coordinator = SearchIndexCoordinator(
            fillBatch = {
                calls++
                gate.await()
                EmbeddingCacheResult.Stored(it)
            },
            modelAvailable = { true },
            maxBatchesPerSession = 1,
        )

        val first = launch { coordinator.ensureIndexed() }
        while (calls == 0) kotlinx.coroutines.yield()

        coordinator.ensureIndexed()

        assertEquals(1, calls)
        gate.complete(Unit)
        first.join()
    }
}
