package com.kalogsc.feedbil.data.opml

/** One subscription found in an OPML document, before validation. */
data class OpmlOutline(
    /** `title` or `text` from the outline, or null when neither is usable. */
    val name: String?,
    /** Raw `xmlUrl` attribute, trimmed but not yet validated. */
    val url: String,
)

sealed interface OpmlParseResult {
    data class Success(val outlines: List<OpmlOutline>) : OpmlParseResult

    /** Not an OPML document, malformed XML, or too large to read safely. */
    data object InvalidDocument : OpmlParseResult
}

/** Why a row in the import preview cannot be imported. */
enum class OpmlImportStatus {
    /** Valid and not already stored; the user may exclude it. */
    NEW,
    /** Its URL already belongs to a stored feed. */
    DUPLICATE_IN_STORAGE,
    /** The same URL appeared earlier in this document. */
    DUPLICATE_IN_FILE,
    /** The URL is not an absolute http(s) URL. */
    INVALID_URL,
    /** No usable name could be derived from the outline or the URL host. */
    INVALID_NAME,
}

/**
 * One row of the import preview. [name] comes from the document, falling back
 * to its URL only for rows that cannot be imported.
 */
data class OpmlImportCandidate(
    val name: String,
    val url: String,
    val status: OpmlImportStatus,
) {
    val isImportable: Boolean get() = status == OpmlImportStatus.NEW
}

/** Parsed document ready for the user to review before anything is stored. */
sealed interface OpmlPrepareResult {
    data class Candidates(val items: List<OpmlImportCandidate>) : OpmlPrepareResult

    /** Not an OPML document, malformed XML, or too large to read safely. */
    data object InvalidDocument : OpmlPrepareResult
}
