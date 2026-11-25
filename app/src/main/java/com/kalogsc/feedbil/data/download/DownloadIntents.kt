package com.kalogsc.feedbil.data.download

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.kalogsc.feedbil.MainActivity
import com.kalogsc.feedbil.domain.model.DownloadKind

/** PendingIntents used by the download notifications. */
object DownloadIntents {

    const val EXTRA_ARTICLE_ID = "com.kalogsc.feedbil.extra.ARTICLE_ID"

    fun contentIntent(context: Context, kind: String, articleId: Long?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (kind == DownloadKind.EPISODE.name && articleId != null) {
                putExtra(EXTRA_ARTICLE_ID, articleId)
            }
        }
        val requestCode = kind.hashCode() + (articleId ?: 0L).hashCode()
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
