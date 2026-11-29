package com.kalogsc.feedbil.ai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.InputData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Small seam so typed failures can be tested without loading a native model. */
internal interface EmbeddingEngineOperations {
    fun initialize()
    suspend fun embed(inputs: List<List<InputData>>): List<FloatArray>
    fun isInitialized(): Boolean
    fun close()
}

internal class NativeEmbeddingEngine(
    config: EmbeddingEngineConfig,
) : EmbeddingEngineOperations {
    private val engine = EmbeddingEngine(config)

    override fun initialize() = engine.initialize()

    override suspend fun embed(inputs: List<List<InputData>>): List<FloatArray> =
        engine.computeEmbeddingBatchAsync(inputs, EmbeddingOptions(normalize = true))
            .map { it.embedding }

    override fun isInitialized(): Boolean = engine.isInitialized()

    override fun close() = engine.close()
}

/**
 * Embeds text with the text-only EmbeddingGemma 2 model. A fresh engine is
 * created per batch and closed in `finally`, so it is never resident while the
 * LLM engine generates an explanation. Native calls are serialized and run off
 * the main thread.
 */
class LiteRtArticleEmbedder internal constructor(
    private val modelProvider: () -> ModelIdentity,
    private val cacheDir: File,
    private val dimension: Int,
    private val engineFactory: (EmbeddingEngineConfig) -> EmbeddingEngineOperations,
) : ArticleEmbedder {

    constructor(
        modelProvider: () -> ModelIdentity,
        cacheDir: File,
        dimension: Int = checkNotNull(ModelSpec.EMBEDDING.dimension),
    ) : this(modelProvider, cacheDir, dimension, { NativeEmbeddingEngine(it) })

    private val mutex = Mutex()

    override suspend fun embed(texts: List<String>): EmbeddingResult {
        if (texts.isEmpty()) return EmbeddingResult.Success(emptyList())
        return withContext(Dispatchers.Default) {
            mutex.withLock {
                var engine: EmbeddingEngineOperations? = null
                var phase = Phase.LOADING_MODEL
                try {
                    val path = modelProvider().path
                    if (!File(path).isFile) {
                        return@withLock EmbeddingResult.Failure(EmbeddingFailure.MODEL_UNAVAILABLE)
                    }
                    val config = EmbeddingEngineConfig(
                        modelPath = path,
                        backend = Backend.CPU(threadCount = 4),
                        cacheDir = cacheDir.path,
                        maxInputLength = 128,
                    )
                    val created = engineFactory(config)
                    engine = created
                    created.initialize()
                    phase = Phase.EMBEDDING

                    val inputs = texts.map { text -> listOf(InputData.Text(text)) }
                    val vectors = created.embed(inputs)
                    if (vectors.size != texts.size || vectors.any { it.size != dimension }) {
                        return@withLock EmbeddingResult.Failure(EmbeddingFailure.INVALID_OUTPUT)
                    }
                    EmbeddingResult.Success(vectors)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Throwable) {
                    EmbeddingResult.Failure(
                        if (phase == Phase.LOADING_MODEL) {
                            EmbeddingFailure.MODEL_UNAVAILABLE
                        } else {
                            EmbeddingFailure.INFERENCE_FAILED
                        },
                    )
                } finally {
                    engine?.let { created ->
                        runCatching {
                            if (created.isInitialized()) created.close()
                        }
                    }
                }
            }
        }
    }

    private enum class Phase { LOADING_MODEL, EMBEDDING }
}
