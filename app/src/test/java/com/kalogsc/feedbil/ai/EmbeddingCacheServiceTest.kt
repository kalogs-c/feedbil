package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.ArticleEmbeddingRepository
import com.kalogsc.feedbil.data.local.articleEntity
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.entity.toDomain
import com.kalogsc.feedbil.data.local.feedEntity
import com.kalogsc.feedbil.domain.model.Article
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
class EmbeddingCacheServiceTest {

    private lateinit var database: com.kalogsc.feedbil.data.local.FeedbilDatabase
    private lateinit var cache: ArticleEmbeddingRepository
    private var feedId = 0L
    private var articleIndex = 0
    private var clock = 5_000L

    @Before
    fun setUp() {
        database = createInMemoryDatabase(com.kalogsc.feedbil.data.local.testContext())
        cache = ArticleEmbeddingRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun storeArticle(html: String?): Article {
        if (feedId == 0L) feedId = database.feedDao().insert(feedEntity())
        articleIndex++
        val id = database.articleDao().insertAll(
            listOf(
                articleEntity(
                    feedId = feedId,
                    link = "https://example.com/post-$articleIndex",
                    publishedAt = 1_000L,
                ).copy(contentHtml = html, title = "Título"),
            ),
        ).single()
        return database.articleDao().findById(id)!!.toDomain()
    }

    private fun service(
        embedder: FakeEmbedder,
        articles: List<Article>,
        maxPerRun: Int = 10,
        modelId: String = "model.litertlm",
        dimension: Int = 2,
    ) = EmbeddingCacheService(
        articles = { articles },
        cache = cache,
        embedder = embedder,
        clock = { clock },
        modelId = modelId,
        dimension = dimension,
        maxPerRun = maxPerRun,
    )

    private suspend fun longHtml(index: Int) =
        "<p>${"Texto longo sobre tecnologia número $index. ".repeat(3)}</p>"

    @Test
    fun `missing embeddings are computed and stored with model metadata`() = runBlocking {
        val articles = listOf(storeArticle(longHtml(1)), storeArticle(longHtml(2)))
        val embedder = FakeEmbedder(
            EmbeddingResult.Success(listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f))),
        )

        val result = service(embedder, articles).ensureEmbeddings()

        assertEquals(EmbeddingCacheResult.Stored(2), result)
        assertEquals(1, embedder.calls)
        assertTrue(embedder.lastTexts.all { it.startsWith(EmbeddingTextBuilder.DOCUMENT_PREFIX) })
        val stored = cache.all()
        assertEquals(2, stored.size)
        assertTrue(stored.all { it.modelId == "model.litertlm" && it.dimension == 2 })
        assertTrue(stored.all { it.createdAt == 5_000L })
    }

    @Test
    fun `a complete cache skips without calling the embedder`() = runBlocking {
        val articles = listOf(storeArticle(longHtml(1)))
        val embedder = FakeEmbedder(EmbeddingResult.Success(listOf(floatArrayOf(1f, 0f))))
        service(embedder, articles).ensureEmbeddings()

        val calls = embedder.calls
        assertEquals(EmbeddingCacheResult.Skipped, service(embedder, articles).ensureEmbeddings())
        assertEquals(calls, embedder.calls)
    }

    @Test
    fun `a changed model id or dimension makes rows stale`() = runBlocking {
        val article = storeArticle(longHtml(1))
        val embedder = FakeEmbedder(EmbeddingResult.Success(listOf(floatArrayOf(1f, 0f))))

        service(embedder, listOf(article), modelId = "old.litertlm").ensureEmbeddings()
        assertEquals(EmbeddingCacheResult.Stored(1), service(embedder, listOf(article)).ensureEmbeddings())
        assertEquals("model.litertlm", cache.get(article.id)?.modelId)

        val vector3 = FakeEmbedder(EmbeddingResult.Success(listOf(floatArrayOf(1f, 0f, 0f))))
        assertEquals(
            EmbeddingCacheResult.Stored(1),
            service(vector3, listOf(article), dimension = 3).ensureEmbeddings(),
        )
        assertEquals(3, cache.get(article.id)?.dimension)
    }

    @Test
    fun `articles without enough text are skipped`() = runBlocking {
        val short = storeArticle("<p>Curto</p>")
        val good = storeArticle(longHtml(1))
        val embedder = FakeEmbedder(EmbeddingResult.Success(listOf(floatArrayOf(1f, 0f))))

        assertEquals(
            EmbeddingCacheResult.Stored(1),
            service(embedder, listOf(short, good)).ensureEmbeddings(),
        )
        assertEquals(1, cache.all().size)
        assertEquals(good.id, cache.all().single().articleId)
    }

    @Test
    fun `only maxPerRun vectors are computed per pass`() = runBlocking {
        val articles = listOf(storeArticle(longHtml(1)), storeArticle(longHtml(2)), storeArticle(longHtml(3)))
        val embedder = FakeEmbedder(
            EmbeddingResult.Success(listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f))),
        )

        assertEquals(
            EmbeddingCacheResult.Stored(2),
            service(embedder, articles, maxPerRun = 2).ensureEmbeddings(),
        )
        assertEquals(2, cache.all().size)
    }

    @Test
    fun `failures and malformed vectors write nothing`() = runBlocking {
        val article = storeArticle(longHtml(1))
        val failed = FakeEmbedder(EmbeddingResult.Failure(EmbeddingFailure.INFERENCE_FAILED))
        assertEquals(
            EmbeddingCacheResult.Failed(EmbeddingFailure.INFERENCE_FAILED),
            service(failed, listOf(article)).ensureEmbeddings(),
        )

        val malformed = FakeEmbedder(EmbeddingResult.Success(listOf(floatArrayOf(1f))))
        assertEquals(
            EmbeddingCacheResult.Failed(EmbeddingFailure.INVALID_OUTPUT),
            service(malformed, listOf(article)).ensureEmbeddings(),
        )
        assertTrue(cache.all().isEmpty())
    }

    @Test
    fun `stale rows beyond the cap are removed before selection`() = runBlocking {
        val articles = List(12) { storeArticle(longHtml(it)) }
        articles.forEach { article ->
            cache.save(
                ArticleEmbedding(
                    articleId = article.id,
                    modelId = "old.litertlm",
                    dimension = 2,
                    vector = floatArrayOf(1f, 0f),
                    createdAt = 1_000L,
                ),
            )
        }
        val embedder = FakeEmbedder(
            EmbeddingResult.Success(List(10) { floatArrayOf(0.6f, 0.8f) }),
        )

        assertEquals(
            EmbeddingCacheResult.Stored(10),
            service(embedder, articles).ensureEmbeddings(),
        )
        assertEquals(10, cache.all().size)
        assertEquals(10, cache.valid("model.litertlm", 2).size)
    }

    @Test
    fun `non finite embedder output writes nothing`() = runBlocking {
        val article = storeArticle(longHtml(1))
        val embedder = FakeEmbedder(
            EmbeddingResult.Success(listOf(floatArrayOf(Float.NaN, 0f))),
        )

        assertEquals(
            EmbeddingCacheResult.Failed(EmbeddingFailure.INVALID_OUTPUT),
            service(embedder, listOf(article)).ensureEmbeddings(),
        )
        assertTrue(cache.all().isEmpty())
    }

    private class FakeEmbedder(
        private val result: EmbeddingResult,
    ) : ArticleEmbedder {
        var calls = 0
        var lastTexts: List<String> = emptyList()

        override suspend fun embed(texts: List<String>): EmbeddingResult {
            calls++
            lastTexts = texts
            return result
        }
    }
}
