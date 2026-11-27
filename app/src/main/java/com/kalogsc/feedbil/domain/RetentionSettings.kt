package com.kalogsc.feedbil.domain

/**
 * Effective article retention limits. A `null` limit is disabled: the rule
 * never removes an article. Both limits can be disabled at once, in which case
 * articles accumulate until the user removes a feed or an article.
 */
data class RetentionSettings(
    /** Maximum article age in days, or `null` for no age limit. */
    val maxAgeDays: Int?,
    /** Maximum articles kept per feed, or `null` for no count limit. */
    val maxArticlesPerFeed: Int?,
) {
    init {
        require(maxAgeDays == null || maxAgeDays > 0) { "maxAgeDays must be positive or null" }
        require(maxArticlesPerFeed == null || maxArticlesPerFeed > 0) {
            "maxArticlesPerFeed must be positive or null"
        }
    }

    companion object {
        /** Product defaults, used until the user changes the settings. */
        val DEFAULT = RetentionSettings(maxAgeDays = 7, maxArticlesPerFeed = 100)
    }
}
