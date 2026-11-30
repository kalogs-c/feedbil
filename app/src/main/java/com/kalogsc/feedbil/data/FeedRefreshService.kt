package com.kalogsc.feedbil.data

import android.database.sqlite.SQLiteException
import android.util.Log
import com.kalogsc.feedbil.data.remote.FeedArticleMapper
import com.kalogsc.feedbil.data.remote.FeedFetchResult
import com.kalogsc.feedbil.domain.model.Feed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Outcome of refreshing every stored feed once. */
data class RefreshSummary(
    val feedCount: Int,
    val newArticleCount: Int,
    val failures: List<FeedRefreshFailure>,
    /** New articles that survived retention; this is the number we announce. */
    val survivingNewArticleCount: Int = 0,
    /** Feeds that contributed those articles; the sync notifier resolves their tags. */
    val newArticleFeedIds: Set<Long> = emptySet(),
)

/** One feed that could not be refreshed, kept for the UI's details list. */
data class FeedRefreshFailure(
    val feedId: Long,
    val feedName: String,
    val reason: FeedRefreshError,
)

sealed interface FeedRefreshError {
    data class Fetch(val result: FeedFetchResult) : FeedRefreshError
    data object Storage : FeedRefreshError
    data object Unknown : FeedRefreshError
}

private data class FeedRefreshOutcome(
    val newArticleCount: Int,
    val survivingNewArticleCount: Int,
    val failure: FeedRefreshFailure?,
)

private sealed interface FeedFetchOutcome {
    data class Success(
        val result: FeedFetchResult.Success,
        val observedAt: Long,
    ) : FeedFetchOutcome

    data class Failure(val outcome: FeedRefreshOutcome) : FeedFetchOutcome
}

/**
 * Fetches every stored feed, stores new articles, applies retention, and records
 * the successful fetch time. This unit has no Android UI dependencies: the
 * article list calls it today, and a future background worker can call the same
 * method without changing storage or refresh code.
 *
 * A feed's failure is returned as a value and never stops other feeds. A process
 * level mutex prevents two triggers (for example, the automatic launch refresh
 * and a manual tap) from overlapping.
 */
class FeedRefreshService(
    private val feedRepository: FeedRepository,
    private val articleRepository: ArticleRepository,
    private val fetchFeed: suspend (String) -> FeedFetchResult,
    private val clock: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val maxConcurrentFetches: Int = 4,
    private val afterRetention: suspend () -> Unit = {},
) {
    private val refreshMutex = Mutex()

    suspend fun refreshAll(): RefreshSummary = withContext(ioDispatcher) {
        refreshMutex.withLock {
            val feeds = feedRepository.getAll()
            val semaphore = Semaphore(maxConcurrentFetches.coerceAtLeast(1))
            val fetchOutcomes = coroutineScope {
                feeds.map { feed ->
                    async { semaphore.withPermit { fetchOne(feed) } }
                }.awaitAll()
            }
            // Room commits are deliberately serial and in feed order. Network
            // completion order must not decide when the observed list changes.
            val outcomes = feeds.zip(fetchOutcomes).map { (feed, outcome) ->
                when (outcome) {
                    is FeedFetchOutcome.Success -> storeOne(feed, outcome)
                    is FeedFetchOutcome.Failure -> outcome.outcome
                }
            }

            // Cleanup is best-effort: a failed file deletion must not turn a
            // successful refresh into an error. Cancellation still propagates.
            try {
                afterRetention()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                Log.e(TAG, "Download cleanup failed", error)
            }

            RefreshSummary(
                feedCount = feeds.size,
                newArticleCount = outcomes.sumOf { it.newArticleCount },
                survivingNewArticleCount = outcomes.sumOf { it.survivingNewArticleCount },
                failures = outcomes.mapNotNull { it.failure },
                newArticleFeedIds = feeds.zip(outcomes)
                    .filter { (_, outcome) -> outcome.survivingNewArticleCount > 0 }
                    .map { (feed, _) -> feed.id }
                    .toSet(),
            )
        }
    }

    private suspend fun fetchOne(feed: Feed): FeedFetchOutcome = try {
        when (val result = fetchFeed(feed.url)) {
            is FeedFetchResult.Success -> FeedFetchOutcome.Success(result, clock())
            else -> FeedFetchOutcome.Failure(failed(feed, FeedRefreshError.Fetch(result)))
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        FeedFetchOutcome.Failure(failed(feed, storageOrUnknown(error)))
    }

    private suspend fun storeOne(
        feed: Feed,
        fetched: FeedFetchOutcome.Success,
    ): FeedRefreshOutcome = try {
        val articles = FeedArticleMapper.map(feed.id, fetched.result.items, fetched.observedAt)
        val stored = articleRepository.storeTracking(
            feedId = feed.id,
            articles = articles,
            chaptersByIdentity = fetched.result.chaptersByIdentity,
        )
        markFetched(feed.id, fetched.observedAt)
        FeedRefreshOutcome(
            newArticleCount = stored.insertedCount,
            survivingNewArticleCount = stored.survivingNewIds.size,
            failure = null,
        )
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        failed(feed, storageOrUnknown(error))
    }

    private fun failed(feed: Feed, reason: FeedRefreshError) = FeedRefreshOutcome(
        newArticleCount = 0,
        survivingNewArticleCount = 0,
        failure = FeedRefreshFailure(
            feedId = feed.id,
            feedName = feed.name,
            reason = reason,
        ),
    )

    private suspend fun markFetched(feedId: Long, fetchedAtEpochMillis: Long) {
        try {
            feedRepository.markFetched(feedId, fetchedAtEpochMillis)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            // The articles are stored; a missing timestamp is harmless and the
            // next successful refresh will fill it in.
        }
    }

    private fun storageOrUnknown(error: Exception): FeedRefreshError =
        if (error is SQLiteException) FeedRefreshError.Storage else FeedRefreshError.Unknown

    private companion object {
        const val TAG = "FeedRefreshService"
    }
}
