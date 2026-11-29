package com.kalogsc.feedbil.domain.recommendation

import com.kalogsc.feedbil.domain.model.Article

/**
 * One retained, unread candidate with its cached vector and sanitized text size.
 * A plain class with a copied vector avoids referential-equality and mutation
 * traps; callers should compare fields, not instances.
 */
class RankingCandidate(
    val article: Article,
    embedding: FloatArray?,
    val textLength: Int,
) {
    val embedding: FloatArray? = embedding?.copyOf()
}

/** Explainable score components; [total] is their weighted sum. */
data class ScoreBreakdown(
    val semantic: Double,
    val recency: Double,
    val novelty: Double,
    val quality: Double,
    val total: Double,
)

/** [SkipReason.NO_EMBEDDINGS] only occurs with a warm profile; cold needs none. */
enum class SkipReason {
    NO_CANDIDATES,
    ALL_READ,
    RECENTLY_RECOMMENDED,
    INSUFFICIENT_TEXT,
    NO_EMBEDDINGS,
    BELOW_THRESHOLD,
}

sealed interface RankingResult {
    data class Selected(
        val articleId: Long,
        val total: Double,
        val breakdown: ScoreBreakdown,
    ) : RankingResult

    data class Skipped(val reason: SkipReason) : RankingResult
}
