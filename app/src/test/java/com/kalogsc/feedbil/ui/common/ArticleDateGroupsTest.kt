package com.kalogsc.feedbil.ui.common

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleListItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

class ArticleDateGroupsTest {

    private val now = Instant.parse("2026-11-17T12:00:00Z") // Tuesday
    private val zone = ZoneOffset.UTC

    @Test
    fun `empty input produces no groups`() {
        assertEquals(emptyList<ArticleDateGroup>(), groupArticlesByDate(emptyList(), now, zone))
    }

    @Test
    fun `today and yesterday get their own labels`() {
        val groups = groupArticlesByDate(
            listOf(article(1, dayOffset = 0), article(2, dayOffset = 1)),
            now,
            zone,
        )

        assertEquals(
            listOf(
                ArticleDateGroupLabel.Today,
                ArticleDateGroupLabel.Yesterday,
            ),
            groups.map { it.label },
        )
    }

    @Test
    fun `older days use the weekday name`() {
        val groups = groupArticlesByDate(listOf(article(1, dayOffset = 3)), now, zone)

        assertEquals(ArticleDateGroupLabel.Weekday(DayOfWeek.SATURDAY), groups.single().label)
    }

    @Test
    fun `articles keep their incoming order within and across groups`() {
        // Deliberately non-chronological within the first day: grouping must
        // preserve the repository's order rather than re-sort its input.
        val first = article(1, dayOffset = 0, minuteOffset = 0)
        val second = article(2, dayOffset = 0, minuteOffset = 30)
        val third = article(3, dayOffset = 2, minuteOffset = 0)

        val groups = groupArticlesByDate(listOf(first, second, third), now, zone)

        assertEquals(listOf(first, second), groups[0].articles)
        assertEquals(listOf(third), groups[1].articles)
        assertEquals(
            listOf(ArticleDateGroupLabel.Today, ArticleDateGroupLabel.Weekday(DayOfWeek.SUNDAY)),
            groups.map { it.label },
        )
    }

    @Test
    fun `midnight in the device zone decides the label`() {
        // 23:30 local yesterday and 00:30 local today must land in different groups.
        val lateYesterday = Instant.parse("2026-11-16T23:30:00Z")
        val earlyToday = Instant.parse("2026-11-17T00:30:00Z")
        val groups = groupArticlesByDate(
            listOf(
                article(1, publishedAt = earlyToday.toEpochMilli()),
                article(2, publishedAt = lateYesterday.toEpochMilli()),
            ),
            now,
            zone,
        )

        assertEquals(
            listOf(ArticleDateGroupLabel.Today, ArticleDateGroupLabel.Yesterday),
            groups.map { it.label },
        )
        assertEquals(listOf(1L), groups[0].articles.map { it.article.id })
        assertEquals(listOf(2L), groups[1].articles.map { it.article.id })
    }

    @Test
    fun `the local zone decides the label not UTC`() {
        val saoPaulo = ZoneId.of("America/Sao_Paulo")
        val localNow = Instant.parse("2026-11-17T15:00:00Z") // 12:00 in São Paulo
        val lateLocalYesterday = Instant.parse("2026-11-17T02:30:00Z") // 23:30 on Nov 16 locally
        val earlyLocalToday = Instant.parse("2026-11-17T03:30:00Z") // 00:30 on Nov 17 locally

        val groups = groupArticlesByDate(
            listOf(
                article(1, publishedAt = earlyLocalToday.toEpochMilli()),
                article(2, publishedAt = lateLocalYesterday.toEpochMilli()),
            ),
            localNow,
            saoPaulo,
        )

        // Both instants are the same UTC date; only the local zone separates them.
        assertEquals(
            listOf(ArticleDateGroupLabel.Today, ArticleDateGroupLabel.Yesterday),
            groups.map { it.label },
        )
    }

    @Test
    fun `a sunday two days before a monday is yesterday not a weekday`() {
        val monday = Instant.parse("2026-11-16T12:00:00Z")
        val groups = groupArticlesByDate(
            listOf(article(1, publishedAt = monday.minus(1, ChronoUnit.DAYS).toEpochMilli())),
            monday,
            zone,
        )

        assertEquals(ArticleDateGroupLabel.Yesterday, groups.single().label)
    }

    @Test
    fun `future dates are clamped to today`() {
        val groups = groupArticlesByDate(
            listOf(article(1, publishedAt = now.plus(5, ChronoUnit.DAYS).toEpochMilli())),
            now,
            zone,
        )

        assertEquals(ArticleDateGroupLabel.Today, groups.single().label)
    }

    private fun article(
        id: Long,
        dayOffset: Long = 0,
        minuteOffset: Long = 0,
        publishedAt: Long = now
            .minus(dayOffset, ChronoUnit.DAYS)
            .plus(minuteOffset, ChronoUnit.MINUTES)
            .toEpochMilli(),
    ) = ArticleListItem(
        article = Article(
            id = id,
            feedId = 1,
            guid = null,
            link = "https://example.com/$id",
            title = "Title $id",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = publishedAt,
        ),
        feedName = "Feed",
    )
}
