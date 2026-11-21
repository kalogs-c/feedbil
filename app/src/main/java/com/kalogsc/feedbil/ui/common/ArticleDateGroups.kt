package com.kalogsc.feedbil.ui.common

import com.kalogsc.feedbil.domain.model.ArticleListItem
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The label a day section shows. The UI maps this to a string resource. */
sealed interface ArticleDateGroupLabel {
    data object Today : ArticleDateGroupLabel
    data object Yesterday : ArticleDateGroupLabel
    data class Weekday(val dayOfWeek: DayOfWeek) : ArticleDateGroupLabel
}

/** One day section of the combined article list. */
data class ArticleDateGroup(
    val date: LocalDate,
    val label: ArticleDateGroupLabel,
    val articles: List<ArticleListItem>,
)

/**
 * Buckets articles by their publication date in [zoneId], preserving the
 * incoming order (newest first, as delivered by the repository). Dates after
 * [now] are clamped to today: the date policy accepts future dates as given,
 * and a stray weekday label for one would be misleading.
 */
fun groupArticlesByDate(
    articles: List<ArticleListItem>,
    now: Instant = Instant.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): List<ArticleDateGroup> {
    val today = now.atZone(zoneId).toLocalDate()
    val yesterday = today.minusDays(1)
    val byDate = LinkedHashMap<LocalDate, MutableList<ArticleListItem>>()

    for (item in articles) {
        val date = Instant.ofEpochMilli(item.article.publishedAt)
            .atZone(zoneId)
            .toLocalDate()
            .coerceAtMost(today)
        byDate.getOrPut(date) { mutableListOf() }.add(item)
    }

    return byDate.map { (date, items) ->
        ArticleDateGroup(
            date = date,
            label = when (date) {
                today -> ArticleDateGroupLabel.Today
                yesterday -> ArticleDateGroupLabel.Yesterday
                else -> ArticleDateGroupLabel.Weekday(date.dayOfWeek)
            },
            articles = items,
        )
    }
}
