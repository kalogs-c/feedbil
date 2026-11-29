package com.kalogsc.feedbil.domain.recommendation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class InterestProfileBuilderTest {

    private val day = 86_400_000L
    private val now = 100L * day

    private fun opened(
        articleId: Long,
        at: Long = now,
        feedId: Long = 1L,
        type: InteractionType = InteractionType.OPENED,
    ) = Interaction(articleId = articleId, feedId = feedId, at = at, type = type)

    private fun provider(vararg entries: Pair<Long, FloatArray>): ArticleVectorProvider {
        val map = entries.toMap()
        return ArticleVectorProvider { id -> map[id] }
    }

    private fun ready(result: InterestProfileResult): InterestProfile {
        assertTrue(result is InterestProfileResult.Ready)
        return (result as InterestProfileResult.Ready).profile
    }

    @Test
    fun `decay halves every three days and still counts at seven days`() {
        assertEquals(1.0, InterestProfileBuilder.decayMultiplier(0.0), 1e-9)
        assertEquals(0.5, InterestProfileBuilder.decayMultiplier(3.0), 1e-9)
        assertEquals(0.5.pow(7.0 / 3.0), InterestProfileBuilder.decayMultiplier(7.0), 1e-9)
        assertTrue(
            InterestProfileBuilder.decayMultiplier(7.0) <
                InterestProfileBuilder.decayMultiplier(3.0),
        )
    }

    @Test
    fun `a recent on-topic article outweighs an older one`() {
        val result = InterestProfileBuilder.build(
            nowEpochMillis = now,
            interactions = listOf(
                opened(1L),
                opened(1L),
                opened(2L, at = now - 3L * day),
            ),
            vectors = provider(1L to floatArrayOf(1f, 0f), 2L to floatArrayOf(0f, 1f)),
        )
        val profile = ready(result)
        assertTrue(profile.vector[0] > profile.vector[1])
        assertEquals(2.5, profile.totalWeight, 1e-9)
    }

    @Test
    fun `a recommendation open is a stronger signal than a plain open`() {
        val vectors = provider(1L to floatArrayOf(1f, 0f))
        val plain = ready(
            InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = List(3) { opened(1L) },
                vectors = vectors,
            ),
        )
        val recommended = ready(
            InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = List(3) {
                    opened(1L, type = InteractionType.RECOMMENDATION_OPENED)
                },
                vectors = vectors,
            ),
        )
        assertEquals(3.0, plain.totalWeight, 1e-9)
        assertEquals(6.0, recommended.totalWeight, 1e-9)
    }

    @Test
    fun `podcast progress only counts when at least a minute and ten percent were heard`() {
        assertNull(Interaction.podcastProgress(1L, 1L, now, 59_000L, 600_000L))
        assertNull(Interaction.podcastProgress(1L, 1L, now, 120_000L, 2_000_000L))
        assertNull(Interaction.podcastProgress(1L, 1L, now, 120_000L, 0L))
        val meaningful = Interaction.podcastProgress(1L, 1L, now, 120_000L, 600_000L)
        assertEquals(0.2, meaningful?.strength ?: 0.0, 1e-9)

        val vectors = provider(1L to floatArrayOf(1f, 0f))
        val progressWithoutVector = Interaction.podcastProgress(
            2L, 1L, now, 120_000L, 600_000L,
        ) ?: error("expected meaningful progress")
        val tooFew = InterestProfileBuilder.build(
            nowEpochMillis = now,
            interactions = listOf(opened(1L), opened(1L), progressWithoutVector),
            vectors = vectors,
        )
        assertTrue(tooFew is InterestProfileResult.InsufficientHistory)

        val weighted = ready(
            InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = List(3) { meaningful ?: error("expected meaningful progress") },
                vectors = vectors,
            ),
        )
        assertEquals(0.6, weighted.totalWeight, 1e-9)
    }

    @Test
    fun `missing zero and malformed vectors do not count`() {
        val good = floatArrayOf(1f, 0f)
        val zero = floatArrayOf(0f, 0f)
        val malformed = floatArrayOf(Float.NaN, 1f)
        val vectors = ArticleVectorProvider { id ->
            when (id) {
                1L -> good
                2L -> zero
                3L -> malformed
                else -> null
            }
        }
        val interactions = listOf(opened(1L), opened(2L), opened(3L), opened(99L))

        assertTrue(
            InterestProfileBuilder.build(now, interactions, vectors) is
                InterestProfileResult.InsufficientHistory,
        )
        val ready = ready(
            InterestProfileBuilder.build(
                now,
                interactions + listOf(opened(1L), opened(1L)),
                vectors,
            ),
        )
        assertEquals(3.0, ready.totalWeight, 1e-9)
    }

    @Test
    fun `the resulting vector is unit length`() {
        val profile = ready(
            InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = List(3) { opened(1L) },
                vectors = provider(1L to floatArrayOf(3f, 4f)),
            ),
        )
        assertEquals(0.6f, profile.vector[0], 1e-6f)
        assertEquals(0.8f, profile.vector[1], 1e-6f)
    }

    @Test
    fun `the seven day window and future timestamps are enforced`() {
        val vectors = provider(1L to floatArrayOf(1f, 0f))
        assertTrue(
            InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = List(3) { opened(1L, at = now - 8L * day) },
                vectors = vectors,
            ) is InterestProfileResult.InsufficientHistory,
        )

        val oldestAllowed = ready(
            InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = List(3) { opened(1L, at = now - 7L * day) },
                vectors = vectors,
            ),
        )
        assertEquals(3 * 0.5.pow(7.0 / 3.0), oldestAllowed.totalWeight, 1e-9)

        assertTrue(
            InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = listOf(opened(1L), opened(1L), opened(1L, at = now + day)),
                vectors = vectors,
            ) is InterestProfileResult.InsufficientHistory,
        )
    }

    @Test
    fun `feed weights accumulate for later diversity scoring`() {
        val profile = ready(
            InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = listOf(
                    opened(1L, feedId = 10L),
                    opened(2L, feedId = 10L),
                    opened(3L, feedId = 20L),
                ),
                vectors = provider(
                    1L to floatArrayOf(1f, 0f),
                    2L to floatArrayOf(1f, 0f),
                    3L to floatArrayOf(0f, 1f),
                ),
            ),
        )
        assertEquals(2.0, profile.feedWeights[10L] ?: 0.0, 1e-9)
        assertEquals(1.0, profile.feedWeights[20L] ?: 0.0, 1e-9)
    }

    @Test
    fun `vectors of another dimension are skipped`() {
        val profile = ready(
            InterestProfileBuilder.build(
                nowEpochMillis = now,
                interactions = listOf(opened(1L), opened(2L), opened(1L), opened(3L)),
                vectors = provider(
                    1L to floatArrayOf(1f, 0f),
                    2L to floatArrayOf(0f, 1f),
                    3L to floatArrayOf(1f, 0f, 0f),
                ),
            ),
        )
        assertEquals(2, profile.vector.size)
        assertEquals(3.0, profile.totalWeight, 1e-9)
    }

    @Test
    fun `non finite strengths and vectors are skipped`() {
        val badStrengths = listOf(
            Interaction(1L, 1L, now, InteractionType.PODCAST_PROGRESS, Double.NaN),
            Interaction(2L, 1L, now, InteractionType.PODCAST_PROGRESS, Double.POSITIVE_INFINITY),
            Interaction(3L, 1L, now, InteractionType.PODCAST_PROGRESS, -1.0),
        )
        val vectors = ArticleVectorProvider { id ->
            when (id) {
                1L, 2L, 3L -> floatArrayOf(1f, 0f)
                4L -> floatArrayOf(Float.POSITIVE_INFINITY, 0f)
                5L -> floatArrayOf()
                else -> null
            }
        }

        assertTrue(
            InterestProfileBuilder.build(now, badStrengths, vectors) is
                InterestProfileResult.InsufficientHistory,
        )
        val badStrengthsIgnored = ready(
            InterestProfileBuilder.build(
                now,
                badStrengths + listOf(opened(6L), opened(6L), opened(6L)),
                ArticleVectorProvider { if (it == 6L) floatArrayOf(1f, 0f) else vectors.vectorFor(it) },
            ),
        )
        assertEquals(3.0, badStrengthsIgnored.totalWeight, 1e-9)

        assertTrue(
            InterestProfileBuilder.build(
                now,
                listOf(opened(4L), opened(5L), opened(99L)),
                vectors,
            ) is InterestProfileResult.InsufficientHistory,
        )
    }
}
