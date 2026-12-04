package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.ai.ArticleSummarizer
import com.kalogsc.feedbil.ai.EmbeddingCacheResult
import com.kalogsc.feedbil.ai.EmbeddingFailure
import com.kalogsc.feedbil.ai.SummaryError
import com.kalogsc.feedbil.ai.SummaryInput
import com.kalogsc.feedbil.ai.SummaryResult
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleEmbedding
import com.kalogsc.feedbil.domain.model.PlaybackPosition
import com.kalogsc.feedbil.domain.model.Recommendation
import com.kalogsc.feedbil.domain.recommendation.DailyFailureReason
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.DailySkipReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationServiceTest {

    private var now = Instant.parse("2026-11-29T09:00:00Z").toEpochMilli()
    private var articles = emptyList<Article>()
    private var vectors = emptyList<ArticleEmbedding>()
    private var history = emptyList<Recommendation>()
    private var positions = emptyList<PlaybackPosition>()
    private var names = mapOf(1L to "Tecnologia")
    private var embeddingResult: EmbeddingCacheResult = EmbeddingCacheResult.Skipped
    private var hasModel = true
    private var refreshError: Exception? = null
    private var refreshDelayMs = 0L
    private var refreshTimeout = 30_000L
    private var missingArticleIds = emptySet<Long>()
    private val recorded = mutableListOf<Recommendation>()
    private val deletedRecommendations = mutableListOf<Long>()
    private var refreshCalls = 0

    private fun service(
        summarizer: FakeSummarizer = FakeSummarizer(),
    ) = DailyRecommendationService(
        refresh = {
            refreshCalls++
            refreshDelayMs.takeIf { it > 0 }?.let { delay(it) }
            refreshError?.let { throw it }
        },
        articles = { articles },
        article = { id ->
            if (id in missingArticleIds) {
                null
            } else {
                articles.firstOrNull { it.id == id }
            }
        },
        vectors = { vectors },
        recommendations = { history },
        playbackPositions = { positions },
        feedNames = { names },
        record = {
            recorded += it
            history = history + it
        },
        delete = { id ->
            deletedRecommendations += id
            history = history.filterNot { it.articleId == id }
        },
        ensureEmbeddings = { embeddingResult },
        summarizer = summarizer,
        hasSummaryModel = { hasModel },
        clock = { now },
        refreshTimeoutMillis = refreshTimeout,
    )

    private fun article(
        id: Long,
        feedId: Long = 1L,
        title: String = "Artigo $id",
        html: String = longHtml(),
        publishedAt: Long = now - HOUR_MS,
        lastReadAt: Long? = null,
    ) = Article(
        id = id,
        feedId = feedId,
        guid = null,
        link = "https://example.com/$id",
        title = title,
        description = null,
        contentHtml = html,
        author = null,
        publishedAt = publishedAt,
        lastReadAt = lastReadAt,
    )

    private fun longHtml() = "<p>${"Notícia local sobre tecnologia, IA e cidades. ".repeat(20)}</p>"

    private fun ready(result: DailyRecommendationResult): DailyRecommendationResult.Ready {
        assertTrue(result is DailyRecommendationResult.Ready)
        return result as DailyRecommendationResult.Ready
    }

    private fun skipped(result: DailyRecommendationResult): DailySkipReason {
        assertTrue(result is DailyRecommendationResult.Skipped)
        return (result as DailyRecommendationResult.Skipped).reason
    }

    private fun failed(result: DailyRecommendationResult): DailyFailureReason {
        assertTrue(result is DailyRecommendationResult.Failed)
        return (result as DailyRecommendationResult.Failed).reason
    }

    private fun run(
        summarizer: FakeSummarizer = FakeSummarizer(),
        slotTarget: Long = SLOT_TARGET,
        slotEnd: Long = SLOT_END,
    ) = runBlocking { service(summarizer).run(slotTarget, slotEnd) }

    private fun pending(
        articleId: Long,
        selectedAt: Long = SLOT_TARGET + MINUTE_MS,
        explanation: String? = "Pode interessar pelo tema.",
        deliveredAt: Long? = null,
        openedAt: Long? = null,
    ) = Recommendation(
        articleId = articleId,
        selectedAt = selectedAt,
        explanation = explanation,
        score = 0.88,
        deliveredAt = deliveredAt,
        openedAt = openedAt,
    )

    private fun coldFixture() {
        articles = listOf(article(1L))
    }

    private fun twoArticleFixture() {
        articles = listOf(article(1L), article(2L))
    }

    private fun warmFixtureWithOffTopicCandidate() {
        val read = (1L..3L).map { article(it, lastReadAt = now - HOUR_MS) }
        val candidate = article(
            id = 4L,
            publishedAt = now - 30L * DAY_MS,
        )
        articles = read + candidate
        vectors = articles.map {
            ArticleEmbedding(
                articleId = it.id,
                modelId = "model",
                dimension = 2,
                vector = if (it.id == candidate.id) floatArrayOf(-1f, 0f) else floatArrayOf(1f, 0f),
                createdAt = now,
            )
        }
    }

    @Test
    fun `cold start selects an article and persists it pending`() = runBlocking {
        coldFixture()
        val summarizer = FakeSummarizer()

        val result = ready(service(summarizer).run(SLOT_TARGET, SLOT_END))

        assertEquals(1L, result.articleId)
        assertEquals("Pode interessar pelo tema.", result.body)
        assertTrue(result.score >= 0.70)
        assertEquals(1, recorded.size)
        assertEquals(result.articleId, recorded.single().articleId)
        assertEquals(result.body, recorded.single().explanation)
        assertEquals(null, recorded.single().deliveredAt)
        assertEquals(now, recorded.single().selectedAt)
        assertEquals(1, refreshCalls)
        assertEquals(1, summarizer.calls)
        assertTrue(deletedRecommendations.isEmpty())
    }

    @Test
    fun `a pending selection is recovered without ranking`() = runBlocking {
        coldFixture()
        history = listOf(pending(articleId = 1L))
        val summarizer = FakeSummarizer()

        val result = ready(service(summarizer).run(SLOT_TARGET, SLOT_END))

        assertEquals(1L, result.articleId)
        assertEquals("Pode interessar pelo tema.", result.body)
        assertEquals(0.88, result.score, 0.0001)
        assertTrue(recorded.isEmpty())
        assertEquals(0, summarizer.calls)
        assertEquals(0, refreshCalls)
    }

    @Test
    fun `a delivered selection blocks its own slot`() = runBlocking {
        coldFixture()
        history = listOf(pending(articleId = 1L, deliveredAt = SLOT_TARGET + MINUTE_MS))
        val summarizer = FakeSummarizer()

        assertEquals(
            DailySkipReason.ALREADY_PROCESSED_FOR_SLOT,
            skipped(service(summarizer).run(SLOT_TARGET, SLOT_END)),
        )
        assertEquals(0, summarizer.calls)
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `an opened selection blocks its own slot`() = runBlocking {
        coldFixture()
        history = listOf(pending(articleId = 1L, openedAt = SLOT_TARGET + MINUTE_MS))

        assertEquals(
            DailySkipReason.ALREADY_PROCESSED_FOR_SLOT,
            skipped(service().run(SLOT_TARGET, SLOT_END)),
        )
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a previous slot's delivered selection does not block the next slot`() = runBlocking {
        twoArticleFixture()
        history = listOf(
            pending(articleId = 1L, deliveredAt = SLOT_TARGET + MINUTE_MS),
        )
        val nextSlotTarget = Instant.parse("2026-11-29T11:00:00Z").toEpochMilli()
        now = Instant.parse("2026-11-29T11:05:00Z").toEpochMilli()

        val result = ready(service().run(nextSlotTarget, SLOT_END + 3 * HOUR_MS))

        assertEquals(2L, result.articleId)
        assertEquals(1, recorded.size)
    }

    @Test
    fun `a previous slot's pending selection is not recovered by a later slot`() = runBlocking {
        twoArticleFixture()
        val nextSlotTarget = Instant.parse("2026-11-29T11:00:00Z").toEpochMilli()
        history = listOf(pending(articleId = 1L, selectedAt = nextSlotTarget - HOUR_MS))
        now = Instant.parse("2026-11-29T11:05:00Z").toEpochMilli()

        val result = ready(service().run(nextSlotTarget, SLOT_END + 3 * HOUR_MS))

        assertEquals(2L, result.articleId)
        assertEquals(1, recorded.size)
        assertTrue(deletedRecommendations.isEmpty())
    }

    @Test
    fun `a pending row whose article was read is retired and reranked`() = runBlocking {
        articles = listOf(
            article(1L, lastReadAt = now - HOUR_MS),
            article(2L),
        )
        history = listOf(pending(articleId = 1L))

        val result = ready(service().run(SLOT_TARGET, SLOT_END))

        assertEquals(listOf(1L), deletedRecommendations)
        assertEquals(2L, result.articleId)
        assertEquals(1, recorded.size)
    }

    @Test
    fun `a pending row whose article was deleted is retired and reranked`() = runBlocking {
        twoArticleFixture()
        history = listOf(pending(articleId = 1L))
        missingArticleIds = setOf(1L)
        articles = listOf(article(2L))

        val result = ready(service().run(SLOT_TARGET, SLOT_END))

        assertEquals(listOf(1L), deletedRecommendations)
        assertEquals(2L, result.articleId)
        assertEquals(1, recorded.size)
    }

    @Test
    fun `a pending row without an explanation is not recovered`() = runBlocking {
        twoArticleFixture()
        history = listOf(pending(articleId = 1L, explanation = "  "))

        val result = ready(service().run(SLOT_TARGET, SLOT_END))

        assertEquals(2L, result.articleId)
        assertEquals(1, recorded.size)
        assertTrue(deletedRecommendations.isEmpty())
    }

    @Test
    fun `two concurrent runs cannot record twice`() = runBlocking {
        coldFixture()
        val service = service()

        val results = coroutineScope {
            listOf(
                async { service.run(SLOT_TARGET, SLOT_END) },
                async { service.run(SLOT_TARGET, SLOT_END) },
            ).awaitAll()
        }

        assertEquals(1, recorded.size)
        assertTrue(results.all { it is DailyRecommendationResult.Ready })
        assertEquals(1L, ready(results.first()).articleId)
        assertEquals(1, results.map { ready(it).articleId }.distinct().size)
    }

    @Test
    fun `a pending row at the next slot boundary belongs to the next slot`() = runBlocking {
        twoArticleFixture()
        history = listOf(pending(articleId = 1L, selectedAt = SLOT_END))
        now = SLOT_END + MINUTE_MS

        val result = ready(service().run(SLOT_TARGET, SLOT_END))

        assertEquals(2L, result.articleId)
        assertEquals(1, recorded.size)
        assertTrue(deletedRecommendations.isEmpty())
    }

    @Test
    fun `a pending row older than the retry window is retired`() = runBlocking {
        coldFixture()
        history = listOf(pending(articleId = 1L, selectedAt = now - 151 * MINUTE_MS))

        val result = ready(service().run(SLOT_TARGET, SLOT_END))

        assertEquals(listOf(1L), deletedRecommendations)
        assertEquals(1L, result.articleId)
        assertEquals(1, recorded.size)
    }

    @Test
    fun `an attempt keeps the start time captured before waiting for the mutex`() = runBlocking {
        coldFixture()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var refreshCalls = 0
        var embeddingCalls = 0
        val service = DailyRecommendationService(
            refresh = {
                refreshCalls++
                if (refreshCalls == 1) {
                    started.complete(Unit)
                    release.await()
                }
            },
            articles = { articles },
            article = { id -> articles.firstOrNull { it.id == id } },
            vectors = { vectors },
            recommendations = { history },
            playbackPositions = { positions },
            feedNames = { names },
            record = {
                recorded += it
                history = history + it
            },
            delete = { id ->
                deletedRecommendations += id
                history = history.filterNot { it.articleId == id }
            },
            ensureEmbeddings = {
                if (embeddingCalls++ == 0) {
                    EmbeddingCacheResult.Failed(EmbeddingFailure.INFERENCE_FAILED)
                } else {
                    EmbeddingCacheResult.Skipped
                }
            },
            summarizer = FakeSummarizer(),
            hasSummaryModel = { true },
            clock = { now },
        )

        now = SLOT_TARGET
        val first = async(Dispatchers.Default) { service.run(SLOT_TARGET, SLOT_END) }
        started.await()

        now = SLOT_TARGET + 10 * MINUTE_MS
        val secondStart = now
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            service.run(SLOT_TARGET, SLOT_END)
        }

        now = SLOT_TARGET + 20 * MINUTE_MS
        release.complete(Unit)
        awaitAll(first, second)

        assertEquals(1, recorded.size)
        assertEquals(secondStart, recorded.single().selectedAt)
    }

    @Test
    fun `all read articles skip`() = runBlocking {
        articles = listOf(article(1L, lastReadAt = now - HOUR_MS))

        assertEquals(DailySkipReason.ALL_READ, skipped(run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `articles without enough text skip`() = runBlocking {
        articles = listOf(article(1L, html = "<p>Curto</p>"))

        assertEquals(DailySkipReason.INSUFFICIENT_TEXT, skipped(run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a weak warm-profile match falls below the threshold`() = runBlocking {
        warmFixtureWithOffTopicCandidate()

        assertEquals(DailySkipReason.BELOW_THRESHOLD, skipped(run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a refresh failure still ranks stored articles`() = runBlocking {
        coldFixture()
        refreshError = IOException("offline")

        assertEquals(1L, ready(run()).articleId)
        assertEquals(1, recorded.size)
    }

    @Test
    fun `a slow refresh times out and stored articles are used`() = runBlocking {
        coldFixture()
        refreshDelayMs = 5_000L
        refreshTimeout = 10L

        assertEquals(1L, ready(run()).articleId)
        assertEquals(1, recorded.size)
    }

    @Test
    fun `an embedding failure creates no deliverable recommendation`() = runBlocking {
        coldFixture()
        embeddingResult = EmbeddingCacheResult.Failed(EmbeddingFailure.INFERENCE_FAILED)

        assertEquals(DailyFailureReason.EMBEDDING_FAILED, failed(run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `an inference failure creates no deliverable recommendation`() = runBlocking {
        coldFixture()
        val summarizer = FakeSummarizer(
            listOf(SummaryResult.Failure(SummaryError.INFERENCE_FAILED)),
        )

        assertEquals(DailyFailureReason.INFERENCE_FAILED, failed(run(summarizer)))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `an empty explanation skips the slot`() = runBlocking {
        coldFixture()
        val summarizer = FakeSummarizer(listOf(SummaryResult.Success("   ")))

        assertEquals(DailySkipReason.NO_EXPLANATION, skipped(run(summarizer)))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a missing summary model is never downloaded implicitly`() = runBlocking {
        coldFixture()
        hasModel = false
        val summarizer = FakeSummarizer()

        assertEquals(
            DailySkipReason.SUMMARY_MODEL_UNAVAILABLE,
            skipped(run(summarizer)),
        )
        assertEquals(0, summarizer.calls)
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `an article deleted after ranking is not persisted`() = runBlocking {
        coldFixture()
        missingArticleIds = setOf(1L)

        assertEquals(DailySkipReason.ARTICLE_UNAVAILABLE, skipped(run()))
        assertTrue(recorded.isEmpty())
    }

    private class FakeSummarizer(
        private val results: List<SummaryResult> = listOf(
            SummaryResult.InProgress("Pode interessar"),
            SummaryResult.Success("Pode interessar pelo tema."),
        ),
    ) : ArticleSummarizer {
        var calls = 0

        override fun summarize(input: SummaryInput): Flow<SummaryResult> = flow {
            calls++
            results.forEach { emit(it) }
        }
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 86_400_000L

        val SLOT_TARGET = Instant.parse("2026-11-29T08:30:00Z").toEpochMilli()
        val SLOT_END = Instant.parse("2026-11-29T11:00:00Z").toEpochMilli()
    }
}
