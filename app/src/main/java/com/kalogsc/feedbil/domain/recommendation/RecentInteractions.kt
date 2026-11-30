package com.kalogsc.feedbil.domain.recommendation

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.PlaybackPosition
import com.kalogsc.feedbil.domain.model.Recommendation

/**
 * Projects the signals the app already stores into profile interactions. No new
 * instrumentation: opens come from articles, recommendation opens from history
 * and podcast progress from the latest saved position per article.
 */
object RecentInteractions {

    fun collect(
        articles: List<Article>,
        recommendations: List<Recommendation>,
        playbackPositions: List<PlaybackPosition>,
    ): List<Interaction> {
        val articlesById = articles.associateBy { it.id }
        val interactions = mutableListOf<Interaction>()

        articles.forEach { article ->
            article.lastReadAt?.let { at ->
                interactions += Interaction(
                    articleId = article.id,
                    feedId = article.feedId,
                    at = at,
                    type = InteractionType.OPENED,
                )
            }
        }

        recommendations.forEach { recommendation ->
            recommendation.openedAt?.let { at ->
                val feedId = articlesById[recommendation.articleId]?.feedId ?: return@forEach
                interactions += Interaction(
                    articleId = recommendation.articleId,
                    feedId = feedId,
                    at = at,
                    type = InteractionType.RECOMMENDATION_OPENED,
                )
            }
        }

        playbackPositions
            .groupBy { it.articleId }
            .forEach { (articleId, positions) ->
                val latest = positions.maxBy { it.updatedAt }
                val feedId = articlesById[articleId]?.feedId ?: return@forEach
                Interaction.podcastProgressFromPosition(
                    articleId = articleId,
                    feedId = feedId,
                    at = latest.updatedAt,
                    positionMs = latest.positionMs,
                )?.let { interactions += it }
            }

        return interactions
    }

    /**
     * Grounded prompt labels: real article titles (or feed names when a title is
     * missing) from the strongest recent interactions, never invented topics.
     */
    fun interestLabels(
        nowEpochMillis: Long,
        interactions: List<Interaction>,
        articlesById: Map<Long, Article>,
        feedNames: Map<Long, String>,
        limit: Int,
    ): List<String> {
        if (limit <= 0) return emptyList()
        val cutoff = nowEpochMillis - InterestProfileBuilder.WINDOW_DAYS * DAY_MS
        return interactions
            .filter { it.at in cutoff..nowEpochMillis }
            .mapNotNull { interaction ->
                val ageDays = (nowEpochMillis - interaction.at).toDouble() / DAY_MS
                val score = InterestProfileBuilder.signalWeight(interaction) *
                    InterestProfileBuilder.decayMultiplier(ageDays)
                val label = articlesById[interaction.articleId]?.title?.trim()?.takeIf { it.isNotEmpty() }
                    ?: feedNames[interaction.feedId]?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                score to label
            }
            .sortedByDescending { it.first }
            .map { it.second }
            .distinct()
            .take(limit)
    }

    private const val DAY_MS = 86_400_000L
}
