package com.kalogsc.feedbil.ai

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** The same cleanup runs on every streamed partial and on the final text. */
class LiteRtArticleSummarizerTest {

    private val summarizer = LiteRtArticleSummarizer("unused.litertlm")

    @Test
    fun `a preamble prefix is stripped from a partial`() {
        assertEquals("Olá", summarizer.cleanOutput("Resumo: Olá"))
    }

    @Test
    fun `wrapping quotes and markdown bold are stripped from a partial`() {
        assertEquals("Olá mundo", summarizer.cleanOutput("\"Olá mundo\""))
        assertEquals("Olá mundo", summarizer.cleanOutput("**Olá mundo**"))
    }

    @Test
    fun `a prefix still forming is left visible until it completes`() {
        assertEquals("Resumo", summarizer.cleanOutput("Resumo"))
        // Accepted trade-off: this partial can briefly shrink when ":" arrives.
        assertEquals("", summarizer.cleanOutput("Resumo: "))
    }

    @Test
    fun `excess newlines are collapsed`() {
        assertEquals("a\n\nb", summarizer.cleanOutput("a\n\n\n\nb"))
    }

    @Test
    fun `emitting from the flow respects the collector context`() = runBlocking {
        // No native engine is needed for this path. An emit from inside
        // withContext would violate Flow's context-preservation invariant and
        // surface here as an IllegalStateException instead of this result.
        val missingModel = LiteRtArticleSummarizer("no-such-model-for-flow-invariant-test.litertlm")

        assertEquals(
            SummaryResult.Failure(SummaryError.MODEL_UNAVAILABLE),
            missingModel.summarize(SummaryInput("instructions", "prompt")).first(),
        )
    }
}
