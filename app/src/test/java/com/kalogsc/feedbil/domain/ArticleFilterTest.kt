package com.kalogsc.feedbil.domain

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleFilter
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleFilterTest {

    private val tech = Tag(id = 1, name = "Tech", colorHex = "#EF767A")
    private val news = Tag(id = 2, name = "News", colorHex = "#64B5F6")
    private val firstFeedArticle = item(id = 1, feedId = 10, tags = listOf(tech, news))
    private val secondFeedArticle = item(id = 2, feedId = 20, tags = listOf(tech), read = true)
    private val anotherFirstFeedArticle = item(id = 3, feedId = 10)
    private val all = listOf(firstFeedArticle, secondFeedArticle, anotherFirstFeedArticle)

    @Test
    fun `All is the empty inactive filter that matches everything`() {
        assertEquals(ArticleFilter(), ArticleFilter.All)
        assertTrue(all.all(ArticleFilter.All::matches))
        assertFalse(ArticleFilter.All.isActive)
    }

    @Test
    fun `feedId keeps only that feed's articles`() {
        val filter = ArticleFilter(feedId = 10)

        assertEquals(
            listOf(firstFeedArticle, anotherFirstFeedArticle),
            all.filter(filter::matches),
        )
        assertTrue(filter.isActive)
    }

    @Test
    fun `feedId matches nothing for an unknown feed`() {
        assertFalse(all.any(ArticleFilter(feedId = 99)::matches))
    }

    @Test
    fun `feedId handles an empty list`() {
        assertTrue(emptyList<ArticleListItem>().filter(ArticleFilter(feedId = 10)::matches).isEmpty())
    }

    @Test
    fun `feedId combines with unreadOnly`() {
        val filter = ArticleFilter(feedId = 10, unreadOnly = true)

        assertEquals(
            listOf(firstFeedArticle, anotherFirstFeedArticle),
            all.filter(filter::matches),
        )
    }

    @Test
    fun `tagIds requires every selected tag (AND)`() {
        assertEquals(listOf(firstFeedArticle), all.filter(ArticleFilter(tagIds = setOf(1, 2))::matches))
        assertEquals(
            listOf(firstFeedArticle, secondFeedArticle),
            all.filter(ArticleFilter(tagIds = setOf(1))::matches),
        )
    }

    @Test
    fun `tagIds with an unknown tag matches nothing`() {
        assertFalse(ArticleFilter(tagIds = setOf(99)).matches(firstFeedArticle))
    }

    @Test
    fun `unreadOnly keeps only articles never opened`() {
        assertEquals(
            listOf(firstFeedArticle, anotherFirstFeedArticle),
            all.filter(ArticleFilter(unreadOnly = true)::matches),
        )
    }

    @Test
    fun `unreadOnly combines with tagIds as AND`() {
        val filter = ArticleFilter(tagIds = setOf(1), unreadOnly = true)

        assertEquals(listOf(firstFeedArticle), all.filter(filter::matches))
    }

    @Test
    fun `a feed and tags cannot be combined`() {
        assertThrows(IllegalArgumentException::class.java) {
            ArticleFilter(feedId = 10, tagIds = setOf(1))
        }
    }

    @Test
    fun `copy enforces the same invariant and can drop the feed`() {
        assertThrows(IllegalArgumentException::class.java) {
            ArticleFilter(feedId = 10).copy(tagIds = setOf(1))
        }
        assertEquals(
            ArticleFilter(unreadOnly = true),
            ArticleFilter(feedId = 10, unreadOnly = true).copy(feedId = null),
        )
    }

    private fun item(
        id: Long,
        feedId: Long,
        tags: List<Tag> = emptyList(),
        read: Boolean = false,
    ) = ArticleListItem(
        article = Article(
            id = id,
            feedId = feedId,
            guid = null,
            link = "https://example.com/$id",
            title = "Title $id",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = id,
            lastReadAt = if (read) id else null,
        ),
        feedName = "Feed $feedId",
        tags = tags,
    )
}
