package com.kalogsc.feedbil

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.kalogsc.feedbil.data.remote.FeedHttp
import com.kalogsc.feedbil.playback.PlaybackIntents

/**
 * Hosts the single ExoPlayer instance for the whole app. Keeping it in a
 * foreground service lets a long episode continue with the screen off and gives
 * the system a media session to drive from the notification and lock screen.
 */
class PodcastPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    /**
     * The player's media id is the article id, so every media item change also
     * retargets the notification's tap intent at the episode now in the player.
     */
    private val sessionActivityListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            updateSessionActivity(mediaItem)
        }
    }

    override fun onCreate() {
        super.onCreate()

        // ExoPlayer's own HTTP stack avoids coupling to the OkHttp version used
        // for feeds, but still identifies the app and uses the feed timeouts.
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(FeedHttp.USER_AGENT)
            .setConnectTimeoutMs(FeedHttp.CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(FeedHttp.READ_TIMEOUT_MS)
        // DefaultDataSource also reads file:// URIs, so downloaded episodes
        // play offline while streamed episodes still use the HTTP stack.
        val dataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(ProgressiveMediaSource.Factory(dataSourceFactory))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        val session = MediaSession.Builder(this, player)
            .setSessionActivity(PlaybackIntents.sessionActivity(this, articleId = null))
            .build()
        mediaSession = session
        player.addListener(sessionActivityListener)

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelName(R.string.playback_channel_name)
            .build()
            .apply { setSmallIcon(R.drawable.ic_play_notification) }
        setMediaNotificationProvider(notificationProvider)
        // Preparing an episode must not show a notification; only playback does.
        setShowNotificationForIdlePlayer(SHOW_NOTIFICATION_FOR_IDLE_PLAYER_NEVER)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    private fun updateSessionActivity(mediaItem: MediaItem?) {
        mediaSession?.setSessionActivity(
            PlaybackIntents.sessionActivity(this, mediaItem?.mediaId?.toLongOrNull()),
        )
    }

    override fun onDestroy() {
        mediaSession?.let { session ->
            session.player.removeListener(sessionActivityListener)
            session.player.release()
            session.release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        fun sessionToken(context: Context): SessionToken = SessionToken(
            context,
            ComponentName(context, PodcastPlaybackService::class.java),
        )
    }
}
