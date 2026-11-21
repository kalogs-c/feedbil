package com.kalogsc.feedbil.data.remote

import com.prof18.rssparser.exception.HttpException
import com.prof18.rssparser.exception.RssParsingException
import com.prof18.rssparser.model.RssChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class FeedFetcherTest {

    private val url = "https://example.com/rss"

    @Test
    fun `successful fetch returns the parsed items and title`() = runTest {
        val fetcher = FeedFetcher.forChannelFetch { channel(title = "  Example Blog  ") }

        assertEquals(
            FeedFetchResult.Success(items = emptyList(), title = "Example Blog"),
            fetcher.fetch(url),
        )
    }

    @Test
    fun `a missing or blank title is not suggested`() = runTest {
        val missing = FeedFetcher.forChannelFetch { channel(title = null) }
        val blank = FeedFetcher.forChannelFetch { channel(title = "   ") }

        assertEquals(
            FeedFetchResult.Success(items = emptyList(), title = null),
            missing.fetch(url),
        )
        assertEquals(
            FeedFetchResult.Success(items = emptyList(), title = null),
            blank.fetch(url),
        )
    }

    @Test
    fun `http errors keep their status code`() = runTest {
        val fetcher = FeedFetcher.forChannelFetch { throw HttpException(code = 404, message = "Not Found") }

        assertEquals(FeedFetchResult.HttpError(404), fetcher.fetch(url))
    }

    @Test
    fun `our own http status exception keeps its code`() = runTest {
        val fetcher = FeedFetcher.forChannelFetch { throw FeedHttpException(503) }

        assertEquals(FeedFetchResult.HttpError(503), fetcher.fetch(url))
    }

    @Test
    fun `unparseable content is not a feed`() = runTest {
        val fetcher = FeedFetcher.forChannelFetch {
            throw RssParsingException(message = "invalid xml", cause = null)
        }

        assertEquals(FeedFetchResult.NotAFeed, fetcher.fetch(url))
    }

    @Test
    fun `socket and call timeouts are reported as timeouts`() {
        assertEquals(
            FeedFetchResult.Timeout,
            FeedFetcher.failureResult(SocketTimeoutException("read timed out")),
        )
        assertEquals(
            FeedFetchResult.Timeout,
            FeedFetcher.failureResult(InterruptedIOException("timeout")),
        )
    }

    @Test
    fun `connection, dns, and tls failures are network errors`() {
        assertEquals(
            FeedFetchResult.Network,
            FeedFetcher.failureResult(UnknownHostException("example.com")),
        )
        assertEquals(
            FeedFetchResult.Network,
            FeedFetcher.failureResult(SSLHandshakeException("bad certificate")),
        )
        assertEquals(
            FeedFetchResult.Network,
            FeedFetcher.failureResult(IOException("connection reset")),
        )
    }

    @Test
    fun `an unusable url is rejected before fetching`() = runTest {
        val fetcher = FeedFetcher.forChannelFetch { throw AssertionError("fetch must not be called") }

        assertEquals(FeedFetchResult.InvalidUrl, fetcher.fetch("not a url"))
    }

    @Test
    fun `a parser rejection is not a feed rather than an invalid url`() {
        assertEquals(
            FeedFetchResult.NotAFeed,
            FeedFetcher.failureResult(
                IllegalArgumentException(
                    "The provided XML is not supported. Only RSS and Atom feeds are supported",
                ),
            ),
        )
    }

    @Test
    fun `a rejected response body is not a feed`() = runTest {
        val fetcher = FeedFetcher.forChannelFetch {
            throw IllegalArgumentException("The provided XML is not supported")
        }

        assertEquals(FeedFetchResult.NotAFeed, fetcher.fetch(url))
    }

    @Test
    fun `anything else is unknown instead of crashing`() {
        assertEquals(
            FeedFetchResult.Unknown,
            FeedFetcher.failureResult(IllegalStateException("unexpected")),
        )
    }

    @Test
    fun `cancellation is not converted into a result`() {
        val fetcher = FeedFetcher.forChannelFetch { throw CancellationException("cancelled") }

        assertThrows(CancellationException::class.java) {
            runBlocking { fetcher.fetch(url) }
        }
    }

    private fun channel(title: String?) = RssChannel(
        title = title,
        link = null,
        description = null,
        image = null,
        lastBuildDate = null,
        updatePeriod = null,
        items = emptyList(),
        itunesChannelData = null,
        youtubeChannelData = null,
    )
}
