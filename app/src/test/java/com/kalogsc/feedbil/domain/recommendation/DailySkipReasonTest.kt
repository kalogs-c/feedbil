package com.kalogsc.feedbil.domain.recommendation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailySkipReasonTest {

    @Test
    fun `only terminal and user-action reasons are not retryable`() {
        val terminal = setOf(
            DailySkipReason.ALREADY_PROCESSED_TODAY,
            DailySkipReason.DAY_WINDOW_CLOSED,
            DailySkipReason.SUMMARY_MODEL_UNAVAILABLE,
        )

        assertEquals(terminal, DailySkipReason.entries.filterNot { it.isRetryable }.toSet())
        assertTrue(DailySkipReason.NO_CANDIDATES.isRetryable)
        assertFalse(DailySkipReason.SUMMARY_MODEL_UNAVAILABLE.isRetryable)
    }
}
