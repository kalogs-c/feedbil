package com.kalogsc.feedbil.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.kalogsc.feedbil.MainActivity
import com.kalogsc.feedbil.data.download.DownloadIntents

/**
 * The activity intent behind the playback notification. It carries the article id
 * of the episode in the shared player so the existing `MainActivity` extra routes
 * the tap to that article's detail instead of the article list.
 */
object PlaybackIntents {

    /**
     * The action keeps this token separate from other `MainActivity` intents.
     * PendingIntent identity ignores extras, so equal targets would otherwise
     * share a token and overwrite each other's article ids.
     */
    private const val ACTION_OPEN_PLAYBACK = "com.kalogsc.feedbil.action.OPEN_PLAYBACK"

    /**
     * One stable request code and target keep a single PendingIntent token for
     * the service lifetime, so `FLAG_UPDATE_CURRENT` can replace the article id
     * inside the notification the system already holds.
     */
    private const val REQUEST_CODE = 0

    fun sessionActivity(context: Context, articleId: Long?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_PLAYBACK
            // Matches the other MainActivity notification intents and avoids
            // TaskStackBuilder's task-clearing flags; there is no parent stack.
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (articleId != null) {
                putExtra(DownloadIntents.EXTRA_ARTICLE_ID, articleId)
            }
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
