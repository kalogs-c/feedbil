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
    fun `update trims the name and stores the chosen colour`() = runBlocking {
        val tag = repository.create("Tech")

        val updated = tag.copy(name = "News", colorHex = "#123456")

        val result = repository.update(tag.id, "  News  ", "#123456")

        assertEquals(TagUpdateResult.Success(updated), result)
        assertEquals(listOf(updated), repository.getAll())
    }

    @Test
    fun `update rejects a duplicate name but allows a tag to keep its own`() = runBlocking {
        val tech = repository.create("Tech")
        val news = repository.create("News")

        val duplicate = repository.update(tech.id, "nEwS", "#123456")
        val unchanged = repository.update(tech.id, "  tech  ", tech.colorHex)

        assertEquals(TagUpdateResult.Failure(TagUpdateError.DUPLICATE_NAME), duplicate)
        // Keeping the tag's own name preserves the casing the user types.
        assertEquals(TagUpdateResult.Success(tech.copy(name = "tech")), unchanged)
    }

    @Test
    fun `update rejects invalid names, colours and unknown tags`() = runBlocking {
        val tag = repository.create("Tech")

        assertEquals(
            TagUpdateResult.Failure(TagUpdateError.INVALID_NAME),
            repository.update(tag.id, "   ", "#123456"),
        )
        assertEquals(
            TagUpdateResult.Failure(TagUpdateError.INVALID_COLOR),
            repository.update(tag.id, "News", "#FFF"),
        )
        assertEquals(
            TagUpdateResult.Failure(TagUpdateError.NOT_FOUND),
            repository.update(999L, "News", "#123456"),
        )
        assertEquals(listOf(tag), repository.getAll())
    }

    @Test
    fun `delete removes the tag and its assignments but keeps feeds`() = runBlocking {
        val feedId = database.feedDao().insert(feedEntity())
        val tag = repository.create("Tech")
        repository.setFeedTags(feedId, setOf(tag.id))

        repository.delete(tag.id)

        assertEquals(null, repository.getById(tag.id))
        assertTrue(repository.getByFeed(feedId).isEmpty())
        assertEquals(1, database.feedDao().getAll().size)
    }

    @Test
    fun `setTagFeeds replaces only this tag's links and skips unknown feeds`() = runBlocking {
        val first = database.feedDao().insert(feedEntity(url = "https://one.example.com/rss"))
        val second = database.feedDao().insert(feedEntity(url = "https://two.example.com/rss"))
        val tech = repository.create("Tech")
        val news = repository.create("News")
        repository.setFeedTags(first, setOf(tech.id, news.id))

        repository.setTagFeeds(tech.id, setOf(second, 999L))

        assertEquals(setOf(second), repository.getFeedIds(tech.id))
        assertEquals(listOf(news), repository.getByFeed(first))
        assertEquals(listOf(tech), repository.getByFeed(second))
        repository.setTagFeeds(999L, setOf(first))
        assertEquals(setOf(second), repository.getFeedIds(tech.id))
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
