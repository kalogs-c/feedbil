package com.kalogsc.feedbil.ai

import com.kalogsc.feedbil.domain.model.Article

/**
 * Prepares bounded article text for document indexing. It reuses the summary
 * sanitizer, so scripts, styles and embedded instructions in feed HTML are
 * handled exactly as on screen. The task prefix makes the text data, not a
 * command to the embedding model.
 */
object EmbeddingTextBuilder {
    const val DOCUMENT_PREFIX = "task: search result | text: "
    /** The query side of the same task; documents use [DOCUMENT_PREFIX]. */
    const val QUERY_PREFIX = "task: search result | query: "
    /**
     * The embedding model's signature accepts at most 128 tokens. A 384-character
     * article excerpt was measured at 134 tokens on device, so keep a generous
     * margin below that limit; the prefix counts towards the cap too.
     */
    const val MAX_LENGTH = 320
    const val MIN_TEXT_LENGTH = 40

    fun prepare(article: Article): String? {
        val text = SummaryInputBuilder.prepare(article)?.text?.trim() ?: return null
        if (text.length < MIN_TEXT_LENGTH) return null
        return (DOCUMENT_PREFIX + text).take(MAX_LENGTH)
    }

    /** Null for a blank query; otherwise the bounded, task-prefixed query text. */
    fun prepareQuery(query: String): String? {
        val text = query.trim()
        if (text.isEmpty()) return null
        return (QUERY_PREFIX + text).take(MAX_LENGTH)
    }
}
