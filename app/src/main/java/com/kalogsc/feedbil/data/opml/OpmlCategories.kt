package com.kalogsc.feedbil.data.opml

import java.util.Locale

/**
 * Encodes Feedbil tag names into the OPML 2.0 `category` attribute, a
 * comma-separated list of category strings.
 *
 * Commas, slashes, percent signs and XML whitespace in a name are
 * percent-escaped before XML escaping, so arbitrary tag names survive a round
 * trip. Attribute whitespace would otherwise be normalized to spaces when the
 * document is parsed. Values from other readers are decoded the same way;
 * malformed escapes stay literal instead of being guessed at.
 */
internal object OpmlCategories {

    fun encode(names: List<String>): String = names.joinToString(",") { name ->
        name.replace("%", "%25")
            .replace(",", "%2C")
            .replace("/", "%2F")
            .replace("\t", "%09")
            .replace("\n", "%0A")
            .replace("\r", "%0D")
    }

    fun decode(raw: String?): List<String> =
        raw?.split(',')?.map { decodeOne(it.trim()) }?.filter { it.isNotEmpty() } ?: emptyList()

    private fun decodeOne(value: String): String = buildString {
        var index = 0
        while (index < value.length) {
            if (value[index] == '%' && index + 2 < value.length) {
                val decoded = when (value.substring(index, index + 3).uppercase(Locale.ROOT)) {
                    "%25" -> "%"
                    "%2C" -> ","
                    "%2F" -> "/"
                    "%09" -> "\t"
                    "%0A" -> "\n"
                    "%0D" -> "\r"
                    else -> null
                }
                if (decoded != null) {
                    append(decoded)
                    index += 3
                    continue
                }
            }
            append(value[index])
            index++
        }
    }
}
