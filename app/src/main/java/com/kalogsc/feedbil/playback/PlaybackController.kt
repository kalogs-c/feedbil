package com.kalogsc.feedbil.playback

import android.content.Context
import androidx.annotation.MainThread
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import com.google.common.util.concurrent.ListenableFuture
import com.kalogsc.feedbil.PodcastPlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.withContext

/**
 * Process-level client of [PodcastPlaybackService]. The connection is created
 * on first use so starting the app never starts playback infrastructure, and a
 * future screen (or a mini-player) can share the same controller.
 */
class PlaybackController(context: Context) {

    private val appContext = context.applicationContext
    private var connectedController: MediaController? = null
    private var pendingController: ListenableFuture<MediaController>? = null

    /** Connects on the main thread, as required by MediaController.Builder. */
    suspend fun controller(): MediaController = withContext(Dispatchers.Main) {
        connectedController?.let { return@withContext it }
        val future = pendingController ?: MediaController.Builder(
            appContext,
            PodcastPlaybackService.sessionToken(appContext),
        ).buildAsync().also { pendingController = it }

        // await() cancels the future when the caller is cancelled. Discard it
        // so a cancelled or failed first attempt cannot poison every later one.
        val controller = try {
            future.await()
        } catch (error: Throwable) {
            pendingController = null
            throw error
        }
        connectedController = controller
        controller
    }

    /** Starts (or replaces) the current episode at the given offset. */
    suspend fun play(audioUrl: String, mediaId: String, title: String, startPositionMs: Long = 0L) {
        val mediaItem = MediaItem.Builder()
            .setUri(audioUrl)
            .setMediaId(mediaId)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
            .build()
        controller().apply {
            setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
            prepare()
            play()
        }
    }

    @MainThread
    fun release() {
        connectedController = null
        pendingController?.let(MediaController::releaseFuture)
        pendingController = null
    }
}
