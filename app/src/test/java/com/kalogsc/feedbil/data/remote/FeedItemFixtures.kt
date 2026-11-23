package com.kalogsc.feedbil.data.remote

import com.prof18.rssparser.model.RawEnclosure
import com.prof18.rssparser.model.RssItem
import java.time.Instant

/** Builds parser items without touching XML, for deterministic mapping tests. */
fun rssItem(
    guid: String? = null,
    title: String? = null,
    author: String? = null,
    link: String? = null,
    pubDate: String? = null,
    description: String? = null,
    content: String? = null,
    audio: String? = null,
    enclosure: RawEnclosure? = null,
    image: String? = null,
): RssItem = RssItem(
    guid = guid,
    title = title,
    author = author,
    link = link,
    pubDate = pubDate,
    description = description,
    content = content,
    image = image,
    audio = audio,
    video = null,
    sourceName = null,
    sourceUrl = null,
    categories = emptyList(),
    itunesItemData = null,
    commentsUrl = null,
    youtubeItemData = null,
    rawEnclosure = enclosure,
)

val samplePublishedAt: Long = Instant.parse("2026-11-17T09:00:00Z").toEpochMilli()
