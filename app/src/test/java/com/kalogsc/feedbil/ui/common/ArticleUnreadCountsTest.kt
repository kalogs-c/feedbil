package com.kalogsc.feedbil.ui.common

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleListItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleUnreadCountsTest {

    @Test
    fun `counts unread articles per feed and overall`() {
        val counts = countUnreadArticles(
            listOf(
                article(id = 1, feedId = 10, read = false),
                article(id = 2, feedId = 10, read = true),
                article(id = 3, feedId = 20, read = false),
                article(id = 4, feedId = 20, read = false),
            ),
        )

        assertEquals(mapOf(10L to 1, 20L to 2), counts.byFeed)
        assertEquals(3, counts.total)
    }

    @Test
    fun `an empty list has no unread articles`() {
        val counts = countUnreadArticles(emptyList())

        assertEquals(emptyMap<Long, Int>(), counts.byFeed)
        assertEquals(0, counts.total)
    }

    @Test
    fun `feeds with only read articles are absent from the map`() {
        val counts = countUnreadArticles(
            listOf(
                article(id = 1, feedId = 10, read = true),
                article(id = 2, feedId = 20, read = false),
            ),
        )

        assertEquals(mapOf(20L to 1), counts.byFeed)
    }

    private fun article(id: Long, feedId: Long, read: Boolean) = ArticleListItem(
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
    )
}
