package com.kalogsc.feedbil.domain.search

import com.kalogsc.feedbil.domain.model.ArticleListItem

/**
 * Merges the text pass with the semantic pass. Text matches stay first because
 * they are precise; semantic similarity refines their order and can add a
 * bounded number of related articles that the text pass missed.
 *
 * The cosine floor is deliberately provisional: EmbeddingGemma scores cluster
 * closely, so the value must be calibrated on a device with real queries before
 * it is treated as final.
 */
object HybridSearchRanker {

    const val MAX_RESULTS = ArticleTextSearch.MAX_RESULTS
    const val MAX_SEMANTIC_ONLY = 6
    const val SEMANTIC_ONLY_MIN_COSINE = 0.78
    const val SEMANTIC_WEIGHT = 3.0

    private val relevanceOrder: Comparator<Pair<ArticleListItem, Double>> =
        compareByDescending<Pair<ArticleListItem, Double>> { it.second }
            .thenByDescending { it.first.article.publishedAt }
            .thenByDescending { it.first.article.id }

    fun merge(
        textMatches: List<TextSearchMatch>,
        allArticles: List<ArticleListItem>,
        similarities: Map<Long, Double>,
    ): List<ArticleListItem> {
        if (similarities.isEmpty()) {
            return textMatches.take(MAX_RESULTS).map { it.item }
        }

        val textHits = textMatches
            .map { match ->
                match.item to (
                    match.score +
                        (similarities[match.item.article.id] ?: 0.0) * SEMANTIC_WEIGHT
                    )
            }
            .sortedWith(relevanceOrder)
            .map { it.first }

        if (textHits.size >= MAX_RESULTS) return textHits.take(MAX_RESULTS)

        val alreadyMatched = textMatches.mapTo(HashSet()) { it.item.article.id }
        val semanticOnly = allArticles
            .asSequence()
            .filter { it.article.id !in alreadyMatched }
            .mapNotNull { item ->
                val similarity = similarities[item.article.id] ?: return@mapNotNull null
                if (similarity < SEMANTIC_ONLY_MIN_COSINE) {
                    null
                } else {
                    item to similarity
                }
            }
            .sortedWith(relevanceOrder)
            .take(MAX_SEMANTIC_ONLY)
            .map { it.first }
            .toList()

        return (textHits + semanticOnly).take(MAX_RESULTS)
    }
}
