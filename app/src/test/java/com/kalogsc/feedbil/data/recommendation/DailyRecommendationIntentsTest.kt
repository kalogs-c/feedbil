package com.kalogsc.feedbil.data.recommendation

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
class DailyRecommendationIntentsTest {

    @Test
    fun `the content intent is immutable and carries the article id`() {
        val context = testContext()

        val saved = shadowOf(DailyRecommendationIntents.contentIntent(context, 42L)).savedIntent

        assertEquals(MainActivity::class.java.name, saved.component?.className)
        assertEquals(42L, saved.getLongExtra(DownloadIntents.EXTRA_ARTICLE_ID, -1L))
        assertTrue(DailyRecommendationIntents.isFromDailyRecommendation(saved))
        assertTrue((saved.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((saved.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0)
        assertTrue(shadowOf(DailyRecommendationIntents.contentIntent(context, 42L)).isImmutable)
    }

    @Test
    fun `the pending intent is stable per article`() {
        val context = testContext()
        val first = DailyRecommendationIntents.contentIntent(context, 7L)
        val same = DailyRecommendationIntents.contentIntent(context, 7L)
        val other = DailyRecommendationIntents.contentIntent(context, 8L)

        assertEquals(shadowOf(first).requestCode, shadowOf(same).requestCode)
        assertNotEquals(shadowOf(first).requestCode, shadowOf(other).requestCode)
        assertEquals(first, same)
    }

    @Test
    fun `download taps are not mistaken for recommendation taps`() {
        val context = testContext()
        val downloadTap = Intent(context, MainActivity::class.java).apply {
            putExtra(DownloadIntents.EXTRA_ARTICLE_ID, 42L)
        }

        assertFalse(DailyRecommendationIntents.isFromDailyRecommendation(downloadTap))
        assertFalse(DailyRecommendationIntents.isFromDailyRecommendation(null))
    }

    @Test
    fun `clearing an intent removes both navigation extras`() {
        val context = testContext()
        val tap = shadowOf(DailyRecommendationIntents.contentIntent(context, 42L)).savedIntent

        DailyRecommendationIntents.clear(tap)

        assertFalse(tap.hasExtra(DownloadIntents.EXTRA_ARTICLE_ID))
        assertFalse(tap.hasExtra(DailyRecommendationIntents.EXTRA_FROM_DAILY_RECOMMENDATION))
    }
}
