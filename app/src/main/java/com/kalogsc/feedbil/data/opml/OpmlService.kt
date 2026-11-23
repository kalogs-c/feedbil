package com.kalogsc.feedbil.data.opml

import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.domain.HttpUrlValidator
import java.net.URI

/**
 * Coordinates OPML import and export with local storage.
 *
 * Import is offline and conservative: it validates URLs locally, never
 * overwrites an existing feed, and reports how many entries were skipped.
 */
class OpmlService(
    private val feedRepository: FeedRepository,
) {

    suspend fun import(xml: String): OpmlImportResult {
        val outlines = when (val parsed = OpmlParser.parse(xml)) {
            OpmlParseResult.InvalidDocument -> return OpmlImportResult.InvalidDocument
            is OpmlParseResult.Success -> parsed.outlines
        }

        var imported = 0
        var duplicates = 0
        var invalid = 0
        val seen = HashSet<String>()

        for (outline in outlines) {
            val url = HttpUrlValidator.sanitize(outline.url)
            if (url == null) {
                invalid++
                continue
            }
            if (!seen.add(url) || feedRepository.isUrlTaken(url)) {
                duplicates++
                continue
            }
            val name = outline.name ?: URI(url).host
            feedRepository.add(name, url)
            imported++
        }
        return OpmlImportResult.Success(imported = imported, duplicates = duplicates, invalid = invalid)
    }

    suspend fun export(): String = OpmlExporter.export(feedRepository.getAll())
}
