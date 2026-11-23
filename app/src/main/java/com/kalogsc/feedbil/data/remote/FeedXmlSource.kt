package com.kalogsc.feedbil.data.remote

import com.kalogsc.feedbil.domain.model.ChapterDraft
import com.prof18.rssparser.RssParser
import com.prof18.rssparser.model.RssChannel

/** One feed download plus its typed parse and chapter extraction. */
data class FetchedFeed(
    val channel: RssChannel,
    val chaptersByIdentity: Map<String, List<ChapterDraft>> = emptyMap(),
)

/**
 * Production source for [FeedFetcher]: downloads the XML once, hands the same
 * bytes to rssparser and to the chapter extractor, and only fetches Podcast
 * Index JSON when the first two chapter sources are empty.
 */
class FeedXmlSource(
    private val download: suspend (String) -> String,
    private val parser: RssParser,
    private val downloadJson: suspend (String) -> String,
) {
    suspend fun fetch(url: String): FetchedFeed {
        val xml = download(url)
        val channel = parser.parse(xml)
        return FetchedFeed(channel, ChapterExtractor.extract(xml, channel.items, downloadJson))
    }
}
