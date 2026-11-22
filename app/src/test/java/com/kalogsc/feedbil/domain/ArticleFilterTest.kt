package com.kalogsc.feedbil.domain

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleFilter
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Tag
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

    @Test
    fun `ByTags requires every selected tag (AND)`() {
        val tech = Tag(id = 1, name = "Tech", colorHex = "#EF767A")
        val news = Tag(id = 2, name = "News", colorHex = "#64B5F6")
        val both = item(id = 1, feedId = 10, tags = listOf(tech, news))
        val techOnly = item(id = 2, feedId = 20, tags = listOf(tech))
        val none = item(id = 3, feedId = 30)
        val articles = listOf(both, techOnly, none)

        assertEquals(
            listOf(both),
            articles.filter(ArticleFilter.ByTags(setOf(1, 2))::matches),
        )
        assertEquals(
            listOf(both, techOnly),
            articles.filter(ArticleFilter.ByTags(setOf(1))::matches),
        )
    }

    @Test
    fun `ByTags with an unknown tag matches nothing`() {
        val tagged = item(id = 1, feedId = 10, tags = listOf(Tag(1, "Tech", "#EF767A")))
        assertFalse(ArticleFilter.ByTags(setOf(99)).matches(tagged))
    }

    @Test
    fun `ByTags with no tags matches everything`() {
        assertTrue(all.all(ArticleFilter.ByTags(emptySet())::matches))
    }

    private fun item(id: Long, feedId: Long, tags: List<Tag> = emptyList()) = ArticleListItem(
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
        tags = tags,
    )
}
