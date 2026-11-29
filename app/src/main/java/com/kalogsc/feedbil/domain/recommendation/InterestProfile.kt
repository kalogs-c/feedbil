package com.kalogsc.feedbil.domain.recommendation

/**
 * Weighted semantic centre of the reader's recent interactions. [totalWeight]
 * already includes time decay and signal weights; [feedWeights] lets the ranker
 * favour feed diversity without re-reading the interaction history. Arrays and
 * maps are copied so later mutation of caller-owned data cannot change a built
 * profile.
 */
class InterestProfile(
    vector: FloatArray,
    val totalWeight: Double,
    feedWeights: Map<Long, Double>,
) {
    val vector: FloatArray = vector.copyOf()
    val feedWeights: Map<Long, Double> = feedWeights.toMap()
}

/** Typed cold-start / unusable-input outcome of [InterestProfileBuilder]. */
sealed interface InterestProfileResult {
    data class Ready(val profile: InterestProfile) : InterestProfileResult
    data object InsufficientHistory : InterestProfileResult
}
