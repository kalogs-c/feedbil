package com.kalogsc.feedbil.data.remote

import com.prof18.rssparser.RssParser
import com.prof18.rssparser.RssParserBuilder
import com.prof18.rssparser.exception.RssParsingException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Runs the real parser against local fixtures, so the dependency's behavior on
 * Android is covered without touching the network.
 */
@RunWith(RobolectricTestRunner::class)
class FeedParsingTest {

    private val parser: RssParser = RssParserBuilder().build()

    @Test
    fun `parses an RSS 2_0 feed`() = runBlocking {
        val channel = parser.parse(fixture("feeds/valid_rss.xml"))

        assertEquals("Example Blog", channel.title)
        assertEquals(2, channel.items.size)
        assertEquals("https://blog.example.com/first", channel.items.first().link)
        assertEquals("post-1", channel.items.first().guid)
    }

    @Test
    fun `parses an Atom feed`() = runBlocking {
        val channel = parser.parse(fixture("feeds/valid_atom.xml"))

        assertEquals("Atom Example", channel.title)
        assertEquals(1, channel.items.size)
        assertEquals("https://atom.example.com/post", channel.items.first().link)
    }

    @Test
    fun `an item level itunes image reaches the article`() = runBlocking {
        val xml = """
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <title>Podcast</title><link>https://example.com</link><description>Podcast</description>
                <item>
                  <guid>ep-1</guid><title>Episode 1</title><link>https://example.com/ep-1</link>
                  <itunes:image href="https://img.example.com/episode.jpg"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val article = FeedArticleMapper.map(1L, parser.parse(xml).items, 0L).single()

        assertEquals("https://img.example.com/episode.jpg", article.imageUrl)
    }

    @Test
    fun `a media thumbnail reaches the article`() = runBlocking {
        val xml = """
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <title>Blog</title><link>https://example.com</link><description>Blog</description>
                <item>
                  <guid>post-1</guid><title>Post</title><link>https://example.com/post-1</link>
                  <media:thumbnail url="https://img.example.com/thumb.jpg" width="600" height="600"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val article = FeedArticleMapper.map(1L, parser.parse(xml).items, 0L).single()

        assertEquals("https://img.example.com/thumb.jpg", article.imageUrl)
    }

    @Test
    fun `a channel image is not used as an article image`() = runBlocking {
        val xml = """
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <title>Podcast</title><link>https://example.com</link><description>Podcast</description>
                <itunes:image href="https://img.example.com/show.jpg"/>
                <item>
                  <guid>ep-1</guid><title>Episode 1</title><link>https://example.com/ep-1</link>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val article = FeedArticleMapper.map(1L, parser.parse(xml).items, 0L).single()

        assertNull(article.imageUrl)
    }

    @Test
    fun `a well-formed website is not accepted as a feed`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { parser.parse(fixture("feeds/website_page.html")) }
        }
    }

    @Test
    fun `a website page is mapped to NotAFeed by the fetcher`() = runBlocking {
        val fetcher = FeedFetcher.forChannelFetch { parser.parse(fixture("feeds/website_page.html")) }

        assertEquals(FeedFetchResult.NotAFeed, fetcher.fetch("https://example.com/"))
    }

    @Test
    fun `malformed xml is reported as a parsing failure`() {
        assertThrows(RssParsingException::class.java) {
            runBlocking { parser.parse(fixture("feeds/malformed.xml")) }
        }
    }

    private fun fixture(path: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream(path)) {
            "Missing test fixture: $path"
        }.bufferedReader().use { it.readText() }
}
