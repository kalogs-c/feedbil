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
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationDayStore
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.DailyRunState
import com.kalogsc.feedbil.domain.recommendation.DailySkipReason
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
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationServiceTest {

    private var zoneId: ZoneId = ZoneId.of("UTC")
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
    private var deletedIds = emptySet<Long>()
    private val recorded = mutableListOf<Recommendation>()
    private val dayStore = FakeDayStore()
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
        article = { id -> if (id in deletedIds) null else articles.firstOrNull { it.id == id } },
        vectors = { vectors },
        recommendations = { history },
        playbackPositions = { positions },
        feedNames = { names },
        record = { recorded += it },
        ensureEmbeddings = { embeddingResult },
        summarizer = summarizer,
        hasSummaryModel = { hasModel },
        dayStore = dayStore,
        clock = { now },
        zoneId = zoneId,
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

    private fun coldFixture() {
        articles = listOf(article(1L))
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
    fun `cold start selects an article, persists it pending and skips the rest of the day`() =
        runBlocking {
            coldFixture()
            val summarizer = FakeSummarizer()

            val result = ready(service(summarizer).run())
            assertEquals(1L, result.articleId)
            assertEquals("Pode interessar pelo tema.", result.body)
            assertTrue(result.score >= 0.70)
            assertEquals(1, recorded.size)
            assertEquals(result.articleId, recorded.single().articleId)
            assertEquals(result.body, recorded.single().explanation)
            assertEquals(null, recorded.single().deliveredAt)
            assertEquals(DailyRunState.DONE, dayStore.stateFor("2026-11-29"))
            assertEquals(1, refreshCalls)
            assertEquals(1, summarizer.calls)

            assertEquals(
                DailySkipReason.ALREADY_PROCESSED_TODAY,
                skipped(service(summarizer).run()),
            )
            assertEquals(1, recorded.size)
            assertEquals(1, refreshCalls)
            assertEquals(1, summarizer.calls)
        }

    @Test
    fun `all read articles skip`() = runBlocking {
        articles = listOf(article(1L, lastReadAt = now - HOUR_MS))

        assertEquals(DailySkipReason.ALL_READ, skipped(service().run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `articles without enough text skip`() = runBlocking {
        articles = listOf(article(1L, html = "<p>Curto</p>"))

        assertEquals(DailySkipReason.INSUFFICIENT_TEXT, skipped(service().run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a weak warm-profile match falls below the threshold`() = runBlocking {
        warmFixtureWithOffTopicCandidate()

        assertEquals(DailySkipReason.BELOW_THRESHOLD, skipped(service().run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a refresh failure still ranks stored articles`() = runBlocking {
        coldFixture()
        refreshError = IOException("offline")

        assertEquals(1L, ready(service().run()).articleId)
        assertEquals(1, recorded.size)
    }

    @Test
    fun `a slow refresh times out and stored articles are used`() = runBlocking {
        coldFixture()
        refreshDelayMs = 5_000L
        refreshTimeout = 10L

        assertEquals(1L, ready(service().run()).articleId)
        assertEquals(1, recorded.size)
    }

    @Test
    fun `an embedding failure creates no deliverable recommendation`() = runBlocking {
        coldFixture()
        embeddingResult = EmbeddingCacheResult.Failed(EmbeddingFailure.INFERENCE_FAILED)

        assertEquals(DailyFailureReason.EMBEDDING_FAILED, failed(service().run()))
        assertTrue(recorded.isEmpty())
        assertEquals(DailyRunState.RETRYABLE, dayStore.stateFor("2026-11-29"))
    }

    @Test
    fun `an inference failure creates no deliverable recommendation`() = runBlocking {
        coldFixture()
        val summarizer = FakeSummarizer(
            listOf(SummaryResult.Failure(SummaryError.INFERENCE_FAILED)),
        )

        assertEquals(DailyFailureReason.INFERENCE_FAILED, failed(service(summarizer).run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `an empty explanation skips the day`() = runBlocking {
        coldFixture()
        val summarizer = FakeSummarizer(listOf(SummaryResult.Success("   ")))

        assertEquals(DailySkipReason.NO_EXPLANATION, skipped(service(summarizer).run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a missing summary model is never downloaded implicitly`() = runBlocking {
        coldFixture()
        hasModel = false
        val summarizer = FakeSummarizer()

        assertEquals(
            DailySkipReason.SUMMARY_MODEL_UNAVAILABLE,
            skipped(service(summarizer).run()),
        )
        assertEquals(0, summarizer.calls)
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `an article deleted after ranking is not persisted`() = runBlocking {
        coldFixture()
        deletedIds = setOf(1L)

        assertEquals(DailySkipReason.ARTICLE_UNAVAILABLE, skipped(service().run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a pending selection from an earlier process is recovered`() = runBlocking {
        coldFixture()
        history = listOf(
            Recommendation(
                articleId = 1L,
                selectedAt = now,
                explanation = "Pode interessar pelo tema.",
                score = 0.88,
            ),
        )
        now = Instant.parse("2026-11-29T12:00:00Z").toEpochMilli()
        val summarizer = FakeSummarizer()

        val result = ready(service(summarizer).run())
        assertEquals(1L, result.articleId)
        assertEquals("Pode interessar pelo tema.", result.body)
        assertEquals(0.88, result.score, 0.0001)
        assertTrue(recorded.isEmpty())
        assertEquals(0, summarizer.calls)
        assertEquals(0, refreshCalls)
        assertEquals(DailyRunState.DONE, dayStore.stateFor("2026-11-29"))
    }

    @Test
    fun `a pending selection is recovered even after the day was marked done`() = runBlocking {
        coldFixture()
        dayStore.mark("2026-11-29", DailyRunState.DONE)
        history = listOf(
            Recommendation(
                articleId = 1L,
                selectedAt = now,
                explanation = "Pode interessar pelo tema.",
                score = 0.9,
            ),
        )
        val summarizer = FakeSummarizer()

        val result = ready(service(summarizer).run())

        assertEquals("Pode interessar pelo tema.", result.body)
        assertEquals(0, summarizer.calls)
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a delivered selection is never recovered as pending`() = runBlocking {
        coldFixture()
        history = listOf(
            Recommendation(
                articleId = 1L,
                selectedAt = now,
                explanation = "Pode interessar pelo tema.",
                score = 0.9,
                deliveredAt = now,
            ),
        )
        val summarizer = FakeSummarizer()

        assertEquals(DailySkipReason.RECENTLY_RECOMMENDED, skipped(service(summarizer).run()))
        assertEquals(0, summarizer.calls)
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a pending row from a previous local day is not delivered late`() = runBlocking {
        articles = listOf(article(1L), article(2L))
        history = listOf(
            Recommendation(
                articleId = 1L,
                selectedAt = now - DAY_MS,
                explanation = "Pode interessar pelo tema.",
                score = 0.9,
            ),
        )

        assertEquals(2L, ready(service().run()).articleId)
        assertEquals(1, recorded.size)
        assertEquals(2L, recorded.single().articleId)
    }

    @Test
    fun `the cut-off uses the device timezone rather than UTC`() = runBlocking {
        coldFixture()
        zoneId = ZoneId.of("America/Sao_Paulo")
        // 14:00 UTC is 11:00 in São Paulo, at the cut-off.
        now = Instant.parse("2026-11-29T14:00:00Z").toEpochMilli()

        assertEquals(DailySkipReason.DAY_WINDOW_CLOSED, skipped(service().run()))
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a failure before the cut-off can be retried later the same day`() = runBlocking {
        coldFixture()
        embeddingResult = EmbeddingCacheResult.Failed(EmbeddingFailure.MODEL_UNAVAILABLE)

        assertEquals(DailyFailureReason.EMBEDDING_FAILED, failed(service().run()))
        assertEquals(DailyRunState.RETRYABLE, dayStore.stateFor("2026-11-29"))

        embeddingResult = EmbeddingCacheResult.Skipped
        now = Instant.parse("2026-11-29T10:30:00Z").toEpochMilli()
        val summarizer = FakeSummarizer()

        assertEquals(1L, ready(service(summarizer).run()).articleId)
        assertEquals(1, recorded.size)
        assertEquals(1, summarizer.calls)
    }

    @Test
    fun `a retryable day is closed after the cut-off`() = runBlocking {
        coldFixture()
        embeddingResult = EmbeddingCacheResult.Failed(EmbeddingFailure.MODEL_UNAVAILABLE)

        assertEquals(DailyFailureReason.EMBEDDING_FAILED, failed(service().run()))
        assertEquals(DailyRunState.RETRYABLE, dayStore.stateFor("2026-11-29"))

        now = Instant.parse("2026-11-29T11:30:00Z").toEpochMilli()
        embeddingResult = EmbeddingCacheResult.Skipped
        val summarizer = FakeSummarizer()
        assertEquals(DailySkipReason.DAY_WINDOW_CLOSED, skipped(service(summarizer).run()))
        assertEquals(DailyRunState.CLOSED, dayStore.stateFor("2026-11-29"))
        assertEquals(DailySkipReason.DAY_WINDOW_CLOSED, skipped(service(summarizer).run()))
        assertEquals(0, summarizer.calls)
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `a first attempt after the cut-off does not run`() = runBlocking {
        coldFixture()
        now = Instant.parse("2026-11-29T14:00:00Z").toEpochMilli()
        val summarizer = FakeSummarizer()

        assertEquals(DailySkipReason.DAY_WINDOW_CLOSED, skipped(service(summarizer).run()))
        assertEquals(0, summarizer.calls)
        assertEquals(0, refreshCalls)
        assertEquals(DailyRunState.CLOSED, dayStore.stateFor("2026-11-29"))
    }

    private class FakeDayStore : DailyRecommendationDayStore {
        private val states = mutableMapOf<String, DailyRunState>()
        val marks = mutableListOf<Pair<String, DailyRunState>>()

        override fun stateFor(localDate: String): DailyRunState =
            states[localDate] ?: DailyRunState.NONE

        override fun mark(localDate: String, state: DailyRunState) {
            states[localDate] = state
            marks += localDate to state
        }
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
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 86_400_000L
    }
}
