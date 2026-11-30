package com.kalogsc.feedbil.domain.recommendation

import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure, deterministic interest profile calculation. No Android, Room or native
 * inference dependencies: article vectors arrive through [ArticleVectorProvider].
 * The first usable vector fixes the canonical dimension; vectors of another
 * size are skipped, so mixed cached model versions cannot be averaged together.
 */
object InterestProfileBuilder {
    const val WINDOW_DAYS = 7L
    const val HALF_LIFE_DAYS = 3.0
    const val MIN_USABLE_INTERACTIONS = 3

    private const val DAY_MS = 86_400_000L

    /** Exponential decay with a [HALF_LIFE_DAYS]-day half-life. */
    fun decayMultiplier(ageDays: Double): Double = 0.5.pow(ageDays / HALF_LIFE_DAYS)

    fun build(
        nowEpochMillis: Long,
        interactions: List<Interaction>,
        vectors: ArticleVectorProvider,
    ): InterestProfileResult {
        val cutoff = nowEpochMillis - WINDOW_DAYS * DAY_MS
        var dimension = 0
        var sums: FloatArray? = null
        var totalWeight = 0.0
        var usableInteractions = 0
        val feedWeights = mutableMapOf<Long, Double>()

        for (interaction in interactions) {
            if (interaction.at < cutoff || interaction.at > nowEpochMillis) continue
            val vector = vectors.vectorFor(interaction.articleId) ?: continue
            if (!isUsable(vector)) continue
            if (dimension == 0) {
                dimension = vector.size
                sums = FloatArray(dimension)
            } else if (vector.size != dimension) {
                continue
            }

            val ageDays = (nowEpochMillis - interaction.at).toDouble() / DAY_MS
            val weight = signalWeight(interaction) * decayMultiplier(ageDays)
            if (weight <= 0.0 || weight.isNaN() || weight.isInfinite()) continue

            val accumulator = sums!!
            for (index in vector.indices) {
                accumulator[index] += vector[index] * weight.toFloat()
            }
            totalWeight += weight
            feedWeights.merge(interaction.feedId, weight) { first, second -> first + second }
            usableInteractions++
        }

        if (usableInteractions < MIN_USABLE_INTERACTIONS || totalWeight <= 0.0) {
            return InterestProfileResult.InsufficientHistory
        }
        val accumulator = sums!!
        val norm = sqrt(accumulator.sumOf { it.toDouble() * it.toDouble() }).toFloat()
        if (norm.isNaN() || norm.isInfinite() || norm == 0f) {
            return InterestProfileResult.InsufficientHistory
        }

        val vector = FloatArray(dimension) { accumulator[it] / norm }
        return InterestProfileResult.Ready(
            InterestProfile(vector = vector, totalWeight = totalWeight, feedWeights = feedWeights),
        )
    }

    private fun isUsable(vector: FloatArray): Boolean =
        vector.isNotEmpty() &&
            vector.all { !it.isNaN() && !it.isInfinite() } &&
            vector.any { it != 0f }

    /** Shared with prompt-label selection so both use the same signal weights. */
    fun signalWeight(interaction: Interaction): Double = when (interaction.type) {
        InteractionType.OPENED,
        InteractionType.RECOMMENDATION_OPENED,
        -> interaction.type.baseWeight
        InteractionType.PODCAST_PROGRESS -> {
            val strength = interaction.strength
            if (strength.isNaN() || strength.isInfinite()) {
                Double.NaN
            } else {
                strength.coerceAtMost(1.0)
            }
        }
    }
}
