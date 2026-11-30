package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.ai.RecommendationPromptBuilder
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.recommendation.RecommendationRanker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DailyRecommendationInputBuilderTest {

    private fun article(html: String?, id: Long = 1L) = Article(
        id = id,
        feedId = 1L,
        guid = null,
        link = null,
        title = "Artigo",
        description = null,
        contentHtml = html,
        author = null,
        publishedAt = 1_000L,
    )

    @Test
    fun `candidates carry sanitized text length and cached vectors`() {
        val html = "<p>${"Texto longo sobre notícias locais. ".repeat(20)}</p>"
        val vector = floatArrayOf(1f, 0f)

        val candidates = DailyRecommendationInputBuilder.candidates(
            articles = listOf(article(html, 1L), article("<p>Curto</p>", 2L), article(null, 3L)),
            vectors = mapOf(1L to vector),
        )

        // Short text stays in the candidate list; the ranker applies its own gate.
        assertEquals(2, candidates.size)
        val withVector = candidates.single { it.embedding != null }
        assertEquals(1L, withVector.article.id)
        assertEquals(true, withVector.textLength >= RecommendationRanker.MIN_TEXT_LENGTH)
        assertEquals(2, withVector.embedding?.size)
    }

    @Test
    fun `excerpt is bounded and refuses empty or short content`() {
        val long = article("<p>${"Texto sobre tecnologia. ".repeat(60)}</p>")

        val excerpt = DailyRecommendationInputBuilder.excerpt(long)

        assertEquals(RecommendationPromptBuilder.MAX_EXCERPT_CHARS, excerpt?.length)
        assertNull(DailyRecommendationInputBuilder.excerpt(article("<p>Curto</p>")))
        assertNull(DailyRecommendationInputBuilder.excerpt(article(null)))
    }

}
