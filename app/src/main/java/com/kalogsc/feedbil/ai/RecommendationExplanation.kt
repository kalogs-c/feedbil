package com.kalogsc.feedbil.ai

enum class ExplanationSkipReason {
    NO_CONTENT,
    EMPTY_OUTPUT,
    OVERLONG_OUTPUT,
    MODEL_UNAVAILABLE,
    INFERENCE_FAILED,
}

sealed interface ExplanationResult {
    data class Ready(val text: String) : ExplanationResult
    data class Skipped(val reason: ExplanationSkipReason) : ExplanationResult
}

/**
 * Maps one terminal model result to the single sentence used as the daily
 * notification body. No output is produced for incomplete, empty, overlong or
 * failed results (D6/D10), and every ready text is framed as a suggestion.
 */
object RecommendationExplanation {
    /** The two-word "Pode interessar" prefix is added to the model's budget. */
    const val MAX_WORDS = RecommendationPromptBuilder.MODEL_MAX_WORDS + 2
    private const val SUGGESTION = "Pode interessar"
    private val WHITESPACE = Regex("\\s+")

    fun from(result: SummaryResult): ExplanationResult = when (result) {
        is SummaryResult.InProgress -> ExplanationResult.Skipped(ExplanationSkipReason.NO_CONTENT)
        is SummaryResult.Success -> clean(result.text)
        is SummaryResult.Failure -> when (result.error) {
            SummaryError.MODEL_UNAVAILABLE ->
                ExplanationResult.Skipped(ExplanationSkipReason.MODEL_UNAVAILABLE)
            SummaryError.EMPTY_CONTENT ->
                ExplanationResult.Skipped(ExplanationSkipReason.NO_CONTENT)
            SummaryError.EMPTY_OUTPUT ->
                ExplanationResult.Skipped(ExplanationSkipReason.EMPTY_OUTPUT)
            SummaryError.INPUT_TOO_LONG, SummaryError.INFERENCE_FAILED ->
                ExplanationResult.Skipped(ExplanationSkipReason.INFERENCE_FAILED)
        }
    }

    private fun clean(text: String): ExplanationResult {
        val cleaned = text.trim().trim('"', '\'', '“', '”')
            .replace("**", "").replace(WHITESPACE, " ").trim()
        if (cleaned.isEmpty() || cleaned.none { it.isLetterOrDigit() }) {
            return ExplanationResult.Skipped(ExplanationSkipReason.EMPTY_OUTPUT)
        }
        val framed = if (cleaned.startsWith(SUGGESTION, ignoreCase = true)) {
            val rest = cleaned.drop(SUGGESTION.length).trim().trimStart(':', '-', '—').trim()
            if (rest.none { it.isLetterOrDigit() }) {
                return ExplanationResult.Skipped(ExplanationSkipReason.EMPTY_OUTPUT)
            }
            // Keep the model's wording but normalize the prefix's capitalization.
            SUGGESTION + cleaned.drop(SUGGESTION.length)
        } else {
            "$SUGGESTION: $cleaned"
        }
        // The word cap applies to the final body, including the two-word prefix.
        if (framed.split(' ').size > MAX_WORDS) {
            return ExplanationResult.Skipped(ExplanationSkipReason.OVERLONG_OUTPUT)
        }
        return ExplanationResult.Ready(framed)
    }
}
