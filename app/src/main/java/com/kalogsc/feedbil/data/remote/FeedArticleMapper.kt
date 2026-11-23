package com.kalogsc.feedbil.data.remote

import com.kalogsc.feedbil.domain.ArticleDates
import com.kalogsc.feedbil.domain.FeedDateParser
import com.kalogsc.feedbil.domain.HttpUrlValidator
import com.kalogsc.feedbil.domain.model.Article
import com.prof18.rssparser.model.RssItem

/**
 * Maps parsed feed items to articles. Only fields actually supplied by the feed
 * are kept: blanks become `null`, entries with neither guid nor link are skipped,
 * and a missing or unparseable date uses the observation time (see `DECISIONS.md`).
 */
object FeedArticleMapper {

    fun map(
        feedId: Long,
        items: List<RssItem>,
        observedAtEpochMillis: Long,
    ): List<Article> = items.mapNotNull { item ->
        val guid = item.guid.trimmedOrNull()
        val link = item.link.trimmedOrNull()
        if (guid == null && link == null) return@mapNotNull null
        Article(
            feedId = feedId,
            guid = guid,
            link = link,
            title = item.title.trimmedOrNull(),
            description = item.description.trimmedOrNull(),
            contentHtml = item.content.trimmedOrNull(),
            author = item.author.trimmedOrNull(),
            publishedAt = ArticleDates.resolvePublishedAt(
                FeedDateParser.parseEpochMillis(item.pubDate),
                observedAtEpochMillis,
            ),
            audioUrl = item.audioUrlOrNull(),
        )
    }

    /**
     * rssparser exposes audio enclosures as [RssItem.audio]; fall back to the
     * raw enclosure only when its declared type is audio. Every candidate goes
     * through the same http(s) gate used for links and images.
     */
    private fun RssItem.audioUrlOrNull(): String? {
        HttpUrlValidator.sanitize(audio)?.let { return it }
        val enclosure = rawEnclosure ?: return null
        if (enclosure.type?.trim()?.startsWith("audio/", ignoreCase = true) != true) return null
        return HttpUrlValidator.sanitize(enclosure.url)
    }

    private fun String?.trimmedOrNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
