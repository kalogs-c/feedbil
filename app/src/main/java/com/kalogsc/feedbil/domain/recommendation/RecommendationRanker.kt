package com.kalogsc.feedbil.domain.recommendation

import kotlin.math.pow

/**
 * Pure candidate selection and scoring. No Android, Room, AI or notification
 * dependencies: callers supply retained articles, cached vectors, an interest
 * profile and the ids already recommended today.
 */
object RecommendationRanker {
    const val MIN_TEXT_LENGTH = 120
    const val RELEVANCE_THRESHOLD = 0.70

    private const val DAY_MS = 86_400_000L
    private const val RECENCY_HALF_LIFE_DAYS = 7.0
    private const val QUALITY_SATURATION_CHARS = 500.0

    private const val SEMANTIC_WEIGHT = 0.50
    private const val RECENCY_WEIGHT = 0.20
    private const val NOVELTY_WEIGHT = 0.15
    private const val QUALITY_WEIGHT = 0.15

    private const val COLD_RECENCY_WEIGHT = 0.45
    private const val COLD_NOVELTY_WEIGHT = 0.25
    private const val COLD_QUALITY_WEIGHT = 0.30

    fun rank(
        nowEpochMillis: Long,
        candidates: List<RankingCandidate>,
        profileResult: InterestProfileResult,
        recentlyRecommendedIds: Set<Long> = emptySet(),
    ): RankingResult {
        if (candidates.isEmpty()) return RankingResult.Skipped(SkipReason.NO_CANDIDATES)

        val unread = candidates.filter { it.article.lastReadAt == null }
        if (unread.isEmpty()) return RankingResult.Skipped(SkipReason.ALL_READ)

        val fresh = unread.filter { it.article.id !in recentlyRecommendedIds }
        if (fresh.isEmpty()) return RankingResult.Skipped(SkipReason.RECENTLY_RECOMMENDED)

        val substantial = fresh.filter { it.textLength >= MIN_TEXT_LENGTH }
        if (substantial.isEmpty()) return RankingResult.Skipped(SkipReason.INSUFFICIENT_TEXT)

        val profile = (profileResult as? InterestProfileResult.Ready)?.profile
        val eligible = if (profile != null) {
            substantial.filter { embedding -> embedding.embedding?.any { it != 0f } == true }
        } else {
            substantial
        }
        if (eligible.isEmpty()) return RankingResult.Skipped(SkipReason.NO_EMBEDDINGS)

        val feedWeights = profile?.feedWeights ?: emptyMap()
        val feedCounts = eligible.groupingBy { it.article.feedId }.eachCount()
        val best = eligible
            .map { candidate ->
                Scored(candidate, score(candidate, profile, feedWeights, feedCounts, nowEpochMillis))
            }
            .maxWith(
                compareBy<Scored> { it.breakdown.total }
                    .thenBy { it.candidate.article.publishedAt }
                    .thenByDescending { it.candidate.article.id },
            )

        if (best.breakdown.total < RELEVANCE_THRESHOLD) {
            return RankingResult.Skipped(SkipReason.BELOW_THRESHOLD)
        }
        return RankingResult.Selected(
            articleId = best.candidate.article.id,
            total = best.breakdown.total,
            breakdown = best.breakdown,
        )
    }

    private fun score(
        candidate: RankingCandidate,
        profile: InterestProfile?,
        feedWeights: Map<Long, Double>,
        feedCounts: Map<Long, Int>,
        nowEpochMillis: Long,
    ): ScoreBreakdown {
        val semantic = if (profile != null && candidate.embedding != null) {
            VectorMath.cosine(profile.vector, candidate.embedding)
        } else {
            0.0
        }
        val ageDays = (nowEpochMillis - candidate.article.publishedAt)
            .coerceAtLeast(0L).toDouble() / DAY_MS
        val recency = 0.5.pow(ageDays / RECENCY_HALF_LIFE_DAYS)
        val feedId = candidate.article.feedId
        val sameFeedPeers = maxOf(0, (feedCounts[feedId] ?: 1) - 1).toDouble()
        val novelty = 1.0 / (1.0 + (feedWeights[feedId] ?: 0.0) + sameFeedPeers)
        val quality = minOf(1.0, candidate.textLength.toDouble() / QUALITY_SATURATION_CHARS)

        val weighted = if (profile != null) {
            semantic * SEMANTIC_WEIGHT +
                recency * RECENCY_WEIGHT +
                novelty * NOVELTY_WEIGHT +
                quality * QUALITY_WEIGHT
        } else {
            recency * COLD_RECENCY_WEIGHT +
                novelty * COLD_NOVELTY_WEIGHT +
                quality * COLD_QUALITY_WEIGHT
        }
        val total = if (weighted.isNaN() || weighted.isInfinite()) 0.0 else weighted
        return ScoreBreakdown(semantic, recency, novelty, quality, total)
    }

    private data class Scored(
        val candidate: RankingCandidate,
        val breakdown: ScoreBreakdown,
    )
}
