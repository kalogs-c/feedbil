package com.kalogsc.feedbil.data.local

import com.kalogsc.feedbil.data.RecommendationRepository
import com.kalogsc.feedbil.domain.model.Recommendation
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
class RecommendationStorageTest {

    private lateinit var database: FeedbilDatabase
    private lateinit var repository: RecommendationRepository
    private var clock = 42_000L

    @Before
    fun setUp() {
        database = createInMemoryDatabase(testContext())
        repository = RecommendationRepository(database) { clock }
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

    @Test
    fun `all fields and timestamps survive a round trip`() = runBlocking {
        val articleId = storeArticle()
        val recommendation = Recommendation(
            articleId = articleId,
            selectedAt = 1_500L,
            explanation = "Pode interessar pelo tema",
            score = 0.75,
        )
        repository.record(recommendation)

        assertEquals(recommendation, repository.get(articleId))
        assertEquals(listOf(recommendation), repository.all())
        assertEquals(recommendation, repository.pending())

        repository.markDelivered(articleId)
        assertEquals(42_000L, repository.get(articleId)?.deliveredAt)
        // Delivery removes it from the pending queue; opening is a separate event.
        assertNull(repository.pending())

        clock = 43_000L
        repository.markDelivered(articleId)
        repository.markOpened(articleId)
        val stored = repository.get(articleId)
        assertEquals(42_000L, stored?.deliveredAt)
        assertEquals(43_000L, stored?.openedAt)
        assertNull(repository.pending())
    }

    @Test
    fun `the same article cannot be recorded twice and keeps its state`() = runBlocking {
        val articleId = storeArticle()
        val first = Recommendation(articleId = articleId, selectedAt = 1_000L, score = 0.2)
        repository.record(first)
        repository.markDelivered(articleId)
        repository.record(first.copy(selectedAt = 2_000L, score = 0.9, skipReason = "LOW_SCORE"))

        assertEquals(1, repository.all().size)
        assertEquals(first.copy(deliveredAt = 42_000L), repository.get(articleId))
    }

    @Test
    fun `a skip reason is stored without an explanation or score`() = runBlocking {
        val articleId = storeArticle()
        repository.record(Recommendation(articleId = articleId, selectedAt = 1_000L, skipReason = "ALL_READ"))

        val stored = repository.get(articleId)
        assertEquals("ALL_READ", stored?.skipReason)
        assertNull(stored?.explanation)
        assertNull(stored?.score)
    }

    @Test
    fun `deleting the article cascades to its recommendation`() = runBlocking {
        val articleId = storeArticle()
        repository.record(Recommendation(articleId = articleId, selectedAt = 1_000L))

        database.articleDao().deleteExpiredEverywhere(Long.MAX_VALUE)

        assertNull(repository.get(articleId))
        assertTrue(repository.all().isEmpty())
    }

    @Test
    fun `marking delivery or open after the article is gone is a no-op`() = runBlocking {
        val articleId = storeArticle()
        repository.record(Recommendation(articleId = articleId, selectedAt = 1_000L))
        database.articleDao().deleteExpiredEverywhere(Long.MAX_VALUE)

        repository.markDelivered(articleId)
        repository.markOpened(articleId)

        assertNull(repository.get(articleId))
    }
}
