package com.kalogsc.feedbil.domain.recommendation

/**
 * Typed outcome of one daily run. [Ready] is the only result with a deliverable
 * body: the selection has already been persisted before it is returned, so a
 * later delivery step can recover it after a process death.
 */
sealed interface DailyRecommendationResult {
    data class Ready(
        val articleId: Long,
        val body: String,
        val score: Double,
    ) : DailyRecommendationResult

    data class Skipped(val reason: DailySkipReason) : DailyRecommendationResult
    data class Failed(val reason: DailyFailureReason) : DailyRecommendationResult
}

/** A legitimate reason not to produce a recommendation today. */
enum class DailySkipReason {
    ALREADY_PROCESSED_TODAY,
    DAY_WINDOW_CLOSED,
    NO_CANDIDATES,
    ALL_READ,
    RECENTLY_RECOMMENDED,
    INSUFFICIENT_TEXT,
    NO_EMBEDDINGS,
    BELOW_THRESHOLD,
    ARTICLE_UNAVAILABLE,
    ARTICLE_ALREADY_READ,
    NO_PROMPT_CONTENT,
    NO_EXPLANATION,
    SUMMARY_MODEL_UNAVAILABLE,
    ;

    /**
     * These outcomes close the day (or cannot improve without a user action),
     * so a later trigger cannot change them. Every other skip marks the day
     * retryable until the 11:00 cut-off (D11). In particular, an absent summary
     * model must not be retried aggressively (D10).
     */
    val isRetryable: Boolean
        get() = when (this) {
            ALREADY_PROCESSED_TODAY,
            DAY_WINDOW_CLOSED,
            SUMMARY_MODEL_UNAVAILABLE,
            -> false
            else -> true
        }

    companion object {
        fun from(reason: SkipReason): DailySkipReason = when (reason) {
            SkipReason.NO_CANDIDATES -> NO_CANDIDATES
            SkipReason.ALL_READ -> ALL_READ
            SkipReason.RECENTLY_RECOMMENDED -> RECENTLY_RECOMMENDED
            SkipReason.INSUFFICIENT_TEXT -> INSUFFICIENT_TEXT
            SkipReason.NO_EMBEDDINGS -> NO_EMBEDDINGS
            SkipReason.BELOW_THRESHOLD -> BELOW_THRESHOLD
        }
    }
}

/** A pipeline error; no deliverable recommendation is created for these. */
enum class DailyFailureReason {
    EMBEDDING_FAILED,
    INFERENCE_FAILED,
}
