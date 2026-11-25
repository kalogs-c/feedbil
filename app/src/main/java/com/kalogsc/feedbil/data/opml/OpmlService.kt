package com.kalogsc.feedbil.data.opml

import com.kalogsc.feedbil.data.FeedRepository
import com.kalogsc.feedbil.data.TagRepository
import com.kalogsc.feedbil.domain.FeedInputValidator
import com.kalogsc.feedbil.domain.HttpUrlValidator
import com.kalogsc.feedbil.domain.TagInputValidator
import java.net.URI
import java.util.Locale

/**
 * Coordinates OPML import and export with local storage.
 *
 * Import is a two-step, offline operation: [prepare] classifies every outline
 * without writing anything, and [importSelected] stores only the rows the user
 * confirmed. Names come from the untrusted document and are checked with the
 * same rule as the feed form; nothing is invented. Tags come from the standard
 * OPML `category` attribute and reuse local tags by name.
 */
class OpmlService(
    private val feedRepository: FeedRepository,
    private val tagRepository: TagRepository,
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
            val tags = validTags(outline.categories)
            candidates += OpmlImportCandidate(
                name = name,
                url = url,
                status = status,
                tags = tags.names,
                skippedTagCount = tags.skipped,
            )
        }
        return OpmlPrepareResult.Candidates(candidates)
    }

    /** Stores only selected, importable rows and returns how many feeds were stored. */
    suspend fun importSelected(selected: List<OpmlImportCandidate>): Int {
        var imported = 0
        for (candidate in selected) {
            if (!candidate.isImportable) continue
            val feed = feedRepository.add(candidate.name, candidate.url)
            if (candidate.tags.isNotEmpty()) {
                val tagIds = candidate.tags.map { tagRepository.create(it).id }.toSet()
                tagRepository.setFeedTags(feed.id, tagIds)
            }
            imported++
        }
        return imported
    }

    suspend fun export(): String {
        val feeds = feedRepository.getAll()
        val tagsByFeed = feeds.associate { feed ->
            feed.id to tagRepository.getByFeed(feed.id).map { it.name }
        }
        return OpmlExporter.export(feeds, tagsByFeed)
    }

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

    /** Keeps valid, unique tag names in file order and counts the rest as skipped. */
    private fun validTags(raw: String?): ValidTags {
        val names = mutableListOf<String>()
        val seen = HashSet<String>()
        var skipped = 0
        for (name in OpmlCategories.decode(raw)) {
            if (TagInputValidator.nameError(name) != null || !seen.add(name.lowercase(Locale.ROOT))) {
                skipped++
            } else {
                names += name
            }
        }
        return ValidTags(names, skipped)
    }

    private data class ValidTags(val names: List<String>, val skipped: Int)

    private fun urlHost(url: String): String? = runCatching { URI(url).host }.getOrNull()
}
