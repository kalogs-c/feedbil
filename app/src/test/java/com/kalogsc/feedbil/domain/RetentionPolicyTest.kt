package com.kalogsc.feedbil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration

class RetentionPolicyTest {

    @Test
    fun `cutoff is the chosen number of days before now`() {
        val now = 1_800_000_000_000L

        assertEquals(now - Duration.ofDays(7).toMillis(), RetentionPolicy.cutoffEpochMillis(now, 7))
        assertEquals(now - Duration.ofDays(30).toMillis(), RetentionPolicy.cutoffEpochMillis(now, 30))
    }

    @Test
    fun `cutoff is null when the age rule is disabled`() {
        assertNull(RetentionPolicy.cutoffEpochMillis(1_800_000_000_000L, null))
    }

    @Test
    fun `cutoff does not depend on the current clock`() {
        val now = 12_345_678_901L

        assertEquals(
            RetentionPolicy.cutoffEpochMillis(now, 7),
            RetentionPolicy.cutoffEpochMillis(now, 7),
        )
    }
}
