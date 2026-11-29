package com.kalogsc.feedbil.domain.recommendation

import kotlin.math.sqrt

/**
 * Pure vector helpers for ranking. Invalid input scores zero rather than
 * throwing, and the result is clamped to [0,1]: a negative cosine gives no
 * boost and no penalty, which keeps all weighted scores non-negative.
 */
object VectorMath {
    fun cosine(a: FloatArray, b: FloatArray): Double {
        if (a.isEmpty() || a.size != b.size) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (index in a.indices) {
            val left = a[index].toDouble()
            val right = b[index].toDouble()
            dot += left * right
            normA += left * left
            normB += right * right
        }
        if (normA <= 0.0 || normB <= 0.0) return 0.0
        val result = dot / (sqrt(normA) * sqrt(normB))
        if (result.isNaN() || result.isInfinite()) return 0.0
        return result.coerceIn(0.0, 1.0)
    }
}
