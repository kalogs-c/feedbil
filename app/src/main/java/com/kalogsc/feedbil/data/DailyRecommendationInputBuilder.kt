package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.ai.RecommendationPromptBuilder
import com.kalogsc.feedbil.ai.SummaryInputBuilder
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.recommendation.RankingCandidate

/**
 * Pure preparation of ranking and prompt inputs. Feed HTML is sanitized by the
 * same builder used for article summaries, so embedded instructions never reach
 * the ranker or the explanation model as markup.
 */
object DailyRecommendationInputBuilder {

    fun candidates(
        articles: List<Article>,
        vectors: Map<Long, FloatArray>,
    ): List<RankingCandidate> = articles.mapNotNull { article ->
        val text = SummaryInputBuilder.prepare(article)?.text ?: return@mapNotNull null
        RankingCandidate(article, vectors[article.id], text.length)
    }

    fun excerpt(article: Article): String? =
        SummaryInputBuilder.prepare(article)?.text
            ?.take(RecommendationPromptBuilder.MAX_EXCERPT_CHARS)
            ?.takeIf { it.length >= RecommendationPromptBuilder.MIN_EXCERPT_CHARS }
}
