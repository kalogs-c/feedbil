package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.ArticleEmbeddingRepository
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleEmbedding
import com.kalogsc.feedbil.domain.model.VectorCodec

/** Typed outcome of one bounded cache-filling pass. */
sealed interface EmbeddingCacheResult {
    data class Stored(val count: Int) : EmbeddingCacheResult
    data object Skipped : EmbeddingCacheResult
    data class Failed(val error: EmbeddingFailure) : EmbeddingCacheResult
}

/**
 * Fills missing or stale article vectors. Candidate selection and persistence
 * are pure except for the injected repository and embedder; no Android or
 * notification side effects live here. A changed model id or dimension makes
 * existing rows stale, and only up to [maxPerRun] vectors are computed per run.
 */
class EmbeddingCacheService(
    private val articles: suspend () -> List<Article>,
    private val cache: ArticleEmbeddingRepository,
    private val embedder: ArticleEmbedder,
    private val clock: () -> Long = System::currentTimeMillis,
    private val modelId: String = ModelSpec.EMBEDDING.fileName,
    private val dimension: Int = checkNotNull(ModelSpec.EMBEDDING.dimension),
    private val maxPerRun: Int = 10,
) {
    init {
        require(maxPerRun > 0) { "maxPerRun must be positive" }
        require(dimension > 0) { "dimension must be positive" }
    }

    suspend fun ensureEmbeddings(): EmbeddingCacheResult {
        cache.deleteStale(modelId, dimension)
        val cached = cache.valid(modelId, dimension).associateBy { it.articleId }
        val pending = mutableListOf<Pair<Long, String>>()
        for (article in articles()) {
            if (article.id in cached) continue
            val text = EmbeddingTextBuilder.prepare(article) ?: continue
            pending += article.id to text
            if (pending.size >= maxPerRun) break
        }
        if (pending.isEmpty()) return EmbeddingCacheResult.Skipped

        return when (val result = embedder.embed(pending.map { it.second })) {
            is EmbeddingResult.Failure -> EmbeddingCacheResult.Failed(result.error)
            is EmbeddingResult.Success -> {
                if (result.vectors.size != pending.size ||
                    result.vectors.any { vector ->
                        vector.size != dimension || !VectorCodec.isFinite(vector)
                    }
                ) {
                    return EmbeddingCacheResult.Failed(EmbeddingFailure.INVALID_OUTPUT)
                }
                val now = clock()
                pending.zip(result.vectors).forEach { (entry, vector) ->
                    cache.save(
                        ArticleEmbedding(
                            articleId = entry.first,
                            modelId = modelId,
                            dimension = dimension,
                            vector = vector,
                            createdAt = now,
                        ),
                    )
                }
                EmbeddingCacheResult.Stored(pending.size)
            }
        }
    }
}
