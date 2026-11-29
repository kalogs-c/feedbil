package com.kalogsc.feedbil.domain.recommendation

import com.kalogsc.feedbil.domain.model.Article
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationRankerTest {

    private val day = 86_400_000L
    private val now = 100L * day

    private fun article(
        id: Long,
        feedId: Long = 1L,
        publishedAt: Long = now,
        read: Boolean = false,
    ) = Article(
        id = id,
        feedId = feedId,
        guid = null,
        link = "https://example.com/$id",
        title = "Título $id",
        description = null,
        contentHtml = null,
        author = null,
        publishedAt = publishedAt,
        lastReadAt = if (read) now - day else null,
    )

    private fun candidate(
        article: Article,
        embedding: FloatArray? = null,
        textLength: Int = 500,
    ) = RankingCandidate(article, embedding, textLength)

    private fun warmProfile(
        vector: FloatArray = floatArrayOf(1f, 0f),
        feedWeights: Map<Long, Double> = emptyMap(),
    ) = InterestProfileResult.Ready(InterestProfile(vector, 1.0, feedWeights))

    private fun selected(result: RankingResult): RankingResult.Selected {
        assertTrue(result is RankingResult.Selected)
        return result as RankingResult.Selected
    }

    private fun skipped(result: RankingResult): SkipReason {
        assertTrue(result is RankingResult.Skipped)
        return (result as RankingResult.Skipped).reason
    }

    @Test
    fun `an older on-topic article beats a newer off-topic one`() {
        val older = article(id = 1L, publishedAt = now - 7L * day)
        val newer = article(id = 2L, publishedAt = now)
        val result = RecommendationRanker.rank(
            nowEpochMillis = now,
            candidates = listOf(
                candidate(newer, floatArrayOf(0f, 1f)),
                candidate(older, floatArrayOf(1f, 0f)),
            ),
            profileResult = warmProfile(),
        )
        assertEquals(1L, selected(result).articleId)
    }

    @Test
    fun `read and recently recommended articles are excluded`() {
        assertEquals(
            SkipReason.ALL_READ,
            skipped(
                RecommendationRanker.rank(now, listOf(candidate(article(1L, read = true))), warmProfile()),
            ),
        )
        assertEquals(
            SkipReason.RECENTLY_RECOMMENDED,
            skipped(
                RecommendationRanker.rank(
                    now,
                    listOf(candidate(article(1L))),
                    warmProfile(),
                    setOf(1L),
                ),
            ),
        )
    }

    @Test
    fun `articles without enough text are excluded`() {
        assertEquals(
            SkipReason.INSUFFICIENT_TEXT,
            skipped(
                RecommendationRanker.rank(
                    now,
                    listOf(candidate(article(1L), floatArrayOf(1f, 0f), 119)),
                    warmProfile(),
                ),
            ),
        )
    }

    @Test
    fun `cold start ranks without embeddings using recency and quality`() {
        val newer = article(1L)
        val older = article(2L, publishedAt = now - 3L * day)
        val result = RecommendationRanker.rank(
            nowEpochMillis = now,
            candidates = listOf(candidate(older), candidate(newer)),
            profileResult = InterestProfileResult.InsufficientHistory,
        )
        assertEquals(1L, selected(result).articleId)

        val weak = RecommendationRanker.rank(
            nowEpochMillis = now,
            candidates = listOf(candidate(article(3L, publishedAt = now - 7L * day), textLength = 120)),
            profileResult = InterestProfileResult.InsufficientHistory,
        )
        // At the 7-day boundary recency is 0.5 and quality is only 0.24.
        assertEquals(SkipReason.BELOW_THRESHOLD, skipped(weak))
    }

    @Test
    fun `several candidates from one feed reduce novelty`() {
        val result = RecommendationRanker.rank(
            nowEpochMillis = now,
            candidates = listOf(
                candidate(article(1L, feedId = 7L)),
                candidate(article(2L, feedId = 7L)),
            ),
            profileResult = InterestProfileResult.InsufficientHistory,
        )
        assertTrue(selected(result).breakdown.novelty < 1.0)
    }

    @Test
    fun `a warm profile does not fall back to vectorless candidates`() {
        assertEquals(
            SkipReason.NO_EMBEDDINGS,
            skipped(
                RecommendationRanker.rank(now, listOf(candidate(article(1L))), warmProfile()),
            ),
        )
    }

    @Test
    fun `a weak off-topic candidate with a heavily read feed is skipped`() {
        val result = RecommendationRanker.rank(
            nowEpochMillis = now,
            candidates = listOf(
                candidate(
                    article(1L, publishedAt = now - 7L * day),
                    floatArrayOf(0f, 1f),
                    120,
                ),
            ),
            profileResult = warmProfile(feedWeights = mapOf(1L to 20.0)),
        )
        assertEquals(SkipReason.BELOW_THRESHOLD, skipped(result))
    }

    @Test
    fun `ties break by newer publication then smaller article id`() {
        val tie = RecommendationRanker.rank(
            nowEpochMillis = now,
            candidates = listOf(
                candidate(article(2L), floatArrayOf(1f, 0f)),
                candidate(article(1L), floatArrayOf(1f, 0f)),
            ),
            profileResult = warmProfile(),
        )
        assertEquals(1L, selected(tie).articleId)

        val samePublished = RecommendationRanker.rank(
            nowEpochMillis = now,
            candidates = listOf(
                candidate(article(9L), floatArrayOf(1f, 0f)),
                candidate(article(4L), floatArrayOf(1f, 0f)),
            ),
            profileResult = warmProfile(),
        )
        assertEquals(4L, selected(samePublished).articleId)
    }

    @Test
    fun `score breakdown sums to the reported total`() {
        val result = selected(
            RecommendationRanker.rank(
                nowEpochMillis = now,
                candidates = listOf(candidate(article(1L), floatArrayOf(1f, 0f))),
                profileResult = warmProfile(),
            ),
        )
        val b = result.breakdown
        assertEquals(
            b.semantic * 0.50 + b.recency * 0.20 + b.novelty * 0.15 + b.quality * 0.15,
            b.total,
            1e-9,
        )
        assertEquals(b.total, result.total, 1e-9)
    }

    @Test
    fun `invalid vectors score zero`() {
        assertEquals(0.0, VectorMath.cosine(floatArrayOf(), floatArrayOf()), 0.0)
        assertEquals(0.0, VectorMath.cosine(floatArrayOf(1f), floatArrayOf(1f, 2f)), 0.0)
        assertEquals(0.0, VectorMath.cosine(floatArrayOf(1f, 0f), floatArrayOf(-1f, 0f)), 0.0)
    }
}
