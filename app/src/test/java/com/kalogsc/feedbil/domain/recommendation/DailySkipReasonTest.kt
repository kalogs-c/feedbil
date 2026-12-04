package com.kalogsc.feedbil.domain.recommendation

import org.junit.Assert.assertEquals
import org.junit.Test

class DailySkipReasonTest {

    @Test
    fun `only terminal and user-action reasons are not retryable`() {
        val terminal = setOf(
            DailySkipReason.ALREADY_PROCESSED_FOR_SLOT,
            DailySkipReason.SUMMARY_MODEL_UNAVAILABLE,
        )

        assertEquals(terminal, DailySkipReason.entries.filterNot { it.isRetryable }.toSet())
        assertEquals(true, DailySkipReason.NO_CANDIDATES.isRetryable)
        assertEquals(false, DailySkipReason.SUMMARY_MODEL_UNAVAILABLE.isRetryable)
    }
}
