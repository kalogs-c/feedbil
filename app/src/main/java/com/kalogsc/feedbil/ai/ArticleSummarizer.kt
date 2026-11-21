package com.kalogsc.feedbil.ai

import kotlinx.coroutines.flow.Flow

/**
 * The text sent to the on-device model. Keeping the runtime behind this small
 * interface lets the article screen use a fake in tests and keeps LiteRT-LM
 * types out of the UI layer.
 */
data class SummaryInput(
    val systemInstruction: String,
    val prompt: String,
    /** Hard bound on model output; shorter for the share summary than for reading. */
    val maxOutputTokens: Int = 200,
)

/** Why a summary could not be produced. Each value has a pt-BR UI message. */
enum class SummaryError {
    EMPTY_CONTENT,
    EMPTY_OUTPUT,
    INPUT_TOO_LONG,
    MODEL_UNAVAILABLE,
    INFERENCE_FAILED,
}

/**
 * One emission in a summary generation. [InProgress] carries the text produced
 * so far so the screen can reveal it as the model writes; [Success] and
 * [Failure] are terminal and are the only values that may be cached or shared.
 */
sealed interface SummaryResult {
    data class InProgress(val text: String) : SummaryResult
    data class Success(val text: String) : SummaryResult
    data class Failure(val error: SummaryError) : SummaryResult
}

/**
 * Runs inference locally; implementations must never send text to a service.
 *
 * The returned Flow is cold: collecting it starts inference, so callers must
 * collect exactly once per summary rather than observe it directly from the UI.
 */
interface ArticleSummarizer {
    fun summarize(input: SummaryInput): Flow<SummaryResult>
}
