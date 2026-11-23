package com.kalogsc.feedbil.domain.model

/**
 * A filter for narrowing the combined article list. All fields are
 * independent and combine with AND: [feedId] selects one feed, [tagIds]
 * requires every listed tag, and [unreadOnly] requires articles never opened.
 *
 * Feeds and tags are mutually exclusive by product rule — picking one clears
 * the other — so [unreadOnly] is the only criterion that can combine with
 * either. The ViewModel owns that selection policy; the guard below keeps the
 * invalid combination out of the model.
 */
data class ArticleFilter(
    val feedId: Long? = null,
    val tagIds: Set<Long> = emptySet(),
    val unreadOnly: Boolean = false,
) {
    init {
        require(feedId == null || tagIds.isEmpty()) {
            "A feed filter and a tag filter cannot be combined"
        }
    }

    /** Whether any narrowing criterion is set. */
    val isActive: Boolean
        get() = feedId != null || tagIds.isNotEmpty() || unreadOnly

    fun matches(item: ArticleListItem): Boolean =
        (feedId == null || item.article.feedId == feedId) &&
            tagIds.all { id -> item.tags.any { it.id == id } } &&
            (!unreadOnly || !item.article.isRead)

    companion object {
        /** The unfiltered combined list. */
        val All = ArticleFilter()
    }
}
