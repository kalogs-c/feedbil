package com.kalogsc.feedbil.data.recommendation

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.kalogsc.feedbil.MainActivity
import com.kalogsc.feedbil.data.download.DownloadIntents

/** The activity intent carried by the daily recommendation notification. */
object DailyRecommendationIntents {

    const val EXTRA_FROM_DAILY_RECOMMENDATION =
        "com.kalogsc.feedbil.extra.FROM_DAILY_RECOMMENDATION"

    private const val ID_BASE = 4_000_000
    private const val ID_MODULUS = 100_000_000L

    fun contentIntent(context: Context, articleId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(DownloadIntents.EXTRA_ARTICLE_ID, articleId)
            putExtra(EXTRA_FROM_DAILY_RECOMMENDATION, true)
        }
        // One stable intent per article, so a retry replaces the tap target.
        return PendingIntent.getActivity(
            context,
            stableId(articleId),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /**
     * Reserved range well above the sync and download notification ids. The
     * modulo keeps the value bounded for long-lived article ids.
     */
    fun stableId(articleId: Long): Int = ID_BASE + (articleId % ID_MODULUS).toInt()

    fun isFromDailyRecommendation(intent: Intent?): Boolean =
        intent?.getBooleanExtra(EXTRA_FROM_DAILY_RECOMMENDATION, false) == true

    fun clear(intent: Intent) {
        intent.removeExtra(DownloadIntents.EXTRA_ARTICLE_ID)
        intent.removeExtra(EXTRA_FROM_DAILY_RECOMMENDATION)
    }
}
