package com.kalogsc.feedbil.ai

/** Bounded, on-device text embedding. No text ever leaves the device. */
interface ArticleEmbedder {
    suspend fun embed(texts: List<String>): EmbeddingResult
}

/** Typed outcomes so callers can skip the day without parsing native errors. */
sealed interface EmbeddingResult {
    data class Success(val vectors: List<FloatArray>) : EmbeddingResult
    data class Failure(val error: EmbeddingFailure) : EmbeddingResult
}

enum class EmbeddingFailure {
    MODEL_UNAVAILABLE,
    INVALID_OUTPUT,
    INFERENCE_FAILED,
}
