package com.kalogsc.feedbil.domain.recommendation

/** Localized title and generated body of the daily recommendation notification. */
data class NotificationContent(
    val title: String,
    val body: String,
)

/**
 * Pure content builder: a body is required, so no path can post a blank or
 * placeholder notification. The caller supplies the localized title string.
 */
object NotificationContentBuilder {
    fun build(title: String, body: String?): NotificationContent? {
        val cleanTitle = title.trim().takeIf { it.isNotEmpty() } ?: return null
        val cleanBody = body?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return NotificationContent(cleanTitle, cleanBody)
    }
}
