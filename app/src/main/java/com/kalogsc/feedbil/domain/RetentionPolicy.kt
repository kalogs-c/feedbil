package com.kalogsc.feedbil.domain

import java.time.Duration

/** Pure retention calculations, shared by every prune path. */
object RetentionPolicy {

    /**
     * Publication-time cutoff for [nowEpochMillis]. Articles strictly older
     * than the cutoff are expired; one exactly [maxAgeDays] old is retained.
     * Returns `null` when the age rule is disabled.
     */
    fun cutoffEpochMillis(nowEpochMillis: Long, maxAgeDays: Int?): Long? =
        maxAgeDays?.let { nowEpochMillis - Duration.ofDays(it.toLong()).toMillis() }
}
