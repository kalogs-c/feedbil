package com.kalogsc.feedbil.data.sync

import android.content.res.Resources
import com.kalogsc.feedbil.R

/** Builds the pt-BR text of the periodic-sync notification. */
object FeedSyncNotificationText {

    fun title(resources: Resources, newArticleCount: Int): String =
        resources.getQuantityString(
            R.plurals.sync_notification_title,
            newArticleCount,
            newArticleCount,
        )

    fun body(resources: Resources, tagNames: List<String>): String {
        val tags = tagNames.map(::sanitize).filter { it.isNotEmpty() }.distinct()
        if (tags.isEmpty()) return resources.getString(R.string.sync_notification_open)
        val joined = joinTagNames(
            names = tags,
            separator = resources.getString(R.string.sync_notification_tags_separator),
            lastSeparator = resources.getString(R.string.sync_notification_tags_last_separator),
            moreLabel = resources.getString(R.string.sync_notification_tags_more),
        )
        return resources.getString(R.string.sync_notification_tags, joined)
    }

    /**
     * Joins up to three names in pt-BR ("x", "x e y", "x, y e z"). A fourth or
     * later tag replaces the exact count with the [moreLabel] suffix, so the
     * focus stays on the names. The separators are arguments to keep this rule
     * testable on the JVM without Android resources. Callers must pass already
     * sanitized, non-blank, deduplicated names: this function does no cleanup
     * and counts duplicates towards the overflow suffix.
     */
    internal fun joinTagNames(
        names: List<String>,
        separator: String,
        lastSeparator: String,
        moreLabel: String,
    ): String {
        val shown = names.take(MAX_TAGS)
        if (names.size > MAX_TAGS) return shown.joinToString(separator) + moreLabel
        return when (shown.size) {
            0 -> ""
            1 -> shown[0]
            else -> shown.dropLast(1).joinToString(separator) + lastSeparator + shown.last()
        }
    }

    /** Tag names are user input: keep them on one line and bounded. */
    private fun sanitize(name: String): String = name
        .map { if (it.isISOControl() || it.isWhitespace()) ' ' else it }
        .joinToString("")
        .replace(WHITESPACE, " ")
        .trim()
        .take(MAX_TAG_LENGTH)

    private val WHITESPACE = Regex("\\s+")
    private const val MAX_TAGS = 3
    private const val MAX_TAG_LENGTH = 40
}
