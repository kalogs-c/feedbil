package com.kalogsc.feedbil.data.remote

import com.prof18.rssparser.model.RawEnclosure
import com.prof18.rssparser.model.RssItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedArticleMapperTest {

    private val feedId = 7L
    private val observedAt = 1_900_000_000_000L

    @Test
    fun `maps the fields supplied by the feed`() {
        val articles = FeedArticleMapper.map(
            feedId = feedId,
            items = listOf(
                rssItem(
                    guid = "post-1",
                    title = "First post",
                    author = "Ada",
                    link = "https://example.com/first",
                    pubDate = "Tue, 17 Nov 2026 09:00:00 GMT",
                    description = "Hello there.",
                    content = "<p>Hello <b>there</b>.</p>",
                ),
            ),
            observedAtEpochMillis = observedAt,
        )

        val article = articles.single()
        assertEquals(feedId, article.feedId)
        assertEquals("post-1", article.guid)
        assertEquals("First post", article.title)
        assertEquals("Ada", article.author)
        assertEquals("https://example.com/first", article.link)
        assertEquals("Hello there.", article.description)
        assertEquals("<p>Hello <b>there</b>.</p>", article.contentHtml)
        assertEquals(samplePublishedAt, article.publishedAt)
        assertFalse(article.isRead)
    }

    @Test
    fun `trims values and turns blanks into null`() {
        val article = FeedArticleMapper.map(
            feedId = feedId,
            items = listOf(
                rssItem(
                    guid = "  post-1  ",
                    title = "   ",
                    author = "",
                    link = "  https://example.com/first  ",
                    pubDate = "  ",
                    description = "  Description  ",
                    content = "  ",
                ),
            ),
            observedAtEpochMillis = observedAt,
        ).single()

        assertEquals("post-1", article.guid)
        assertNull(article.title)
        assertNull(article.author)
        assertEquals("https://example.com/first", article.link)
        assertEquals("Description", article.description)
        assertNull(article.contentHtml)
        assertEquals(observedAt, article.publishedAt)
    }

    @Test
    fun `an entry with a guid but no link is stored`() {
        val article = FeedArticleMapper.map(
            feedId = feedId,
            items = listOf(
                rssItem(guid = "post-1", title = "No link"),
                rssItem(guid = "post-2", title = "Blank link", link = "   "),
            ),
            observedAtEpochMillis = observedAt,
        )

        assertEquals(listOf("post-1", "post-2"), article.map { it.guid })
        assertTrue(article.all { it.link == null })
    }

    @Test
    fun `an entry with neither guid nor link is skipped`() {
        val articles = FeedArticleMapper.map(
            feedId = feedId,
            items = listOf(
                rssItem(title = "No identity"),
                rssItem(link = "   "),
                rssItem(title = "Usable", link = "https://example.com/usable"),
            ),
            observedAtEpochMillis = observedAt,
        )

        assertEquals(listOf("https://example.com/usable"), articles.map { it.link })
    }

    @Test
    fun `a missing or invalid date uses the observation time`() {
        val articles = FeedArticleMapper.map(
            feedId = feedId,
            items = listOf(
                rssItem(link = "https://example.com/undated"),
                rssItem(link = "https://example.com/invalid", pubDate = "last Tuesday"),
            ),
            observedAtEpochMillis = observedAt,
        )

        assertTrue(articles.all { it.publishedAt == observedAt })
    }

    @Test
    fun `a missing guid stays null`() {
        val article = FeedArticleMapper.map(
            feedId = feedId,
            items = listOf(rssItem(link = "https://example.com/first")),
            observedAtEpochMillis = observedAt,
        ).single()

        assertNull(article.guid)
    }

    @Test
    fun `an empty batch maps to no articles`() {
        assertTrue(FeedArticleMapper.map(feedId, emptyList(), observedAt).isEmpty())
    }

    @Test
    fun `an audio enclosure becomes the article audio url`() {
        val article = mapSingle(
            rssItem(
                link = "https://example.com/ep",
                audio = " https://media.example.com/ep.mp3 ",
            ),
        )

        assertEquals("https://media.example.com/ep.mp3", article.audioUrl)
    }

    @Test
    fun `a typed audio enclosure is used when rssparser has no audio field`() {
        val article = mapSingle(
            rssItem(
                link = "https://example.com/ep",
                enclosure = RawEnclosure(
                    url = "https://media.example.com/ep.mp3",
                    length = 1_000L,
                    type = "audio/mpeg",
                ),
            ),
        )

        assertEquals("https://media.example.com/ep.mp3", article.audioUrl)
    }

    @Test
    fun `an invalid audio field falls through to a valid audio enclosure`() {
        val article = mapSingle(
            rssItem(
                link = "https://example.com/ep",
                audio = "javascript:alert(1)",
                enclosure = RawEnclosure(
                    url = "https://media.example.com/ep.mp3",
                    length = 1_000L,
                    type = "audio/mpeg",
                ),
            ),
        )

        assertEquals("https://media.example.com/ep.mp3", article.audioUrl)
    }

    @Test
    fun `non audio and unsafe enclosures are ignored`() {
        val video = mapSingle(
            rssItem(
                link = "https://example.com/ep",
                enclosure = RawEnclosure(url = "https://media.example.com/v.mp4", length = 1L, type = "video/mp4"),
            ),
        )
        val unsafe = mapSingle(rssItem(link = "https://example.com/ep", audio = "file:///etc/passwd"))

        assertNull(video.audioUrl)
        assertNull(unsafe.audioUrl)
    }

    @Test
    fun `a feed provided image becomes the article image url`() {
        val article = mapSingle(
            rssItem(
                link = "https://example.com/post",
                image = " https://img.example.com/cover.jpg ",
            ),
        )

        assertEquals("https://img.example.com/cover.jpg", article.imageUrl)
    }

    @Test
    fun `an unsafe image url is dropped`() {
        val unsafe = mapSingle(rssItem(link = "https://example.com/post", image = "javascript:alert(1)"))
        val relative = mapSingle(rssItem(link = "https://example.com/post", image = "/cover.jpg"))

        assertNull(unsafe.imageUrl)
        assertNull(relative.imageUrl)
    }

    @Test
    fun `an entry without an image stays without one`() {
        assertNull(mapSingle(rssItem(link = "https://example.com/post")).imageUrl)
    }

    private fun mapSingle(item: RssItem) = FeedArticleMapper.map(
        feedId = feedId,
        items = listOf(item),
        observedAtEpochMillis = observedAt,
    ).single()
}
