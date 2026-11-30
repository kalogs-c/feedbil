package com.kalogsc.feedbil.data

import android.content.Context
import com.kalogsc.feedbil.data.local.ArticleDao
import com.kalogsc.feedbil.data.local.FeedDao
import com.kalogsc.feedbil.data.local.FeedbilDatabase
import com.kalogsc.feedbil.data.local.articleEntity
import com.kalogsc.feedbil.data.local.createInMemoryDatabase
import com.kalogsc.feedbil.data.local.feedEntity
import com.kalogsc.feedbil.data.local.testContext
import com.kalogsc.feedbil.domain.RetentionSettings
import com.kalogsc.feedbil.domain.model.Article
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class ArticleRepositoryTest {

    private val now = 1_800_000_000_000L
    private var currentTime = now

    private lateinit var context: Context
    private lateinit var database: FeedbilDatabase
    private lateinit var feedDao: FeedDao
    private lateinit var articleDao: ArticleDao
    private lateinit var retentionSettings: FakeRetentionSettingsStore
    private lateinit var repository: ArticleRepository

    @Before
    fun setUp() {
        context = testContext()
        database = createInMemoryDatabase(context)
        feedDao = database.feedDao()
        articleDao = database.articleDao()
        retentionSettings = FakeRetentionSettingsStore()
        repository = ArticleRepository(database, clock = { currentTime }, retentionSettings = retentionSettings)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun createFeed(url: String = "https://example.com/rss"): Long =
        feedDao.insert(feedEntity(url = url))

    private fun article(
        feedId: Long,
        link: String,
        publishedAt: Long = now,
        lastReadAt: Long? = null,
        imageUrl: String? = null,
    ): Article = Article(
        feedId = feedId,
        guid = null,
        link = link,
        title = "Title",
        description = "Description",
        contentHtml = null,
        author = null,
        publishedAt = publishedAt,
        lastReadAt = lastReadAt,
        imageUrl = imageUrl,
    )

    @Test
    fun `storing more than a hundred articles keeps the newest hundred`() = runBlocking {
        val feedId = createFeed()
        val minute = Duration.ofMinutes(1).toMillis()

        val inserted = repository.store(
            feedId,
            (1..105).map { index ->
                article(
                    feedId = feedId,
                    link = "https://example.com/$index",
                    publishedAt = now - (105 - index) * minute,
                )
            },
        )

        assertEquals(105, inserted)
        assertEquals(100, repository.countByFeed(feedId))
        val stored = repository.getByFeed(feedId)
        assertEquals(now, stored.first().publishedAt)
        assertEquals(now - 99 * minute, stored.last().publishedAt)
    }

    @Test
    fun `articles expire seven days after their stored publication date`() = runBlocking {
        val feedId = createFeed()
        currentTime = now - Duration.ofDays(8).toMillis()
        repository.store(
            feedId,
            listOf(article(feedId = feedId, link = "https://example.com/old", publishedAt = currentTime)),
        )
        assertEquals(1, repository.countByFeed(feedId))

        currentTime = now
        repository.store(
            feedId,
            listOf(article(feedId = feedId, link = "https://example.com/new", publishedAt = currentTime)),
        )

        assertEquals(listOf("https://example.com/new"), repository.getByFeed(feedId).map { it.link })
    }

    @Test
    fun `storing the same entries twice stores nothing the second time`() = runBlocking {
        val feedId = createFeed()
        val articles = (1..3).map { article(feedId = feedId, link = "https://example.com/$it") }

        assertEquals(3, repository.store(feedId, articles))
        assertEquals(0, repository.store(feedId, articles))
        assertEquals(3, repository.countByFeed(feedId))
    }

    @Test
    fun `storing backfills the image url for an existing article`() = runBlocking {
        val feedId = createFeed()
        val original = article(feedId = feedId, link = "https://example.com/post")
        repository.store(feedId, listOf(original))
        val articleId = articleDao.findRefreshStateByFeed(feedId).single().id
        assertNull(articleDao.findById(articleId)?.imageUrl)

        repository.store(
            feedId,
            listOf(original.copy(imageUrl = "https://img.example.com/cover.jpg")),
        )
        assertEquals("https://img.example.com/cover.jpg", articleDao.findById(articleId)?.imageUrl)

        // A refresh without an image clears the previous value, like audio.
        repository.store(feedId, listOf(original))
        assertNull(articleDao.findById(articleId)?.imageUrl)
    }

    @Test
    fun `storing an empty batch is a no-op`() = runBlocking {
        val feedId = createFeed()

        assertEquals(0, repository.store(feedId, emptyList()))
        assertEquals(0, repository.countByFeed(feedId))
    }

    @Test
    fun `storing an empty batch still applies retention`() = runBlocking {
        val feedId = createFeed()
        val expired = now - Duration.ofDays(8).toMillis()
        articleDao.insertAll(
            listOf(
                articleEntity(feedId = feedId, link = "https://example.com/old", publishedAt = expired),
                articleEntity(feedId = feedId, link = "https://example.com/new", publishedAt = now),
            ),
        )

        assertEquals(0, repository.store(feedId, emptyList()))

        assertEquals(listOf("https://example.com/new"), repository.getByFeed(feedId).map { it.link })
    }

    @Test
    fun `storing an unchanged batch still applies retention`() = runBlocking {
        val feedId = createFeed()
        val original = article(feedId = feedId, link = "https://example.com/old", publishedAt = now)
        repository.store(feedId, listOf(original))
        currentTime = now + Duration.ofDays(8).toMillis()

        val result = repository.storeTracking(feedId, listOf(original))

        assertEquals(0, result.insertedCount)
        assertEquals(emptyList<Long>(), result.survivingNewIds)
        assertEquals(0, repository.countByFeed(feedId))
    }

    @Test
    fun `storing articles from another feed is rejected`() = runBlocking {
        val feedId = createFeed()

        try {
            repository.store(feedId, listOf(article(feedId = feedId + 1, link = "https://example.com/1")))
            fail("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertEquals(0, repository.countByFeed(feedId))
        }
    }

    @Test
    fun `pruneAll drops expired articles from every feed and keeps recent ones`() = runBlocking {
        val first = createFeed("https://first.example.com/rss")
        val second = createFeed("https://second.example.com/rss")
        val expired = now - Duration.ofDays(8).toMillis()
        articleDao.insertAll(
            listOf(
                articleEntity(feedId = first, link = "https://first.example.com/old", publishedAt = expired),
                articleEntity(feedId = first, link = "https://first.example.com/new", publishedAt = now),
                articleEntity(feedId = second, link = "https://second.example.com/old", publishedAt = expired),
            ),
        )

        repository.pruneAll()

        assertEquals(listOf("https://first.example.com/new"), repository.getByFeed(first).map { it.link })
        assertTrue(repository.getByFeed(second).isEmpty())
    }

    @Test
    fun `pruneAll trims each feed to a hundred newest articles regardless of read state`() = runBlocking {
        val feeds = listOf(
            createFeed("https://first.example.com/rss") to "first",
            createFeed("https://second.example.com/rss") to "second",
        )
        val minute = Duration.ofMinutes(1).toMillis()
        articleDao.insertAll(
            feeds.flatMap { (feedId, host) ->
                val unread = (1..100).map { index ->
                    articleEntity(
                        feedId = feedId,
                        link = "https://$host.example.com/unread-$index",
                        publishedAt = now - (106 - index) * minute,
                    )
                }
                val read = (1..5).map { index ->
                    articleEntity(
                        feedId = feedId,
                        link = "https://$host.example.com/read-$index",
                        publishedAt = now - index * minute,
                        lastReadAt = now - index * minute,
                    )
                }
                unread + read
            },
        )

        repository.pruneAll()

        feeds.forEach { (feedId, host) ->
            val links = repository.getByFeed(feedId).map { it.link }
            val expected = (1..5).map { "https://$host.example.com/read-$it" } +
                (100 downTo 6).map { "https://$host.example.com/unread-$it" }
            assertEquals(100, links.size)
            assertEquals(expected, links)
        }
    }

    @Test
    fun `configured age limit replaces the seven day default`() = runBlocking {
        val feedId = createFeed()
        retentionSettings.save(RetentionSettings(maxAgeDays = 2, maxArticlesPerFeed = 100))
        articleDao.insertAll(
            listOf(
                articleEntity(
                    feedId = feedId,
                    link = "https://example.com/old",
                    publishedAt = now - Duration.ofDays(3).toMillis(),
                ),
                articleEntity(
                    feedId = feedId,
                    link = "https://example.com/recent",
                    publishedAt = now - Duration.ofDays(1).toMillis(),
                ),
            ),
        )

        repository.pruneAll()

        assertEquals(listOf("https://example.com/recent"), repository.getByFeed(feedId).map { it.link })
    }

    @Test
    fun `disabled age rule keeps articles older than seven days`() = runBlocking {
        val feedId = createFeed()
        retentionSettings.save(RetentionSettings(maxAgeDays = null, maxArticlesPerFeed = 100))
        articleDao.insertAll(
            listOf(
                articleEntity(
                    feedId = feedId,
                    link = "https://example.com/old",
                    publishedAt = now - Duration.ofDays(30).toMillis(),
                ),
            ),
        )

        repository.pruneAll()

        assertEquals(1, repository.countByFeed(feedId))
    }

    @Test
    fun `configured count limit replaces the hundred article default`() = runBlocking {
        val feedId = createFeed()
        retentionSettings.save(RetentionSettings(maxAgeDays = 7, maxArticlesPerFeed = 3))
        val minute = Duration.ofMinutes(1).toMillis()

        repository.store(
            feedId,
            (1..5).map { index ->
                article(
                    feedId = feedId,
                    link = "https://example.com/$index",
                    publishedAt = now - (6 - index) * minute,
                )
            },
        )

        assertEquals(
            (5 downTo 3).map { "https://example.com/$it" },
            repository.getByFeed(feedId).map { it.link },
        )
    }

    @Test
    fun `age still expires articles while the count rule is disabled`() = runBlocking {
        val feedId = createFeed()
        retentionSettings.save(RetentionSettings(maxAgeDays = 7, maxArticlesPerFeed = null))
        val minute = Duration.ofMinutes(1).toMillis()
        articleDao.insertAll(
            (1..105).map { index ->
                articleEntity(
                    feedId = feedId,
                    link = "https://example.com/recent-$index",
                    publishedAt = now - index * minute,
                )
            } + articleEntity(
                feedId = feedId,
                link = "https://example.com/old",
                publishedAt = now - Duration.ofDays(8).toMillis(),
            ),
        )

        repository.store(feedId, emptyList())

        assertEquals(105, repository.countByFeed(feedId))
        assertTrue(repository.getByFeed(feedId).none { it.link == "https://example.com/old" })
    }

    @Test
    fun `disabled count rule keeps every article`() = runBlocking {
        val feedId = createFeed()
        retentionSettings.save(RetentionSettings(maxAgeDays = null, maxArticlesPerFeed = null))
        val minute = Duration.ofMinutes(1).toMillis()

        repository.store(
            feedId,
            (1..105).map { index ->
                article(feedId = feedId, link = "https://example.com/$index", publishedAt = index * minute)
            },
        )

        assertEquals(105, repository.countByFeed(feedId))
    }

    @Test
    fun `marking an article read exposes it as read`() = runBlocking {
        val feedId = createFeed()
        repository.store(feedId, listOf(article(feedId = feedId, link = "https://example.com/1")))
        val stored = repository.getByFeed(feedId).single()
        assertFalse(stored.isRead)

        repository.markRead(stored.id)

        val read = repository.getByFeed(feedId).single()
        assertTrue(read.isRead)
        assertEquals(now, read.lastReadAt)
    }

    @Test
    fun `a summary is cached and overwritten through the repository`() = runBlocking {
        val feedId = createFeed()
        repository.store(feedId, listOf(article(feedId = feedId, link = "https://example.com/1")))
        val id = repository.getByFeed(feedId).single().id
        assertNull(repository.getSummary(id))

        repository.saveSummary(id, "Resumo")

        assertEquals("Resumo", repository.getSummary(id))
        repository.saveSummary(id, "Novo resumo")
        assertEquals("Novo resumo", repository.getSummary(id))
    }

    @Test
    fun `clearing summaries keeps articles and removes only cached output`() = runBlocking {
        val feedId = createFeed()
        repository.store(feedId, listOf(article(feedId = feedId, link = "https://example.com/1")))
        val id = repository.getByFeed(feedId).single().id
        repository.saveSummary(id, "Resumo")

        repository.clearSummaries()

        assertNull(repository.getSummary(id))
        assertEquals(1, repository.getByFeed(feedId).size)
    }
}
