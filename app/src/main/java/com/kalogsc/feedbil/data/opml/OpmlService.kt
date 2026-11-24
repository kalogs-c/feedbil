package com.kalogsc.feedbil.data.opml

import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.domain.FeedInputValidator
import com.kalogsc.feedbil.domain.HttpUrlValidator
import java.net.URI

/**
 * Coordinates OPML import and export with local storage.
 *
 * Import is a two-step, offline operation: [prepare] classifies every outline
 * without writing anything, and [importSelected] stores only the rows the user
 * confirmed. Names come from the untrusted document and are checked with the
 * same rule as the feed form; nothing is invented.
 */
class OpmlService(
    private val feedRepository: FeedRepository,
) {

    suspend fun prepare(xml: String): OpmlPrepareResult {
        val outlines = when (val parsed = OpmlParser.parse(xml)) {
            OpmlParseResult.InvalidDocument -> return OpmlPrepareResult.InvalidDocument
            is OpmlParseResult.Success -> parsed.outlines
        }

        val candidates = mutableListOf<OpmlImportCandidate>()
        val seen = HashSet<String>()
        for (outline in outlines) {
            val rawUrl = outline.url.trim()
            val url = HttpUrlValidator.sanitize(outline.url)
            if (url == null) {
                candidates += OpmlImportCandidate(
                    name = outline.name?.takeIf { it.isNotEmpty() } ?: rawUrl,
                    url = rawUrl,
                    status = OpmlImportStatus.INVALID_URL,
                )
                continue
            }
            val name = resolvedName(outline, url)
            if (name == null) {
                candidates += OpmlImportCandidate(
                    name = outline.name?.takeIf { it.isNotEmpty() }
                        ?: urlHost(url)
                        ?: url,
                    url = url,
                    status = OpmlImportStatus.INVALID_NAME,
                )
                continue
            }
            val status = when {
                feedRepository.isUrlTaken(url) -> OpmlImportStatus.DUPLICATE_IN_STORAGE
                !seen.add(url) -> OpmlImportStatus.DUPLICATE_IN_FILE
                else -> OpmlImportStatus.NEW
            }
            candidates += OpmlImportCandidate(name = name, url = url, status = status)
        }
        return OpmlPrepareResult.Candidates(candidates)
    }

    /** Stores only selected, importable rows and returns how many were stored. */
    suspend fun importSelected(selected: List<OpmlImportCandidate>): Int {
        var imported = 0
        for (candidate in selected) {
            if (!candidate.isImportable) continue
            feedRepository.add(candidate.name, candidate.url)
            imported++
        }
        return imported
    }

    suspend fun export(): String = OpmlExporter.export(feedRepository.getAll())

    /**
     * An outline name is untrusted: prefer it only when it passes the feed-form
     * name rule, then fall back to the URL host under the same rule.
     */
    private fun resolvedName(outline: OpmlOutline, url: String): String? {
        val preferred = outline.name?.takeIf { FeedInputValidator.nameError(it) == null }
        return (preferred ?: urlHost(url))
            ?.trim()
            ?.takeIf { FeedInputValidator.nameError(it) == null }
    }

    private fun urlHost(url: String): String? = runCatching { URI(url).host }.getOrNull()
}
