package com.kalogsc.feedbil.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ui.appPluralString
import com.kalogsc.feedbil.ui.appString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FeedSyncNotificationTextTest {

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun `title uses the pt-BR plural`() {
        assertEquals(
            appPluralString(R.plurals.sync_notification_title, 1, 1),
            FeedSyncNotificationText.title(resources, 1),
        )
        assertEquals(
            appPluralString(R.plurals.sync_notification_title, 3, 3),
            FeedSyncNotificationText.title(resources, 3),
        )
    }

    @Test
    fun `no tags falls back to an open prompt`() {
        assertEquals(
            appString(R.string.sync_notification_open),
            FeedSyncNotificationText.body(resources, emptyList()),
        )
    }

    @Test
    fun `one two and three tags are listed`() {
        assertEquals(
            appString(R.string.sync_notification_tag_one, "Tech"),
            FeedSyncNotificationText.body(resources, listOf("Tech")),
        )
        assertEquals(
            appString(R.string.sync_notification_tag_two, "Tech", "Games"),
            FeedSyncNotificationText.body(resources, listOf("Tech", "Games")),
        )
        assertEquals(
            appString(R.string.sync_notification_tag_three, "Tech", "Games", "Música"),
            FeedSyncNotificationText.body(resources, listOf("Tech", "Games", "Música")),
        )
    }

    @Test
    fun `more than three tags are summarised with a plural tail`() {
        val fourTags = FeedSyncNotificationText.body(
            resources,
            listOf("Tech", "Games", "Música", "Notícias"),
        )
        val fiveTags = FeedSyncNotificationText.body(
            resources,
            listOf("Tech", "Games", "Música", "Notícias", "Esportes"),
        )

        // Literal pt-BR expectations catch grammar errors that deriving the
        // expected text from the same resource would hide.
        assertEquals("Em Tech, Games, Música e mais 1 tag", fourTags)
        assertEquals("Em Tech, Games, Música e mais 2 tags", fiveTags)
    }

    @Test
    fun `untrusted tag names are sanitised deduplicated and bounded`() {
        val longName = "A".repeat(80)
        val body = FeedSyncNotificationText.body(
            resources,
            listOf("  Tech\nNews  ", "Tech News", "", longName),
        )

        assertEquals(
            appString(R.string.sync_notification_tag_two, "Tech News", longName.take(40)),
            body,
        )
        assertFalse(body.contains('\n'))
    }
}
