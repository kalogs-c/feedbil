package com.kalogsc.feedbil.data.local

import com.kalogsc.feedbil.data.local.entity.FeedTagEntity
import com.kalogsc.feedbil.data.local.entity.TagEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TagStorageTest {

    private lateinit var database: FeedbilDatabase
    private lateinit var feedDao: FeedDao
    private lateinit var tagDao: TagDao

    @Before
    fun setUp() {
        database = createInMemoryDatabase(testContext())
        feedDao = database.feedDao()
        tagDao = database.tagDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `tags are read back in case-insensitive alphabetical order`() = runBlocking {
        tagDao.insert(tagEntity(name = "tech"))
        tagDao.insert(tagEntity(name = "Android"))
        tagDao.insert(tagEntity(name = "Books"))

        assertEquals(
            listOf("Android", "Books", "tech"),
            tagDao.getAll().map { it.name },
        )
        assertEquals(listOf("Android", "Books", "tech"), tagDao.observeAll().first().map { it.name })
    }

    @Test
    fun `the same tag name cannot be stored twice ignoring case`() = runBlocking {
        tagDao.insert(tagEntity(name = "Tech"))

        // Inserts ignore conflicts so a concurrent create can re-read the winner.
        assertEquals(-1L, tagDao.insert(tagEntity(name = "tech")))
        assertEquals(listOf("Tech"), tagDao.getAll().map { it.name })
    }

    @Test
    fun `a tag can be attached to several feeds`() = runBlocking {
        val firstFeed = feedDao.insert(feedEntity(url = "https://one.example.com/rss"))
        val secondFeed = feedDao.insert(feedEntity(url = "https://two.example.com/rss"))
        val tech = tagDao.insert(tagEntity(name = "Tech"))
        val news = tagDao.insert(tagEntity(name = "News"))
        tagDao.insertFeedTags(
            listOf(
                FeedTagEntity(firstFeed, tech),
                FeedTagEntity(firstFeed, news),
                FeedTagEntity(secondFeed, tech),
            ),
        )

        assertEquals(listOf("News", "Tech"), tagDao.getByFeed(firstFeed).map { it.name })
        assertEquals(listOf("Tech"), tagDao.getByFeed(secondFeed).map { it.name })
    }

    @Test
    fun `deleting a feed removes its assignments but keeps the tags`() = runBlocking {
        val removedFeed = feedDao.insert(feedEntity(url = "https://removed.example.com/rss"))
        val keptFeed = feedDao.insert(feedEntity(url = "https://kept.example.com/rss"))
        val tech = tagDao.insert(tagEntity(name = "Tech"))
        tagDao.insertFeedTags(
            listOf(FeedTagEntity(removedFeed, tech), FeedTagEntity(keptFeed, tech)),
        )

        feedDao.deleteById(removedFeed)

        assertTrue(tagDao.getByFeed(removedFeed).isEmpty())
        assertEquals(listOf(tech), tagDao.getByFeed(keptFeed).map { it.id })
        assertEquals(listOf("Tech"), tagDao.getAll().map { it.name })
    }

    @Test
    fun `a tag can be found, renamed, recoloured and deleted by id`() = runBlocking {
        val id = tagDao.insert(tagEntity(name = "Tech"))

        assertEquals("Tech", tagDao.findById(id)?.name)
        assertEquals(1, tagDao.update(id, "News", "#123456"))
        assertEquals(TagEntity(id, "News", "#123456"), tagDao.findById(id))
        assertEquals(0, tagDao.update(999L, "Gone", "#123456"))

        tagDao.deleteById(id)

        assertEquals(null, tagDao.findById(id))
    }

    @Test
    fun `feed ids for a tag reflect its current assignments`() = runBlocking {
        val first = feedDao.insert(feedEntity(url = "https://one.example.com/rss"))
        val second = feedDao.insert(feedEntity(url = "https://two.example.com/rss"))
        val tech = tagDao.insert(tagEntity(name = "Tech"))
        tagDao.insertFeedTags(listOf(FeedTagEntity(first, tech)))

        assertEquals(listOf(first), tagDao.getFeedIdsForTag(tech))

        tagDao.deleteTagFeeds(tech)
        tagDao.insertFeedTags(listOf(FeedTagEntity(second, tech)))

        assertEquals(listOf(second), tagDao.getFeedIdsForTag(tech))
    }

    @Test
    fun `deleting a tag removes its assignments`() = runBlocking {
        val feed = feedDao.insert(feedEntity())
        val tech = tagDao.insert(tagEntity(name = "Tech"))
        tagDao.insertFeedTags(listOf(FeedTagEntity(feed, tech)))

        database.openHelper.writableDatabase.execSQL("DELETE FROM tags WHERE id = $tech")

        assertTrue(tagDao.getByFeed(feed).isEmpty())
    }

    @Test
    fun `replacing a feed's assignments drops the old selection`() = runBlocking {
        val feed = feedDao.insert(feedEntity())
        val tech = tagDao.insert(tagEntity(name = "Tech"))
        val news = tagDao.insert(tagEntity(name = "News"))
        tagDao.insertFeedTags(listOf(FeedTagEntity(feed, tech)))

        tagDao.deleteFeedTags(feed)
        tagDao.insertFeedTags(listOf(FeedTagEntity(feed, news)))

        assertEquals(listOf("News"), tagDao.getByFeed(feed).map { it.name })
    }

    private fun tagEntity(name: String, color: String = "#EF767A") = TagEntity(
        name = name,
        color = color,
    )
}
