package com.kalogsc.feedbil.data.recommendation

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.NotificationContentBuilder

/**
 * The only place that turns a `Ready` run into a notification. It re-checks the
 * article before posting and marks the row delivered before calling the
 * platform: a crash in between cannot leave a posted row that startup later
 * mistakes for stale. A refused post clears the mark so a retry can repost
 * under the stable notification id.
 *
 * The title is resolved when the notification is actually posted, so a late
 * slot uses the greeting for its real delivery hour.
 */
class DailyRecommendationDelivery(
    private val article: suspend (Long) -> Article?,
    private val markDelivered: suspend (Long) -> Unit,
    private val clearDelivery: suspend (Long) -> Unit,
    val poster: DailyRecommendationNotificationPoster,
    private val titleForNow: () -> String,
    private val isEnabled: () -> Boolean,
    private val canPostNotifications: () -> Boolean,
) {
    suspend fun deliver(result: DailyRecommendationResult): Boolean {
        if (result !is DailyRecommendationResult.Ready) return false
        if (!isEnabled() || !canPostNotifications()) return false

        val selected = article(result.articleId) ?: return false
        if (selected.isRead) return false

        val content = NotificationContentBuilder.build(titleForNow(), result.body) ?: return false
        markDelivered(result.articleId)
        try {
            poster.post(result.articleId, content)
        } catch (error: Exception) {
            clearDelivery(result.articleId)
            throw error
        }
        return true
    }
}
