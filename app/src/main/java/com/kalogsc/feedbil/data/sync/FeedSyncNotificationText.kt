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
        val shown = tags.take(MAX_TAGS)
        val hidden = tags.size - shown.size
        return when {
            tags.isEmpty() -> resources.getString(R.string.sync_notification_open)
            tags.size == 1 -> resources.getString(R.string.sync_notification_tag_one, shown[0])
            tags.size == 2 -> resources.getString(
                R.string.sync_notification_tag_two,
                shown[0],
                shown[1],
            )
            hidden > 0 -> resources.getString(
                R.string.sync_notification_tag_more_prefix,
                shown[0],
                shown[1],
                shown[2],
            ) + " " + resources.getQuantityString(
                R.plurals.sync_notification_tag_more_hidden,
                hidden,
                hidden,
            )
            else -> resources.getString(
                R.string.sync_notification_tag_three,
                shown[0],
                shown[1],
                shown[2],
            )
        }
    }

    /**
     * Tag names come from the feed and are untrusted: keep them on one line and
     * bounded so a malicious name cannot fill the notification shade.
     */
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
