package com.kalogsc.feedbil.data

import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.feedEntity
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.TAG_COLOR_PALETTE
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class TagRepositoryTest {

    private val database = createInMemoryDatabase(testContext())
    private val repository = TagRepository(database, Random(SEED))

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `create trims the name and assigns a palette colour`() = runBlocking {
        val tag = repository.create("  Tech  ")

        assertEquals("Tech", tag.name)
        assertTrue(tag.colorHex in TAG_COLOR_PALETTE)
        assertEquals(listOf(tag), repository.getAll())
    }

    @Test
    fun `create reuses an existing tag ignoring case`() = runBlocking {
        val first = repository.create("Tech")

        val again = repository.create("  TECH ")

        assertEquals(first, again)
        assertEquals(1, repository.getAll().size)
    }

    @Test
    fun `new tags avoid colours already in use until the palette runs out`() = runBlocking {
        val tags = (1..TAG_COLOR_PALETTE.size).map { repository.create("Tag $it") }

        assertEquals(TAG_COLOR_PALETTE.size, tags.map { it.colorHex }.toSet().size)
        assertTrue(tags.all { it.colorHex !in listOf("#000000", "#9CD3B3") })

        val reused = repository.create("One more")
        assertTrue(reused.colorHex in TAG_COLOR_PALETTE)
    }

    @Test
    fun `setting feed tags replaces the selection and skips unknown ids`() = runBlocking {
        val feedId = database.feedDao().insert(feedEntity())
        val tech = repository.create("Tech")
        val news = repository.create("News")
        repository.setFeedTags(feedId, setOf(tech.id, 999L))

        repository.setFeedTags(feedId, setOf(news.id, news.id, 999L))

        assertEquals(listOf(news), repository.getByFeed(feedId))
    }

    @Test
    fun `observeAll emits tags created after collection starts`() = runBlocking {
        val seen = mutableListOf<List<String>>()
        val firstEmission = CompletableDeferred<Unit>()
        val collect = CoroutineScope(Dispatchers.Default).launch {
            repository.observeAll().collect { tags ->
                seen.add(tags.map { it.name })
                firstEmission.complete(Unit)
            }
        }
        withTimeout(2_000L) { firstEmission.await() }
        assertTrue(seen.first().isEmpty())

        repository.create("Tech")
        withTimeout(2_000L) {
            while (seen.lastOrNull().orEmpty() != listOf("Tech")) {
                kotlinx.coroutines.delay(10L)
            }
        }
        collect.cancel()

        assertTrue(seen.first().isEmpty())
        assertEquals(listOf("Tech"), seen.last())
    }

    private companion object {
        const val SEED = 42
    }
}
