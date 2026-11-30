package com.kalogsc.feedbil.domain.search

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridSearchRankerTest {

    private fun item(id: Long, title: String, publishedAt: Long = 1_000L) = ArticleListItem(
        article = Article(
            id = id,
            feedId = 1L,
            guid = null,
            link = "https://example.com/$id",
            title = title,
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = publishedAt,
        ),
        feedName = "Example",
    )

    @Test
    fun `without similarities only text matches survive`() {
        val article = item(1, "Juros")
        val result = HybridSearchRanker.merge(
            textMatches = listOf(TextSearchMatch(article, 4)),
            allArticles = listOf(article),
            similarities = emptyMap(),
        )

        assertEquals(listOf(1L), result.map { it.article.id })
    }

    @Test
    fun `semantic-only matches are appended after text matches`() {
        val textHit = item(1, "Juros")
        val related = item(2, "Copom eleva a Selic")
        val result = HybridSearchRanker.merge(
            textMatches = listOf(TextSearchMatch(textHit, 4)),
            allArticles = listOf(textHit, related),
            similarities = mapOf(1L to 0.0, 2L to 1.0),
        )

        assertEquals(listOf(1L, 2L), result.map { it.article.id })
    }

    @Test
    fun `semantic-only matches below the floor are dropped`() {
        val textHit = item(1, "Juros")
        val unrelated = item(2, "Esportes")
        val result = HybridSearchRanker.merge(
            textMatches = listOf(TextSearchMatch(textHit, 4)),
            allArticles = listOf(textHit, unrelated),
            similarities = mapOf(1L to 1.0, 2L to 0.1),
        )

        assertTrue(result.none { it.article.id == 2L })
    }

    @Test
    fun `an already matched article is not repeated as related`() {
        val textHit = item(1, "Juros")
        val result = HybridSearchRanker.merge(
            textMatches = listOf(TextSearchMatch(textHit, 4)),
            allArticles = listOf(textHit),
            similarities = mapOf(1L to 1.0),
        )

        assertEquals(1, result.size)
    }

    @Test
    fun `semantic similarity reorders text matches with the same score`() {
        val older = item(1, "Juros", publishedAt = 1_000L)
        val newer = item(2, "Juros", publishedAt = 2_000L)
        val result = HybridSearchRanker.merge(
            textMatches = listOf(
                TextSearchMatch(newer, 4),
                TextSearchMatch(older, 4),
            ),
            allArticles = listOf(newer, older),
            similarities = mapOf(1L to 1.0, 2L to 0.0),
        )

        assertEquals(listOf(1L, 2L), result.map { it.article.id })
    }

    @Test
    fun `related results are capped`() {
        val textHit = item(1, "Juros")
        val related = (2L..12L).map { item(it, "Relacionado $it") }
        val similarities = buildMap {
            put(1L, 0.0)
            related.forEach { put(it.article.id, 1.0) }
        }

        val result = HybridSearchRanker.merge(
            textMatches = listOf(TextSearchMatch(textHit, 4)),
            allArticles = listOf(textHit) + related,
            similarities = similarities,
        )

        assertEquals(1 + HybridSearchRanker.MAX_SEMANTIC_ONLY, result.size)
    }
}
