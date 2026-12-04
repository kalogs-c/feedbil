package com.kalogsc.feedbil.playback

import android.app.PendingIntent
import android.content.Intent
import com.kalogsc.feedbil.MainActivity
import com.kalogsc.feedbil.data.download.DownloadIntents
import com.kalogsc.feedbil.data.local.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PlaybackIntentsTest {

    @Test
    fun `the session activity opens the article in the player`() {
        val context = testContext()

        val pendingIntent = PlaybackIntents.sessionActivity(context, 42L)
        val saved = shadowOf(pendingIntent).savedIntent

        assertEquals(MainActivity::class.java.name, saved.component?.className)
        assertEquals(42L, saved.getLongExtra(DownloadIntents.EXTRA_ARTICLE_ID, -1L))
        assertTrue((saved.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((saved.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0)
        assertTrue(shadowOf(pendingIntent).isImmutable)
    }

    @Test
    fun `an empty player falls back to the article list`() {
        val context = testContext()

        val saved = shadowOf(PlaybackIntents.sessionActivity(context, null)).savedIntent

        assertEquals(MainActivity::class.java.name, saved.component?.className)
        assertFalse(saved.hasExtra(DownloadIntents.EXTRA_ARTICLE_ID))
    }

    @Test
    fun `successive session activities update one pending intent token`() {
        val context = testContext()

        val first = PlaybackIntents.sessionActivity(context, 7L)
        val sameArticle = PlaybackIntents.sessionActivity(context, 7L)
        val otherArticle = PlaybackIntents.sessionActivity(context, 8L)

        // FLAG_UPDATE_CURRENT only replaces extras when Android matches the same
        // token, which PendingIntent identity decides without looking at extras.
        assertEquals(first, sameArticle)
        assertEquals(first, otherArticle)
        assertEquals(
            8L,
            shadowOf(otherArticle).savedIntent
                .getLongExtra(DownloadIntents.EXTRA_ARTICLE_ID, -1L),
        )
    }

    @Test
    fun `a feed sync tap does not share the playback token`() {
        val context = testContext()
        val syncTap = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        assertNotEquals(syncTap, PlaybackIntents.sessionActivity(context, 42L))
    }
}
