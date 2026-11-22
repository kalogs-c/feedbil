package com.kalogsc.feedbil.playback

import kotlinx.coroutines.flow.StateFlow

/** The small surface the article screen needs from the media controller. */
interface PodcastPlayer {
    val state: StateFlow<PlaybackSnapshot>

    /** Prepares an episode at an offset without starting playback. */
    suspend fun load(audioUrl: String, mediaId: String, title: String, startPositionMs: Long)

    /** Starts or resumes the already-prepared episode. */
    suspend fun resume()

    suspend fun pause()

    suspend fun seekTo(positionMs: Long)
}
