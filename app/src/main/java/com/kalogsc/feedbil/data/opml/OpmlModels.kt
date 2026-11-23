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

/** Outcome of importing one document; counts make partial success explicit. */
sealed interface OpmlImportResult {
    data class Success(
        val imported: Int,
        val duplicates: Int,
        val invalid: Int,
    ) : OpmlImportResult

    data object InvalidDocument : OpmlImportResult
}
