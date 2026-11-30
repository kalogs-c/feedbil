package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.ArticleEmbeddingRepository
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.articleEntity
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.feedEntity
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.model.ArticleEmbedding
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ArticleSemanticSearchTest {

    private lateinit var database: FeedbilDatabase
    private lateinit var cache: ArticleEmbeddingRepository
    private var articleId = 0L

    @Before
    fun setUp() {
        database = createInMemoryDatabase(testContext())
        cache = ArticleEmbeddingRepository(database)
        runBlocking {
            val feedId = database.feedDao().insert(feedEntity())
            articleId = database.articleDao().insertAll(
                listOf(
                    articleEntity(
                        feedId = feedId,
                        link = "https://example.com/post",
                        publishedAt = 1_000L,
                    ),
                ),
            ).single()
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun search(
        embedder: ArticleEmbedder,
    ) = ArticleSemanticSearch(
        embeddings = cache,
        embedder = embedder,
        modelId = MODEL_ID,
        dimension = DIMENSION,
    )

    @Test
    fun `no cached vectors skips the model`() = runBlocking {
        val embedder = FakeEmbedder(EmbeddingResult.Failure(EmbeddingFailure.INFERENCE_FAILED))

        val result = search(embedder).search("juros")

        assertEquals(SemanticSearchResult.NoVectors, result)
        assertEquals(0, embedder.calls)
    }

    @Test
    fun `a missing model is reported as unavailable`() = runBlocking {
        cache.save(embedding())
        val embedder = FakeEmbedder(
            EmbeddingResult.Failure(EmbeddingFailure.MODEL_UNAVAILABLE),
        )

        val result = search(embedder).search("juros")

        assertEquals(SemanticSearchResult.Unavailable, result)
    }

    @Test
    fun `a valid query returns the vector and cached articles`() = runBlocking {
        cache.save(embedding())
        val embedder = FakeEmbedder(EmbeddingResult.Success(listOf(floatArrayOf(1f, 0f))))

        val result = search(embedder).search("juros")

        assertTrue(result is SemanticSearchResult.Ranked)
        result as SemanticSearchResult.Ranked
        assertEquals(1.0, result.similarities.getValue(articleId), 0.0001)
        assertTrue(embedder.lastInput!!.startsWith(EmbeddingTextBuilder.QUERY_PREFIX))
        assertTrue(embedder.lastInput!!.endsWith("juros"))
    }

    @Test
    fun `an invalid query vector fails instead of poisoning ranking`() = runBlocking {
        cache.save(embedding())
        val embedder = FakeEmbedder(EmbeddingResult.Success(listOf(floatArrayOf(1f))))

        val result = search(embedder).search("juros")

        assertEquals(SemanticSearchResult.Failed(EmbeddingFailure.INVALID_OUTPUT), result)
    }

    @Test
    fun `vectors from another model are ignored`() = runBlocking {
        cache.save(embedding(modelId = "other.litertlm"))
        val embedder = FakeEmbedder(EmbeddingResult.Success(listOf(floatArrayOf(1f, 0f))))

        val result = search(embedder).search("juros")

        assertEquals(SemanticSearchResult.NoVectors, result)
        assertEquals(0, embedder.calls)
    }

    private fun embedding(modelId: String = MODEL_ID) = ArticleEmbedding(
        articleId = articleId,
        modelId = modelId,
        dimension = DIMENSION,
        vector = floatArrayOf(1f, 0f),
        createdAt = 1_000L,
    )

    /** Records whether the model was reached and echoes the prepared query. */
    private class FakeEmbedder(
        private val result: EmbeddingResult,
    ) : ArticleEmbedder {
        var calls = 0
        var lastInput: String? = null

        override suspend fun embed(texts: List<String>): EmbeddingResult {
            calls++
            lastInput = texts.singleOrNull()
            return result
        }
    }

    private companion object {
        const val MODEL_ID = "model.litertlm"
        const val DIMENSION = 2
    }
}
