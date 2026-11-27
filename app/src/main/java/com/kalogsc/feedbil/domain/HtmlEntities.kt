package com.kalogsc.feedbil.domain

/**
 * Decodes HTML entities in feed-provided text.
 *
 * Feed content is untrusted: only a fixed set of named entities and numeric
 * character references are recognised. Unknown, malformed or oversized
 * references are left as-is. Article content and podcast chapter titles use
 * this one rule, so entity decoding is identical in both places even though
 * chapter titles additionally strip markup and collapse whitespace.
 */
object HtmlEntities {

    private val namedEntities = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to "\u00A0", "ndash" to "–", "mdash" to "—", "hellip" to "…",
        "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”",
        "bull" to "•", "middot" to "·", "copy" to "©", "reg" to "®", "trade" to "™",
        "aacute" to "á", "Aacute" to "Á", "eacute" to "é", "Eacute" to "É",
        "iacute" to "í", "Iacute" to "Í", "oacute" to "ó", "Oacute" to "Ó",
        "uacute" to "ú", "Uacute" to "Ú", "atilde" to "ã", "Atilde" to "Ã",
        "ccedil" to "ç", "Ccedil" to "Ç",
    )

    /** Returns [text] with entities decoded; null input is an empty string. */
    fun decode(text: String?): String {
        if (text == null) return ""
        if ('&' !in text) return text
        val result = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            if (text[index] != '&') {
                result.append(text[index])
                index++
                continue
            }
            val semicolon = text.indexOf(';', index + 1)
            // Bounds the scan over untrusted text and rejects oversized references.
            if (semicolon < 0 || semicolon - index > 12) {
                result.append('&')
                index++
                continue
            }
            val entity = text.substring(index + 1, semicolon)
            val decoded = when {
                entity.startsWith("#x", ignoreCase = true) ->
                    entity.substring(2).toIntOrNull(16)?.let(::codePoint)
                entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let(::codePoint)
                // Exact case first: "Aacute" is "Á", while the lowercase fallback maps "á".
                else -> namedEntities[entity] ?: namedEntities[entity.lowercase()]
            }
            if (decoded != null) {
                result.append(decoded)
                index = semicolon + 1
            } else {
                result.append('&')
                index++
            }
        }
        return result.toString()
    }

    private fun codePoint(value: Int): String? =
        if (value in 0..0x10FFFF && value !in 0xD800..0xDFFF) {
            String(Character.toChars(value))
        } else {
            null
        }
}
