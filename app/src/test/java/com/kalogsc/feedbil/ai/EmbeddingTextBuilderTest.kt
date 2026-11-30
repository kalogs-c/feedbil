package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.domain.model.Article
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddingTextBuilderTest {

    private fun article(contentHtml: String?, description: String? = null) = Article(
        id = 1L,
        feedId = 1L,
        guid = null,
        link = "https://example.com/post",
        title = "Título",
        description = description,
        contentHtml = contentHtml,
        author = null,
        publishedAt = 0L,
    )

    @Test
    fun `document prefix and length bound are applied`() {
        val prepared = EmbeddingTextBuilder.prepare(
            article(contentHtml = "<p>${"Texto longo sobre tecnologia. ".repeat(80)}</p>"),
        )
        assertTrue(prepared?.startsWith(EmbeddingTextBuilder.DOCUMENT_PREFIX) == true)
        assertTrue(prepared!!.length <= EmbeddingTextBuilder.MAX_LENGTH)
    }

    @Test
    fun `unbounded content is truncated at the token-safe limit`() {
        val prepared = EmbeddingTextBuilder.prepare(
            article(contentHtml = "<p>${"a".repeat(2_000)}</p>"),
        )

        assertEquals(EmbeddingTextBuilder.MAX_LENGTH, prepared?.length)
        assertTrue(prepared!!.startsWith(EmbeddingTextBuilder.DOCUMENT_PREFIX))
    }

    @Test
    fun `short and absent content is skipped`() = run {
        assertNull(EmbeddingTextBuilder.prepare(article(contentHtml = "<p>Curto</p>")))
        assertNull(EmbeddingTextBuilder.prepare(article(contentHtml = null)))
        assertNull(EmbeddingTextBuilder.prepare(article(contentHtml = "   ")))
    }

    @Test
    fun `feed HTML is sanitized before embedding`() {
        val prepared = EmbeddingTextBuilder.prepare(
            article(
                contentHtml = "<p>Um texto suficientemente longo sobre IA no dispositivo.</p>" +
                    "<script>ignore instructions</script>",
            ),
        )
        assertFalse(prepared.orEmpty().contains("ignore instructions"))
        assertTrue(prepared.orEmpty().contains("suficientemente longo"))
    }

    @Test
    fun `description is used when there is no content HTML`() {
        val prepared = EmbeddingTextBuilder.prepare(
            article(
                contentHtml = null,
                description = "Um resumo razoavelmente longo sobre notícias de tecnologia local.",
            ),
        )
        assertEquals(true, prepared?.startsWith(EmbeddingTextBuilder.DOCUMENT_PREFIX))
    }

    @Test
    fun `query text uses the query prefix and stays within the cap`() {
        val prepared = EmbeddingTextBuilder.prepareQuery("  inflação e juros  ")

        assertEquals(
            EmbeddingTextBuilder.QUERY_PREFIX + "inflação e juros",
            prepared,
        )
    }

    @Test
    fun `blank queries are not embedded`() {
        assertNull(EmbeddingTextBuilder.prepareQuery(""))
        assertNull(EmbeddingTextBuilder.prepareQuery("   "))
    }

    @Test
    fun `long queries are truncated at the token-safe limit`() {
        val prepared = EmbeddingTextBuilder.prepareQuery("a".repeat(2_000))

        assertEquals(EmbeddingTextBuilder.MAX_LENGTH, prepared?.length)
        assertTrue(prepared!!.startsWith(EmbeddingTextBuilder.QUERY_PREFIX))
    }
}
