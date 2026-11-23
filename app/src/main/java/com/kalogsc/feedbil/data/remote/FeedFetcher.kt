package com.kalogsc.feedbil.data.remote

import com.prof18.rssparser.exception.HttpException
import com.prof18.rssparser.exception.RssParsingException
import com.prof18.rssparser.model.RssChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.io.InterruptedIOException

/**
 * Downloads and parses a single feed. Everything runs off the main thread and
 * failures come back as [FeedFetchResult] values instead of exceptions, so the
 * UI decides how to present them.
 *
 * The source is a constructor parameter so tests can substitute it; production
 * code uses [FeedXmlSource], which fetches the XML once for both rssparser and
 * chapter extraction.
 */
class FeedFetcher(
    private val fetchFeed: suspend (url: String) -> FetchedFeed,
) {

    suspend fun fetch(url: String): FeedFetchResult = withContext(Dispatchers.IO) {
        // Use the same URL parser as the HTTP client. Without this, rssparser's
        // "not a feed" IllegalArgumentException would look like a malformed URL.
        if (url.toHttpUrlOrNull() == null) {
            return@withContext FeedFetchResult.InvalidUrl
        }
        try {
            // This IO context keeps the download, parse and error mapping off
            // the main thread regardless of which dispatcher the parser uses.
            val fetched = fetchFeed(url)
            FeedFetchResult.Success(
                items = fetched.channel.items,
                title = fetched.channel.title?.trim()?.takeIf { it.isNotEmpty() },
                chaptersByIdentity = fetched.chaptersByIdentity,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            failureResult(error)
        }
    }

    companion object {

        /** Test seam that skips raw XML and chapter extraction. */
        fun forChannelFetch(fetchChannel: suspend (String) -> RssChannel): FeedFetcher = FeedFetcher { url ->
            FetchedFeed(fetchChannel(url))
        }

        /**
         * Maps a failed fetch to a user-facing category. DNS, TLS, and
         * connection failures are all [IOException]s and share one message.
         */
        fun failureResult(error: Throwable): FeedFetchResult = when (error) {
            is HttpException -> FeedFetchResult.HttpError(error.code)
            is FeedHttpException -> FeedFetchResult.HttpError(error.code)
            is RssParsingException -> FeedFetchResult.NotAFeed
            is InterruptedIOException -> FeedFetchResult.Timeout
            // fetch() already validated the URL, so an IllegalArgumentException
            // here is rssparser rejecting the response body as not a feed.
            is IllegalArgumentException -> FeedFetchResult.NotAFeed
            is IOException -> FeedFetchResult.Network
            else -> FeedFetchResult.Unknown
        }
    }
}
