package com.kalogsc.feedbil.domain.model

/**
 * A criterion for narrowing the combined article list.
 *
 * Each variant owns its matching rule, so adding or extending a criterion (for
 * example, tags or unread-only) also needs its picker in the UI. The repository,
 * storage, and the ViewModel's filtering pipeline stay unchanged.
 */
sealed interface ArticleFilter {
    fun matches(item: ArticleListItem): Boolean

    /** No filtering: every article is visible. */
    data object All : ArticleFilter {
        override fun matches(item: ArticleListItem): Boolean = true
    }

    /** Only articles belonging to the feed with [feedId]. */
    data class ByFeed(val feedId: Long) : ArticleFilter {
        override fun matches(item: ArticleListItem): Boolean = item.article.feedId == feedId
    }

    /**
     * Articles from feeds carrying every selected tag (AND), optionally
     * narrowed to articles the user has never opened. The name is historical:
     * this variant also carries the unread criterion. Both criteria are unset
     * by default, so the UI reuses it while toggling the last tag or unread
     * chip off.
     */
    data class ByTags(
        val tagIds: Set<Long>,
        val unreadOnly: Boolean = false,
    ) : ArticleFilter {
        override fun matches(item: ArticleListItem): Boolean =
            tagIds.all { id -> item.tags.any { it.id == id } } &&
                (!unreadOnly || !item.article.isRead)
    }
}
