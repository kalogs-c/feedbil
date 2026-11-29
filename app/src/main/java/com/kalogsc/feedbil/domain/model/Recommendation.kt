package com.kalogsc.feedbil.domain.model

/**
 * One daily recommendation attempt for an article. Timestamps are epoch millis.
 * A skip reason explains why no deliverable recommendation was produced; an
 * applied score explains why this article was chosen. A skip may also carry the
 * score that caused it, so both fields are nullable rather than exclusive.
 */
data class Recommendation(
    val articleId: Long,
    val selectedAt: Long,
    val deliveredAt: Long? = null,
    val openedAt: Long? = null,
    val explanation: String? = null,
    val score: Double? = null,
    val skipReason: String? = null,
)
