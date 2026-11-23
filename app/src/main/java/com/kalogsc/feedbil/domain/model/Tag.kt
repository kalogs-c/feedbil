package com.kalogsc.feedbil.domain.model

/**
 * A user-created label that can be attached to feeds.
 *
 * @property id local row identity; [UNSAVED_ID] until the tag is stored.
 * @property name user-provided display name, unique ignoring case.
 * @property colorHex display colour in `#RRGGBB` form. New tags take a random
 *   colour from `TagColors`; the edit page lets the user pick any colour.
 */
data class Tag(
    val id: Long = UNSAVED_ID,
    val name: String,
    val colorHex: String,
) {
    companion object {
        const val UNSAVED_ID = 0L
    }
}
