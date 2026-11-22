package com.kalogsc.feedbil.playback

import android.content.Context
import androidx.annotation.MainThread
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.google.common.util.concurrent.ListenableFuture
import com.kalogsc.feedbil.PodcastPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Observable state of the one episode currently loaded in the player. */
data class PlaybackSnapshot(
    val mediaId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    /** True from load() until the player reports READY (or fails). */
    val isLoading: Boolean = false,
    /** True when the current episode reached its end. */
    val isEnded: Boolean = false,
)

/**
 * Process-level client of [PodcastPlaybackService]. The connection is created
 * on first use so starting the app never starts playback infrastructure, and a
 * future screen (or a mini-player) can share the same controller and state.
 */
class PlaybackController(context: Context) : PodcastPlayer {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackSnapshot())
    override val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    private var connectedController: MediaController? = null
    private var pendingController: ListenableFuture<MediaController>? = null
    private var ticker: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startTicker() else stopTicker()
            syncPosition()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _state.update {
                it.copy(mediaId = mediaItem?.mediaId, positionMs = 0L, durationMs = 0L)
            }
            syncPosition()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val finished = playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED
            _state.update { current ->
                current.copy(
                    isLoading = if (finished) false else current.isLoading,
                    isEnded = playbackState == Player.STATE_ENDED,
                )
            }
            syncPosition()
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            _state.update { it.copy(isLoading = false) }
        }

        override fun onPositionDiscontinuity(reason: Int) = syncPosition()
    }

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
        // Two callers can await the same future during the connect window;
        // only the one that installs the controller registers the listener.
        if (connectedController == null) {
            controller.addListener(playerListener)
            connectedController = controller
        }
        _state.update { it.copy(mediaId = controller.currentMediaItem?.mediaId) }
        syncPosition()
        controller
    }

    /**
     * Prepares an episode at the given offset without starting playback, so
     * its duration and saved position become known as soon as the article opens.
     */
    override suspend fun load(audioUrl: String, mediaId: String, title: String, startPositionMs: Long) {
        val start = startPositionMs.coerceAtLeast(0L)
        _state.update {
            it.copy(
                mediaId = mediaId,
                isPlaying = false,
                isLoading = true,
                isEnded = false,
                positionMs = start,
                durationMs = 0L,
            )
        }
        val mediaItem = MediaItem.Builder()
            .setUri(audioUrl)
            .setMediaId(mediaId)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
            .build()
        controller().apply {
            setMediaItem(mediaItem, start)
            prepare()
        }
        syncPosition()
    }

    override suspend fun resume() {
        controller().play()
        syncPosition()
    }

    override suspend fun pause() {
        controller().pause()
        syncPosition()
    }

    override suspend fun seekTo(positionMs: Long) {
        controller().seekTo(positionMs.coerceAtLeast(0L))
        syncPosition()
    }

    /** In-memory progress tick; it never writes to storage. */
    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                delay(1_000L)
                syncPosition()
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun syncPosition() {
        val controller = connectedController ?: return
        _state.update { current ->
            current.copy(
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.takeIf { it >= 0 } ?: 0L,
                bufferedMs = controller.bufferedPosition.coerceAtLeast(0L),
            )
        }
    }

    @MainThread
    fun release() {
        stopTicker()
        connectedController?.let { controller ->
            controller.removeListener(playerListener)
            controller.release()
        }
        connectedController = null
        pendingController?.let(MediaController::releaseFuture)
        pendingController = null
        scope.cancel()
    }
}
