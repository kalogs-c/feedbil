package com.kalogsc.feedbil.domain.model

/**
 * An article as supplied by its feed.
 *
 * Fields mirror what the feed provided. An entry needs a [guid] or a [link] so
 * it can be identified within its feed; entries with neither are not stored.
 *
 * @property id local row identity; [UNSAVED_ID] until the article is stored.
 * @property feedId the feed this article belongs to. Duplicate detection is
 *   scoped to a feed: the same guid or link may exist in two different feeds.
 * @property guid the publisher-declared entry identifier, when the feed has one.
 * @property link the article URL, used to open and share the article. Null when
 *   the feed did not supply one; such an article is still readable.
 * @property publishedAt epoch millis used for ordering and retention. Feeds that
 *   omit a publication date get the observation time instead; see
 *   [com.kalogsc.feedbil.domain.ArticleDates].
 * @property lastReadAt epoch millis when the user last opened the article,
 *   or `null` when it has never been read.
 * @property audioUrl a validated `http(s)` audio enclosure supplied by the
 *   feed, or `null` when the entry has no playable audio.
 * @property imageUrl a validated `http(s)` image supplied by the feed for this
 *   entry (for example `itunes:image` or `media:thumbnail`), or `null` when the
 *   feed did not provide one.
 */
data class Article(
    val id: Long = UNSAVED_ID,
    val feedId: Long,
    val guid: String?,
    val link: String?,
    val title: String?,
    val description: String?,
    val contentHtml: String?,
    val author: String?,
    val publishedAt: Long,
    val lastReadAt: Long? = null,
    val audioUrl: String? = null,
    val imageUrl: String? = null,
) {
    val isRead: Boolean
        get() = lastReadAt != null

    companion object {
        const val UNSAVED_ID = 0L
    }
}
