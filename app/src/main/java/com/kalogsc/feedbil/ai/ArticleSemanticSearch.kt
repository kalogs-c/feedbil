package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.data.ArticleEmbeddingRepository
import com.kalogsc.feedbil.domain.model.VectorCodec
import com.kalogsc.feedbil.domain.recommendation.VectorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Typed result of one semantic retrieval pass. */
sealed interface SemanticSearchResult {
    /** Cosine similarity for every valid cached article vector. */
    data class Ranked(
        val similarities: Map<Long, Double>,
    ) : SemanticSearchResult

    /** The model file is absent or unusable; the text pass still applies. */
    data object Unavailable : SemanticSearchResult

    /** No article has a vector yet; indexing continues in the background. */
    data object NoVectors : SemanticSearchResult

    data class Failed(val error: EmbeddingFailure) : SemanticSearchResult
}

/** Seam so search ranking can be tested without loading a native model. */
interface SemanticSearcher {
    suspend fun search(query: String): SemanticSearchResult
}

/**
 * Embeds one query and reads the cached article vectors. Vectors from a
 * different model or dimension are ignored, exactly as in the daily ranking.
 */
class ArticleSemanticSearch(
    private val embeddings: ArticleEmbeddingRepository,
    private val embedder: ArticleEmbedder,
    private val modelId: String = ModelSpec.EMBEDDING.fileName,
    private val dimension: Int = checkNotNull(ModelSpec.EMBEDDING.dimension),
) : SemanticSearcher {

    override suspend fun search(query: String): SemanticSearchResult {
        val prepared = EmbeddingTextBuilder.prepareQuery(query) ?: return SemanticSearchResult.NoVectors
        val cached = embeddings.valid(modelId, dimension)
        if (cached.isEmpty()) return SemanticSearchResult.NoVectors

        return when (val result = embedder.embed(listOf(prepared))) {
            is EmbeddingResult.Failure -> when (result.error) {
                EmbeddingFailure.MODEL_UNAVAILABLE -> SemanticSearchResult.Unavailable
                else -> SemanticSearchResult.Failed(result.error)
            }

            is EmbeddingResult.Success -> {
                val vector = result.vectors.singleOrNull()
                if (vector == null || vector.size != dimension || !VectorCodec.isFinite(vector)) {
                    SemanticSearchResult.Failed(EmbeddingFailure.INVALID_OUTPUT)
                } else {
                    // One pass over every cached vector; keep it off Main so a
                    // large library cannot stall the results UI.
                    val similarities = withContext(Dispatchers.Default) {
                        cached.associate { embedding ->
                            embedding.articleId to VectorMath.cosine(vector, embedding.vector)
                        }
                    }
                    SemanticSearchResult.Ranked(similarities)
                }
            }
        }
    }
}
