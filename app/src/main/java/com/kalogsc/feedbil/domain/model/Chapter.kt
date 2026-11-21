package com.kalogsc.feedbil.domain.model

/** Where a chapter list came from. Used to apply the approved source precedence. */
enum class ChapterSource {
    PODLOVE,
    DESCRIPTION,
    PODCAST_INDEX,
    /** Stored value was not produced by this app; ranked below all real sources. */
    UNKNOWN,
}

/**
 * A chapter marker for an audio article, as supplied (or derived) from the feed.
 *
 * [startMs] is an offset from the start of the audio, never a wall-clock time.
 * Titles are feed-provided text and must be sanitized before being rendered.
 */
data class Chapter(
    val id: Long = UNSAVED_ID,
    val articleId: Long,
    val startMs: Long,
    val title: String,
    val source: ChapterSource,
) {
    companion object {
        const val UNSAVED_ID = 0L
    }
}

/**
 * A chapter before it has an article id. Feeds supply chapters while the
 * article rows are still being inserted, so the local id is attached later.
 */
data class ChapterDraft(
    val startMs: Long,
    val title: String,
    val source: ChapterSource,
)
