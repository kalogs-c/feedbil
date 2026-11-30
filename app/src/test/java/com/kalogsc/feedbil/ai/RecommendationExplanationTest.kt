package com.kalogsc.feedbil.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationExplanationTest {

    @Test
    fun `a short success is framed as a suggestion`() {
        val result = RecommendationExplanation.from(
            SummaryResult.Success("Há um texto sobre IA local que combina com seus interesses."),
        )
        assertTrue(result is ExplanationResult.Ready)
        assertEquals(
            "Pode interessar: Há um texto sobre IA local que combina com seus interesses.",
            (result as ExplanationResult.Ready).text,
        )
    }

    @Test
    fun `a suggestion from the model is not duplicated`() {
        val text = "Pode interessar pela leitura sobre IA local."
        val result = RecommendationExplanation.from(SummaryResult.Success(text))
        assertEquals(text, (result as ExplanationResult.Ready).text)
    }

    @Test
    fun `a lowercase suggestion prefix is normalized`() {
        val result = RecommendationExplanation.from(
            SummaryResult.Success("pode interessar pela leitura sobre IA local."),
        )

        assertEquals(
            "Pode interessar pela leitura sobre IA local.",
            (result as ExplanationResult.Ready).text,
        )
    }

    @Test
    fun `quotes and markdown are cleaned`() {
        val result = RecommendationExplanation.from(SummaryResult.Success("**Pode interessar pelo tema.**"))
        assertEquals("Pode interessar pelo tema.", (result as ExplanationResult.Ready).text)
    }

    @Test
    fun `empty and overlong outputs are skipped`() {
        assertEquals(
            ExplanationSkipReason.EMPTY_OUTPUT,
            skipped(RecommendationExplanation.from(SummaryResult.Success("   "))),
        )
        assertEquals(
            ExplanationSkipReason.EMPTY_OUTPUT,
            skipped(RecommendationExplanation.from(SummaryResult.Success("Pode interessar?"))),
        )
        val overlong = List(RecommendationExplanation.MAX_WORDS) { "palavra" }.joinToString(" ")
        assertEquals(
            ExplanationSkipReason.OVERLONG_OUTPUT,
            skipped(RecommendationExplanation.from(SummaryResult.Success(overlong))),
        )

        val withinBudget = List(RecommendationPromptBuilder.MODEL_MAX_WORDS) { "palavra" }
            .joinToString(" ")
        val ready = RecommendationExplanation.from(SummaryResult.Success(withinBudget))
        assertTrue(ready is ExplanationResult.Ready)
        assertEquals(
            RecommendationExplanation.MAX_WORDS,
            (ready as ExplanationResult.Ready).text.split(' ').size,
        )
    }

    @Test
    fun `failures and in-progress results produce no explanation`() {
        assertEquals(
            ExplanationSkipReason.NO_CONTENT,
            skipped(RecommendationExplanation.from(SummaryResult.InProgress("parcial"))),
        )
        assertEquals(
            ExplanationSkipReason.MODEL_UNAVAILABLE,
            skipped(
                RecommendationExplanation.from(
                    SummaryResult.Failure(SummaryError.MODEL_UNAVAILABLE),
                ),
            ),
        )
        assertEquals(
            ExplanationSkipReason.EMPTY_OUTPUT,
            skipped(RecommendationExplanation.from(SummaryResult.Failure(SummaryError.EMPTY_OUTPUT))),
        )
        assertEquals(
            ExplanationSkipReason.NO_CONTENT,
            skipped(RecommendationExplanation.from(SummaryResult.Failure(SummaryError.EMPTY_CONTENT))),
        )
        assertEquals(
            ExplanationSkipReason.INFERENCE_FAILED,
            skipped(
                RecommendationExplanation.from(
                    SummaryResult.Failure(SummaryError.INFERENCE_FAILED),
                ),
            ),
        )
        assertEquals(
            ExplanationSkipReason.INFERENCE_FAILED,
            skipped(
                RecommendationExplanation.from(
                    SummaryResult.Failure(SummaryError.INPUT_TOO_LONG),
                ),
            ),
        )
    }

    private fun skipped(result: ExplanationResult): ExplanationSkipReason {
        assertTrue(result is ExplanationResult.Skipped)
        return (result as ExplanationResult.Skipped).reason
    }
}
