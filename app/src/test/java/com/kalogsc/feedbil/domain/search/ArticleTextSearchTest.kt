package com.kalogsc.feedbil.domain.search

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleTextSearchTest {

    private fun item(
        id: Long,
        title: String?,
        description: String?,
        publishedAt: Long = 1_000L,
    ) = ArticleListItem(
        article = Article(
            id = id,
            feedId = 1L,
            guid = null,
            link = "https://example.com/$id",
            title = title,
            description = description,
            contentHtml = null,
            author = null,
            publishedAt = publishedAt,
        ),
        feedName = "Example",
    )

    @Test
    fun `normalization ignores case and accents`() {
        assertEquals("inflacao e juros", ArticleTextSearch.normalize("Inflação e Juros"))
    }

    @Test
    fun `optional accents are matched either way`() {
        val index = ArticleTextSearch.build(
            listOf(item(1, title = "Notícia", description = "Inflação em alta")),
        )

        assertEquals(listOf(1L), ArticleTextSearch.find(index, "inflacao").map { it.item.article.id })
        assertEquals(listOf(1L), ArticleTextSearch.find(index, "INFLACÃO").map { it.item.article.id })
    }

    @Test
    fun `a title match outranks an excerpt match`() {
        val index = ArticleTextSearch.build(
            listOf(
                item(1, title = "Juros sobem", description = "Outro assunto"),
                item(2, title = "Outro assunto", description = "Juros sobem de novo"),
            ),
        )

        assertEquals(listOf(1L, 2L), ArticleTextSearch.find(index, "juros").map { it.item.article.id })
    }

    @Test
    fun `accents and case in the query do not change results`() {
        val index = ArticleTextSearch.build(
            listOf(item(1, title = "Inflação", description = "Preços ao consumidor")),
        )

        assertTrue(ArticleTextSearch.find(index, "INFLACAO").isNotEmpty())
    }

    @Test
    fun `stopword-only queries return nothing`() {
        val index = ArticleTextSearch.build(listOf(item(1, title = "Qualquer", description = "Coisa")))

        assertTrue(ArticleTextSearch.find(index, "por que de a o").isEmpty())
    }

    @Test
    fun `stopwords are dropped while meaningful tokens remain`() {
        val index = ArticleTextSearch.build(
            listOf(item(1, title = "Copom eleva a Selic", description = "Juros altos")),
        )

        val ids = ArticleTextSearch.find(index, "por que os juros").map { it.item.article.id }
        assertEquals(listOf(1L), ids)
    }

    @Test
    fun `single-letter tokens are ignored`() {
        val index = ArticleTextSearch.build(listOf(item(1, title = "A", description = "B")))
        assertTrue(ArticleTextSearch.find(index, "a").isEmpty())
    }

    @Test
    fun `equal scores sort newest first`() {
        val index = ArticleTextSearch.build(
            listOf(
                item(1, title = "Juros", description = null, publishedAt = 1_000L),
                item(2, title = "Juros", description = null, publishedAt = 2_000L),
            ),
        )

        assertEquals(listOf(2L, 1L), ArticleTextSearch.find(index, "juros").map { it.item.article.id })
    }

    @Test
    fun `feed markup and entities are not searchable as text`() {
        val index = ArticleTextSearch.build(
            listOf(
                item(
                    1,
                    title = "Notícia",
                    description = "<a href=\"https://example.com\">Senhor dos <b>Anéis</b> &amp; cia</a>",
                ),
            ),
        )

        assertEquals(listOf(1L), ArticleTextSearch.find(index, "aneis").map { it.item.article.id })
        assertTrue(ArticleTextSearch.find(index, "href").isEmpty())
        assertTrue(ArticleTextSearch.find(index, "amp").isEmpty())
    }

    @Test
    fun `indexed text is bounded so bad feeds cannot grow memory`() {
        val longDescription = "inicio " + "a".repeat(1_000) + " segredo"
        val index = ArticleTextSearch.build(listOf(item(1, title = null, description = longDescription)))

        assertTrue(ArticleTextSearch.find(index, "inicio").isNotEmpty())
        assertTrue(ArticleTextSearch.find(index, "segredo").isEmpty())
    }

    @Test
    fun `titles without accents are found from accented queries and vice versa`() {
        val index = ArticleTextSearch.build(listOf(item(1, title = "Inflacao", description = null)))
        assertFalse(ArticleTextSearch.find(index, "inflação").isEmpty())
    }
}
