package com.kalogsc.feedbil.domain.model

/**
 * A criterion for narrowing the combined article list.
 *
 * Each variant owns its matching rule, so adding a new criterion (for example,
 * tags) means adding one variant here and its picker in the UI. The repository,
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
     * Only articles from feeds carrying every selected tag (AND). An empty
     * selection matches everything, which lets the UI reuse this variant while
     * the user toggles the last tag off.
     */
    data class ByTags(val tagIds: Set<Long>) : ArticleFilter {
        override fun matches(item: ArticleListItem): Boolean =
            tagIds.all { id -> item.tags.any { it.id == id } }
    }
}
