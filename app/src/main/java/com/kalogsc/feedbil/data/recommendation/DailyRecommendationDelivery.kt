package com.kalogsc.feedbil.data.recommendation

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.NotificationContentBuilder

/**
 * The only place that turns a `Ready` run into a notification. It re-checks the
 * article before posting and marks the recommendation delivered only after the
 * platform accepted the notification, so a failed post can be retried.
 */
class DailyRecommendationDelivery(
    private val article: suspend (Long) -> Article?,
    private val markDelivered: suspend (Long) -> Unit,
    val poster: DailyRecommendationNotificationPoster,
    private val title: String,
    private val isEnabled: () -> Boolean,
    private val hasNotificationPermission: () -> Boolean,
) {
    suspend fun deliver(result: DailyRecommendationResult): Boolean {
        if (result !is DailyRecommendationResult.Ready) return false
        if (!isEnabled() || !hasNotificationPermission()) return false

        val selected = article(result.articleId) ?: return false
        if (selected.isRead) return false

        val content = NotificationContentBuilder.build(title, result.body) ?: return false
        poster.post(result.articleId, content)
        markDelivered(result.articleId)
        return true
    }
}
