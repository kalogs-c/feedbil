package com.kalogsc.feedbil.domain.model

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * One cached semantic vector for an article, tied to the model that made it.
 * A plain class with a copied vector avoids the referential-equality and
 * mutation traps of putting a FloatArray in a data class; compare fields.
 */
class ArticleEmbedding(
    val articleId: Long,
    val modelId: String,
    val dimension: Int,
    vector: FloatArray,
    val createdAt: Long,
) {
    val vector: FloatArray = vector.copyOf()
}

/** Lossless, little-endian FloatArray <-> BLOB conversion with validation. */
object VectorCodec {
    fun encode(vector: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        vector.forEach(buffer::putFloat)
        return buffer.array()
    }

    /** Null for a truncated or non-finite BLOB, so a cache row can be skipped. */
    fun decode(bytes: ByteArray, dimension: Int): FloatArray? {
        if (dimension <= 0 || dimension > Int.MAX_VALUE / 4 || bytes.size != dimension * 4) {
            return null
        }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        val vector = FloatArray(dimension) { buffer.get() }
        return vector.takeIf(::isFinite)
    }

    fun isFinite(vector: FloatArray): Boolean =
        vector.all { !it.isNaN() && !it.isInfinite() }
}
