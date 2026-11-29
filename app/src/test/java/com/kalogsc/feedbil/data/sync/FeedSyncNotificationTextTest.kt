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
    fun `one two and three tags are listed after Em`() {
        // Literal expectations catch grammar errors that deriving the text from
        // the same resources would hide.
        assertEquals("Em Tech", FeedSyncNotificationText.body(resources, listOf("Tech")))
        assertEquals(
            "Em Tech e Games",
            FeedSyncNotificationText.body(resources, listOf("Tech", "Games")),
        )
        assertEquals(
            "Em Tech, Games e Música",
            FeedSyncNotificationText.body(resources, listOf("Tech", "Games", "Música")),
        )
    }

    @Test
    fun `more than three tags end with e mais and no count`() {
        val fourTags = FeedSyncNotificationText.body(
            resources,
            listOf("Tech", "Games", "Música", "Notícias"),
        )
        val fiveTags = FeedSyncNotificationText.body(
            resources,
            listOf("Tech", "Games", "Música", "Notícias", "Esportes"),
        )

        assertEquals("Em Tech, Games, Música e mais", fourTags)
        assertEquals("Em Tech, Games, Música e mais", fiveTags)
    }

    @Test
    fun `duplicates are removed before the overflow suffix is chosen`() {
        assertEquals(
            "Em Tech, Games e Música",
            FeedSyncNotificationText.body(
                resources,
                listOf("Tech", "Games", "Música", "Tech"),
            ),
        )
    }

    @Test
    fun `format markers in a tag name stay literal`() {
        assertEquals(
            "Em 100% e Games",
            FeedSyncNotificationText.body(resources, listOf("100%", "Games")),
        )
    }

    @Test
    fun `untrusted tag names are sanitised deduplicated and bounded`() {
        val longName = "A".repeat(80)
        val body = FeedSyncNotificationText.body(
            resources,
            listOf("  Tech\nNews  ", "Tech News", "", longName),
        )

        assertEquals("Em Tech News e ${longName.take(40)}", body)
        assertFalse(body.contains('\n'))
    }
}
