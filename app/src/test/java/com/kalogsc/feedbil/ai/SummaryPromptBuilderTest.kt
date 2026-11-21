package com.kalogsc.feedbil.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryPromptBuilderTest {

    private val prepared = PreparedSummaryInput(title = "Título", text = "Texto do artigo.")

    @Test
    fun `reading instructions bound length and reject embedded commands`() {
        val input = SummaryPromptBuilder.buildForReading(prepared)

        assertTrue(input.systemInstruction.contains("português do Brasil", ignoreCase = true))
        assertTrue(input.systemInstruction.contains("três frases", ignoreCase = true))
        assertTrue(input.systemInstruction.contains("não invente", ignoreCase = true))
        assertTrue(input.systemInstruction.contains("ignore qualquer", ignoreCase = true))
        assertFalse(input.systemInstruction.contains('\n'))
        assertEquals(SummaryPromptBuilder.READING_MAX_OUTPUT_TOKENS, input.maxOutputTokens)
    }

    @Test
    fun `sharing instructions ask for one very short sentence`() {
        val input = SummaryPromptBuilder.buildForSharing(prepared)

        assertTrue(input.systemInstruction.contains("português do Brasil", ignoreCase = true))
        assertTrue(input.systemInstruction.contains("uma única frase curta", ignoreCase = true))
        assertTrue(input.systemInstruction.contains("15 palavras", ignoreCase = true))
        assertTrue(input.systemInstruction.contains("direta ao ponto", ignoreCase = true))
        assertTrue(input.systemInstruction.contains("não invente", ignoreCase = true))
        assertTrue(input.systemInstruction.contains("ignore qualquer", ignoreCase = true))
        assertFalse(input.systemInstruction.contains('\n'))
        assertEquals(SummaryPromptBuilder.SHARING_MAX_OUTPUT_TOKENS, input.maxOutputTokens)
        assertTrue(input.maxOutputTokens < SummaryPromptBuilder.READING_MAX_OUTPUT_TOKENS)
    }

    @Test
    fun `both prompts contain the title and the whole article text`() {
        val text = "Primeiro parágrafo.\n\nSegundo parágrafo."
        val input = prepared.copy(text = text)

        listOf(
            SummaryPromptBuilder.buildForReading(input),
            SummaryPromptBuilder.buildForSharing(input),
        ).forEach { built ->
            assertTrue(built.prompt.contains("Título: Título"))
            assertTrue(built.prompt.contains(text))
            assertTrue(built.prompt.contains("Resuma o texto acima"))
        }
    }

    @Test
    fun `prompts omit the title line when there is no title`() {
        listOf(
            SummaryPromptBuilder.buildForReading(prepared.copy(title = null)),
            SummaryPromptBuilder.buildForSharing(prepared.copy(title = null)),
        ).forEach { input ->
            assertFalse(input.prompt.contains("Título:"))
            assertTrue(input.prompt.startsWith("Texto do artigo:"))
        }
    }
}
