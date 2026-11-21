package com.kalogsc.feedbil.domain.model

/**
 * The last known playback offset for an article, persisted so a restarted app
 * can resume where the user stopped. Kept out of the articles table so writing
 * it does not invalidate the observed article list.
 */
data class PlaybackPosition(
    val articleId: Long,
    val positionMs: Long,
    val updatedAt: Long,
)
