package com.kalogsc.feedbil.data.recommendation

import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.recommendation.DailyRecommendationResult
import com.kalogsc.feedbil.domain.recommendation.DailySkipReason
import com.kalogsc.feedbil.domain.recommendation.NotificationContent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakePoster(
    private val fail: Boolean = false,
    private val onPost: () -> Unit = {},
) : DailyRecommendationNotificationPoster {
    var posted: Pair<Long, NotificationContent>? = null
        private set

    override fun post(articleId: Long, content: NotificationContent) {
        onPost()
        if (fail) error("platform rejected the notification")
        posted = articleId to content
    }
}

class DailyRecommendationDeliveryTest {

    private val ready = DailyRecommendationResult.Ready(
        articleId = 42L,
        body = "Pode interessar pelo tema.",
        score = 0.9,
    )

    @Test
    fun `a ready result posts and marks delivered before posting`() = runBlocking {
        val marked = mutableListOf<Long>()
        val poster = FakePoster(onPost = { assertEquals(listOf(42L), marked) })
        val delivery = delivery(poster = poster, marked = marked)

        assertTrue(delivery.deliver(ready))

        assertEquals(42L, poster.posted?.first)
        assertEquals("Bom dia Feedbil", poster.posted?.second?.title)
        assertEquals(ready.body, poster.posted?.second?.body)
        assertEquals(listOf(42L), marked)
    }

    @Test
    fun `the title is resolved at delivery time`() = runBlocking {
        var title = "Bom dia Feedbil"
        val poster = FakePoster()
        val delivery = delivery(poster = poster, titleForNow = { title })

        delivery.deliver(ready)
        assertEquals("Bom dia Feedbil", poster.posted?.second?.title)

        title = "Boa noite Feedbil"
        delivery.deliver(ready)
        assertEquals("Boa noite Feedbil", poster.posted?.second?.title)
    }

    @Test
    fun `a deleted or already read article is not posted`() = runBlocking {
        val missing = delivery(article = { null })
        val read = delivery(article = { article(lastReadAt = 1L) })

        assertFalse(missing.deliver(ready))
        assertFalse(read.deliver(ready))
        assertNull((missing.poster as FakePoster).posted)
        assertNull((read.poster as FakePoster).posted)
    }

    @Test
    fun `a disabled feature or denied permission posts nothing`() = runBlocking {
        val disabled = delivery(enabled = { false })
        val denied = delivery(permission = { false })

        assertFalse(disabled.deliver(ready))
        assertFalse(denied.deliver(ready))
        assertNull((disabled.poster as FakePoster).posted)
        assertNull((denied.poster as FakePoster).posted)
    }

    @Test
    fun `a blank body is never posted`() = runBlocking {
        val poster = FakePoster()
        val delivery = delivery(poster = poster)

        assertFalse(delivery.deliver(ready.copy(body = "   ")))
        assertNull(poster.posted)
    }

    @Test
    fun `a skip produces no notification`() = runBlocking {
        val poster = FakePoster()
        val delivery = delivery(poster = poster)

        assertFalse(
            delivery.deliver(
                DailyRecommendationResult.Skipped(DailySkipReason.NO_CANDIDATES),
            ),
        )
        assertNull(poster.posted)
    }

    @Test
    fun `a failed post clears the delivery mark so a retry can repost`() = runBlocking {
        val marked = mutableListOf<Long>()
        val cleared = mutableListOf<Long>()
        val delivery = delivery(
            poster = FakePoster(fail = true),
            marked = marked,
            cleared = cleared,
        )

        val failure = runCatching { delivery.deliver(ready) }

        assertTrue(failure.isFailure)
        assertEquals(listOf(42L), marked)
        assertEquals(listOf(42L), cleared)
    }

    private fun delivery(
        poster: DailyRecommendationNotificationPoster = FakePoster(),
        marked: MutableList<Long> = mutableListOf(),
        cleared: MutableList<Long> = mutableListOf(),
        article: suspend (Long) -> Article? = { article() },
        enabled: () -> Boolean = { true },
        permission: () -> Boolean = { true },
        titleForNow: () -> String = { "Bom dia Feedbil" },
    ): DailyRecommendationDelivery = DailyRecommendationDelivery(
        article = article,
        markDelivered = { marked.add(it) },
        clearDelivery = { cleared.add(it) },
        poster = poster,
        titleForNow = titleForNow,
        isEnabled = enabled,
        canPostNotifications = permission,
    )

    private fun article(lastReadAt: Long? = null) = Article(
        id = 42L,
        feedId = 1L,
        guid = "guid-42",
        link = "https://example.com/42",
        title = "Title",
        description = "Description",
        contentHtml = null,
        author = null,
        publishedAt = 1_800_000_000_000L,
        lastReadAt = lastReadAt,
    )
}
