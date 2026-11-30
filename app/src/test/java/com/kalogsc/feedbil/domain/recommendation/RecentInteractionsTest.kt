package com.kalogsc.feedbil.domain.recommendation

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.PlaybackPosition
import com.kalogsc.feedbil.domain.model.Recommendation
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentInteractionsTest {

    private val now = 1_700_000_000_000L

    private fun article(
        id: Long,
        title: String? = "Artigo $id",
        feedId: Long = 1L,
        lastReadAt: Long? = null,
    ) = Article(
        id = id,
        feedId = feedId,
        guid = null,
        link = null,
        title = title,
        description = null,
        contentHtml = null,
        author = null,
        publishedAt = now,
        lastReadAt = lastReadAt,
    )

    @Test
    fun `opens, recommendation opens and meaningful podcast positions are projected`() {
        val articles = listOf(
            article(1L, lastReadAt = now - 1_000L),
            article(2L, lastReadAt = now - 2_000L),
            article(3L, lastReadAt = now - 3_000L),
        )
        val history = listOf(
            Recommendation(articleId = 1L, selectedAt = now, openedAt = now - 500L),
            Recommendation(articleId = 99L, selectedAt = now, openedAt = now - 400L),
            Recommendation(articleId = 2L, selectedAt = now),
        )
        val positions = listOf(
            PlaybackPosition(articleId = 1L, positionMs = 30_000L, updatedAt = now),
            PlaybackPosition(articleId = 2L, positionMs = 120_000L, updatedAt = now - 4_000L),
            PlaybackPosition(articleId = 2L, positionMs = 600_000L, updatedAt = now - 1_000L),
        )

        val interactions = RecentInteractions.collect(articles, history, positions)

        assertEquals(5, interactions.size)
        assertEquals(3, interactions.count { it.type == InteractionType.OPENED })
        assertEquals(1, interactions.count { it.type == InteractionType.RECOMMENDATION_OPENED })
        val podcast = interactions.single { it.type == InteractionType.PODCAST_PROGRESS }
        assertEquals(2L, podcast.articleId)
        assertEquals(now - 1_000L, podcast.at)
        assertEquals(1.0, podcast.strength, 0.0001)
    }

    @Test
    fun `interest labels are grounded in interaction titles or feed names`() {
        val articles = mapOf(
            1L to article(1L, title = "  Artigo sobre IA  "),
            2L to article(2L, title = null, feedId = 7L),
        )
        val interactions = listOf(
            Interaction(1L, 1L, now, InteractionType.OPENED),
            Interaction(2L, 7L, now - 10_000L, InteractionType.RECOMMENDATION_OPENED),
            Interaction(1L, 1L, now - 20_000L, InteractionType.OPENED),
        )

        val labels = RecentInteractions.interestLabels(
            nowEpochMillis = now,
            interactions = interactions,
            articlesById = articles,
            feedNames = mapOf(7L to "Feed de tecnologia"),
            limit = 3,
        )

        assertEquals(listOf("Feed de tecnologia", "Artigo sobre IA"), labels)
        assertEquals(
            listOf("Feed de tecnologia"),
            RecentInteractions.interestLabels(
                now, interactions, articles, mapOf(7L to "Feed de tecnologia"), 1,
            ),
        )
    }
}
