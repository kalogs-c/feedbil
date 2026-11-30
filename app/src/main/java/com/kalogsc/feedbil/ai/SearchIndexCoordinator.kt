package com.kalogsc.feedbil.ai

import kotlinx.coroutines.sync.Mutex

/**
 * Fills the embedding cache in bounded batches so semantic search improves
 * without blocking the UI. Only one session may run at a time; a second caller
 * returns immediately instead of queueing duplicate work.
 *
 * Every batch is already capped by the cache service, and a session stops on
 * the first skip (nothing left) or failure (missing model, invalid output).
 * After a session finds nothing to do, later calls are cheap no-ops until
 * [ensureIndexed] is called with [force] (for example after a refresh) or the
 * model becomes unavailable and is later restored.
 */
class SearchIndexCoordinator(
    private val fillBatch: suspend (Int) -> EmbeddingCacheResult,
    private val modelAvailable: () -> Boolean,
    private val batchSize: Int = 10,
    private val maxBatchesPerSession: Int = 6,
) {
    init {
        require(batchSize > 0) { "batchSize must be positive" }
        require(maxBatchesPerSession > 0) { "maxBatchesPerSession must be positive" }
    }

    private val mutex = Mutex()
    private var completedWithNothingPending = false

    suspend fun ensureIndexed(force: Boolean = false) {
        if (!modelAvailable()) {
            // A model restored later must be able to start a fresh session.
            completedWithNothingPending = false
            return
        }
        if (!force && completedWithNothingPending) return
        if (!mutex.tryLock()) return
        try {
            completedWithNothingPending = false
            repeat(maxBatchesPerSession) {
                when (fillBatch(batchSize)) {
                    is EmbeddingCacheResult.Stored -> Unit
                    EmbeddingCacheResult.Skipped -> {
                        completedWithNothingPending = true
                        return
                    }
                    is EmbeddingCacheResult.Failed -> return
                }
            }
        } finally {
            mutex.unlock()
        }
    }
}
