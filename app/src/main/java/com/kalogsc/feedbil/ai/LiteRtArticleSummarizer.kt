package com.kalogsc.feedbil.ai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * On-device summarizer backed by LiteRT-LM. The engine is expensive to load,
 * so one instance is kept for the lifetime of this object and reused; the
 * mutex keeps native calls serialized. Native work runs off the main thread
 * and no article text ever leaves the device.
 *
 * Dispatcher changes use flowOn rather than withContext so emits stay in the
 * flow's own context, as required by Flow's context-preservation invariant.
 */
class LiteRtArticleSummarizer(
    private val modelProvider: () -> ModelIdentity,
) : ArticleSummarizer {

    /** Keeps callers that use one fixed file simple. */
    constructor(modelPath: String) : this({ ModelIdentity(modelPath, modelPath) })

    private val mutex = Mutex()
    private var engine: Engine? = null
    private var loadedKey: String? = null

    override fun summarize(input: SummaryInput): Flow<SummaryResult> = flow {
        mutex.withLock {
            var phase = Phase.LOADING_MODEL
            var conversation: Conversation? = null
            try {
                val identity = modelProvider()
                val modelPath = identity.path
                if (loadedKey != identity.key) {
                    // The selected file changed, even if it reused the same
                    // path. The old engine must not produce its summaries.
                    engine?.let { previous ->
                        if (previous.isInitialized()) runCatching { previous.close() }
                    }
                    engine = null
                    loadedKey = identity.key
                }
                if (!File(modelPath).isFile) {
                    emit(SummaryResult.Failure(SummaryError.MODEL_UNAVAILABLE))
                    return@withLock
                }
                val activeEngine = engine ?: createEngine(modelPath).also { engine = it }
                phase = Phase.GENERATING
                conversation = activeEngine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(input.systemInstruction),
                        samplerConfig = SamplerConfig(topK = 10, topP = 0.95, temperature = 0.2),
                        maxOutputToken = input.maxOutputTokens,
                    ),
                )
                val response = StringBuilder()
                var lastCleaned = ""
                try {
                    conversation.sendMessageAsync(input.prompt).collect { token ->
                        response.append(token)
                        // Clean every partial with the same function used for the
                        // final text: the stream needs no visible cleanup at the
                        // end and the last InProgress equals the Success text.
                        val partial = cleanOutput(response.toString())
                        lastCleaned = partial
                        if (partial.isNotEmpty()) {
                            emit(SummaryResult.InProgress(partial))
                        }
                    }
                } catch (cancellation: CancellationException) {
                    // The runtime's Flow does not cancel native generation on its own.
                    runCatching { conversation.cancelProcess() }
                    throw cancellation
                }
                if (lastCleaned.isEmpty()) {
                    emit(SummaryResult.Failure(SummaryError.EMPTY_OUTPUT))
                } else {
                    emit(SummaryResult.Success(lastCleaned))
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                // Errors (native ABI, OOM) are as real a failure here as exceptions.
                emit(SummaryResult.Failure(classify(error, phase)))
            } finally {
                conversation?.let { runCatching { it.close() } }
            }
        }
    }.flowOn(Dispatchers.Default)

    private fun createEngine(modelPath: String): Engine {
        val created = Engine(EngineConfig(modelPath = modelPath, backend = Backend.CPU()))
        try {
            created.initialize()
        } catch (error: Throwable) {
            // Engine.close() throws if initialization failed, so guard it to keep
            // the original error (and the MODEL_UNAVAILABLE mapping) intact.
            if (created.isInitialized()) runCatching { created.close() }
            throw error
        }
        return created
    }

    private fun classify(error: Throwable, phase: Phase): SummaryError = when {
        phase == Phase.LOADING_MODEL -> SummaryError.MODEL_UNAVAILABLE
        error.isTooLongInput() -> SummaryError.INPUT_TOO_LONG
        else -> SummaryError.INFERENCE_FAILED
    }

    private fun Throwable.isTooLongInput(): Boolean {
        val message = message.orEmpty()
        return listOf("context", "token", "too long", "exceed").any {
            message.contains(it, ignoreCase = true)
        }
    }

    internal fun cleanOutput(text: String): String {
        var cleaned = text.trim()
        var stripped = true
        while (stripped) {
            stripped = false
            for (prefix in SUMMARY_PREFIXES) {
                if (cleaned.startsWith(prefix, ignoreCase = true)) {
                    cleaned = cleaned.removePrefix(prefix).trim()
                    stripped = true
                }
            }
        }
        return cleaned.trim('"').trim()
            .replace("**", "")
            .replace(MULTIPLE_NEWLINES, "\n\n")
    }

    private enum class Phase { LOADING_MODEL, GENERATING }

    private companion object {
        val SUMMARY_PREFIXES = listOf("Resumo:", "Resumo —", "Summary:")
        val MULTIPLE_NEWLINES = Regex("\\n{3,}")
    }
}
