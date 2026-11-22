package com.kalogsc.feedbil.domain

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleFilter
import com.kalogsc.feedbil.domain.model.ArticleListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleFilterTest {

    private val firstFeedArticle = item(id = 1, feedId = 10)
    private val secondFeedArticle = item(id = 2, feedId = 20)
    private val anotherFirstFeedArticle = item(id = 3, feedId = 10)
    private val all = listOf(firstFeedArticle, secondFeedArticle, anotherFirstFeedArticle)

    @Test
    fun `All matches every item`() {
        assertTrue(all.all(ArticleFilter.All::matches))
    }

    @Test
    fun `ByFeed keeps only that feed's articles`() {
        val filter = ArticleFilter.ByFeed(feedId = 10)

        assertEquals(
            listOf(firstFeedArticle, anotherFirstFeedArticle),
            all.filter(filter::matches),
        )
    }

    @Test
    fun `ByFeed matches nothing for an unknown feed`() {
        assertFalse(all.any(ArticleFilter.ByFeed(feedId = 99)::matches))
    }

    @Test
    fun `ByFeed handles an empty list`() {
        assertTrue(emptyList<ArticleListItem>().filter(ArticleFilter.ByFeed(10)::matches).isEmpty())
    }

    private fun item(id: Long, feedId: Long) = ArticleListItem(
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
        ),
        feedName = "Feed $feedId",
    )
}
