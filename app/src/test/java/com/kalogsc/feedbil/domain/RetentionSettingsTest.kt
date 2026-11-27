package com.kalogsc.feedbil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class RetentionSettingsTest {

    @Test
    fun `defaults match the product rules`() {
        assertEquals(7, RetentionSettings.DEFAULT.maxAgeDays)
        assertEquals(100, RetentionSettings.DEFAULT.maxArticlesPerFeed)
    }

    @Test
    fun `both limits can be disabled`() {
        val settings = RetentionSettings(maxAgeDays = null, maxArticlesPerFeed = null)

        assertEquals(null, settings.maxAgeDays)
        assertEquals(null, settings.maxArticlesPerFeed)
    }

    @Test
    fun `non-positive limits are rejected`() {
        listOf(
            0 to 100,
            7 to -1,
            -3 to 100,
        ).forEach { (days, count) ->
            try {
                RetentionSettings(maxAgeDays = days, maxArticlesPerFeed = count)
                fail("Expected IllegalArgumentException for $days days / $count articles")
            } catch (expected: IllegalArgumentException) {
                // Expected: presets are the only source of user values.
            }
        }
    }
}
