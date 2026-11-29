package com.kalogsc.feedbil.data.local

import com.kalogsc.feedbil.data.ArticleEmbeddingRepository
import com.kalogsc.feedbil.domain.model.ArticleEmbedding
import com.kalogsc.feedbil.domain.model.VectorCodec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ArticleEmbeddingStorageTest {

    private lateinit var database: FeedbilDatabase
    private lateinit var repository: ArticleEmbeddingRepository

    @Before
    fun setUp() {
        database = createInMemoryDatabase(testContext())
        repository = ArticleEmbeddingRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun storeArticle(): Long {
        val feedId = database.feedDao().insert(feedEntity())
        return database.articleDao().insertAll(
            listOf(articleEntity(feedId = feedId, link = "https://example.com/post", publishedAt = 1_000L)),
        ).single()
    }

    private fun embedding(
        articleId: Long,
        modelId: String = "model.litertlm",
        dimension: Int = 2,
        createdAt: Long = 5_000L,
    ) = ArticleEmbedding(
        articleId = articleId,
        modelId = modelId,
        dimension = dimension,
        vector = floatArrayOf(0.6f, 0.8f),
        createdAt = createdAt,
    )

    @Test
    fun `a vector survives a BLOB round trip`() = runBlocking {
        val articleId = storeArticle()
        val value = embedding(articleId)
        repository.save(value)

        val stored = repository.get(articleId)
        assertEquals(value.articleId, stored?.articleId)
        assertEquals(value.modelId, stored?.modelId)
        assertEquals(value.dimension, stored?.dimension)
        assertEquals(value.createdAt, stored?.createdAt)
        assertEquals(0.6f, stored?.vector?.get(0) ?: 0f, 0f)
        assertEquals(0.8f, stored?.vector?.get(1) ?: 0f, 0f)
        assertEquals(listOf(articleId), repository.all().map { it.articleId })
    }

    @Test
    fun `recording the same article replaces the old vector`() = runBlocking {
        val articleId = storeArticle()
        repository.save(embedding(articleId))
        repository.save(embedding(articleId, modelId = "new-model.litertlm", createdAt = 9_000L))

        assertEquals(1, repository.all().size)
        assertEquals("new-model.litertlm", repository.get(articleId)?.modelId)
        assertEquals(9_000L, repository.get(articleId)?.createdAt)
    }

    @Test
    fun `a malformed BLOB is treated as missing`() = runBlocking {
        val articleId = storeArticle()
        database.articleEmbeddingDao().upsert(
            com.kalogsc.feedbil.data.local.entity.ArticleEmbeddingEntity(
                articleId = articleId,
                modelId = "model.litertlm",
                dimension = 2,
                vector = ByteArray(3),
                createdAt = 5_000L,
            ),
        )

        assertNull(repository.get(articleId))
        assertTrue(repository.all().isEmpty())
    }

    @Test
    fun `deleting the article cascades to its embedding`() = runBlocking {
        val articleId = storeArticle()
        repository.save(embedding(articleId))

        database.articleDao().deleteExpiredEverywhere(Long.MAX_VALUE)

        assertNull(repository.get(articleId))
        assertTrue(repository.all().isEmpty())
    }

    @Test
    fun `codec rejects malformed and non-finite vectors`() {
        assertNull(VectorCodec.decode(ByteArray(3), 2))
        assertNull(
            VectorCodec.decode(VectorCodec.encode(floatArrayOf(Float.NaN, 1f)), 2),
        )
        assertEquals(2, VectorCodec.decode(VectorCodec.encode(floatArrayOf(1f, 2f)), 2)?.size)
    }
}
