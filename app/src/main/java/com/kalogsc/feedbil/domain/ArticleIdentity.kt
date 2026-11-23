package com.kalogsc.feedbil.domain

/**
 * The feed-scoped identity of an article: its guid when supplied, otherwise
 * its link. Entries with neither cannot be identified and are not stored.
 *
 * Keys are prefixed so a guid and a link with the same text never collide.
 * The same rule is used by mapping, chapter extraction, and metadata refresh
 * so all three agree on which stored row an incoming entry belongs to.
 */
object ArticleIdentity {

    fun of(guid: String?, link: String?): String? =
        guid.trimmedOrNull()?.let { "g:$it" }
            ?: link.trimmedOrNull()?.let { "l:$it" }

    private fun String?.trimmedOrNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
}
