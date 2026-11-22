package com.kalogsc.feedbil.ui.common

import com.kalogsc.feedbil.domain.model.ArticleListItem

/** Unread counts derived from the article list already observed by the UI. */
data class ArticleUnreadCounts(
    val total: Int,
    val byFeed: Map<Long, Int>,
)

/** Counts articles that have never been opened, overall and per feed. */
fun countUnreadArticles(items: List<ArticleListItem>): ArticleUnreadCounts {
    val byFeed = mutableMapOf<Long, Int>()
    items.forEach { item ->
        if (!item.article.isRead) {
            byFeed[item.article.feedId] = (byFeed[item.article.feedId] ?: 0) + 1
        }
    }
    return ArticleUnreadCounts(total = byFeed.values.sum(), byFeed = byFeed)
}
