package com.kalogsc.feedbil.domain.model

/**
 * One row of the combined article list: the article and the current name of
 * the feed it came from. The name is read from storage on every query, so
 * renaming a feed updates the list without rewriting articles. [tags] are the
 * labels attached to that feed, used by the tag filter.
 */
data class ArticleListItem(
    val article: Article,
    val feedName: String,
    val tags: List<Tag> = emptyList(),
)
