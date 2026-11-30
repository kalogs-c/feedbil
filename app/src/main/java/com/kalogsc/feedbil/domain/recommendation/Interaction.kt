package com.kalogsc.feedbil.domain.recommendation

/**
 * One observed interaction with an article. [at] is epoch millis; [strength] is
 * only meaningful for [InteractionType.PODCAST_PROGRESS], where it is the heard
 * fraction when a duration is known, or a neutral 1.0 when it is reconstructed
 * from a saved position.
 */
data class Interaction(
    val articleId: Long,
    val feedId: Long,
    val at: Long,
    val type: InteractionType,
    val strength: Double = 1.0,
) {
    companion object {
        private const val MIN_PODCAST_DURATION_MS = 60_000L
        const val MIN_PODCAST_FRACTION = 0.10

        /**
         * Podcast progress counts only when it is meaningful: at least one
         * minute heard and at least 10% of the episode. Returns null otherwise.
         */
        fun podcastProgress(
            articleId: Long,
            feedId: Long,
            at: Long,
            positionMs: Long,
            durationMs: Long,
        ): Interaction? {
            if (durationMs <= 0L || positionMs < MIN_PODCAST_DURATION_MS) return null
            val fraction = positionMs.toDouble() / durationMs
            if (fraction < MIN_PODCAST_FRACTION) return null
            return Interaction(
                articleId = articleId,
                feedId = feedId,
                at = at,
                type = InteractionType.PODCAST_PROGRESS,
                strength = fraction.coerceAtMost(1.0),
            )
        }

        /**
         * Podcast progress reconstructed from stored history. Durations are not
         * persisted, so the 10% fraction rule cannot be reapplied later; a saved
         * offset of at least one minute is a meaningful signal with neutral
         * strength. Callers must emit at most one interaction per article.
         */
        fun podcastProgressFromPosition(
            articleId: Long,
            feedId: Long,
            at: Long,
            positionMs: Long,
        ): Interaction? = if (positionMs >= MIN_PODCAST_DURATION_MS) {
            Interaction(
                articleId = articleId,
                feedId = feedId,
                at = at,
                type = InteractionType.PODCAST_PROGRESS,
                strength = 1.0,
            )
        } else {
            null
        }
    }
}

/** Base weight of each signal; podcast progress uses its strength instead. */
enum class InteractionType(val baseWeight: Double) {
    OPENED(1.0),
    RECOMMENDATION_OPENED(2.0),
    PODCAST_PROGRESS(1.0),
}
