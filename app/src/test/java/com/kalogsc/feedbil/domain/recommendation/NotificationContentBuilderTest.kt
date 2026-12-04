package com.kalogsc.feedbil.domain.recommendation

import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.local.testContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationContentBuilderTest {

    @Test
    fun `the localized title resource supplies the notification title`() {
        val title = testContext().getString(R.string.daily_recommendation_title_morning)
        assertEquals(
            NotificationContent("Bom dia Feedbil", "Pode interessar pelo tema."),
            NotificationContentBuilder.build(title, "Pode interessar pelo tema."),
        )
    }

    @Test
    fun `a localized title and generated body are kept`() {
        assertEquals(
            NotificationContent("Bom dia Feedbil", "Pode interessar pelo tema."),
            NotificationContentBuilder.build("  Bom dia Feedbil  ", " Pode interessar pelo tema. "),
        )
    }

    @Test
    fun `a blank title or body produces no notification`() {
        assertNull(NotificationContentBuilder.build("Bom dia Feedbil", null))
        assertNull(NotificationContentBuilder.build("Bom dia Feedbil", "  "))
        assertNull(NotificationContentBuilder.build("  ", "Pode interessar pelo tema."))
    }
}
