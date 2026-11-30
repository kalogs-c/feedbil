package com.kalogsc.feedbil.domain.search

import com.kalogsc.feedbil.domain.HtmlEntities
import com.kalogsc.feedbil.domain.model.ArticleListItem
import java.text.Normalizer
import java.util.Locale

/** One article matched by the local text pass, with its text relevance score. */
data class TextSearchMatch(
    val item: ArticleListItem,
    val score: Int,
)

/**
 * Pre-normalized titles and excerpts for a list snapshot. Building it once keeps
 * each keystroke's scan cheap; the index is rebuilt off the main thread whenever
 * the article list changes.
 */
class ArticleSearchIndex internal constructor(
    internal val entries: List<IndexedArticle>,
) {
    companion object {
        val Empty = ArticleSearchIndex(emptyList())
    }
}

internal data class IndexedArticle(
    val item: ArticleListItem,
    val normalizedTitle: String,
    val normalizedExcerpt: String,
)

/**
 * Case- and accent-insensitive search over titles and feed excerpts. This is a
 * local first pass: it has no model, network or storage dependency, so it works
 * immediately and covers every retained article.
 */
object ArticleTextSearch {

    const val MAX_RESULTS = 50

    /**
     * Bounds the strings held for every article. Feed descriptions can contain
     * full HTML bodies; indexing an unbounded copy would multiply memory by the
     * whole library. Titles are normally short, so this only guards bad feeds.
     */
    const val MAX_INDEXED_TITLE_LENGTH = 300
    const val MAX_INDEXED_EXCERPT_LENGTH = 600
    /** Raw feed text is bounded before tag/entity cleanup to cap transient work. */
    const val MAX_RAW_TEXT_LENGTH = 4_000

    private val DIACRITICS = Regex("\\p{M}+")
    private val SEPARATORS = Regex("[^a-z0-9]+")
    private val MARKUP = Regex("<[^>]*>")
    private val WHITESPACE = Regex("\\s+")

    /**
     * Common Portuguese words that carry no retrieval signal. They are already
     * normalized (no accents) because they are compared after [normalize].
     */
    private val STOPWORDS = setOf(
        "a", "o", "as", "os", "ao", "aos", "de", "da", "do", "das", "dos",
        "em", "na", "no", "nas", "nos", "num", "numa", "nuns", "numas",
        "um", "uma", "uns", "umas", "e", "ou", "que", "se", "por", "para",
        "pra", "com", "sem", "pelo", "pela", "pelos", "pelas", "entre",
        "sobre", "ate", "como", "mais", "menos", "mas", "seu", "sua", "seus",
        "suas", "este", "esta", "esse", "essa", "isso", "aquilo", "eu", "tu",
        "ele", "ela", "eles", "elas", "me", "te", "lhe", "lhes", "vos",
        "meu", "minha", "muito", "muita", "ja", "nao", "sim", "so", "tambem",
        "quando", "onde", "qual", "quais", "quem", "foi", "ser", "sao", "eh",
        "the", "and", "of", "to", "in", "is",
    )

    /** Lowercases and strips accents; lengths and offsets are not preserved. */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase(Locale.ROOT)

    fun build(articles: List<ArticleListItem>): ArticleSearchIndex =
        ArticleSearchIndex(
            articles.map { item ->
                IndexedArticle(
                    item = item,
                    normalizedTitle = normalize(
                        searchableText(item.article.title.orEmpty(), MAX_INDEXED_TITLE_LENGTH),
                    ),
                    normalizedExcerpt = normalize(
                        searchableText(item.article.description.orEmpty(), MAX_INDEXED_EXCERPT_LENGTH),
                    ),
                )
            },
        )

    /**
     * Returns scored matches, best first. A query whose meaningful tokens are
     * all stopwords yields nothing rather than matching the whole library.
     */
    fun find(index: ArticleSearchIndex, query: String): List<TextSearchMatch> {
        val tokens = tokens(query)
        if (tokens.isEmpty()) return emptyList()
        val phrase = tokens.joinToString(" ")
        return index.entries
            .mapNotNull { entry ->
                val score = score(entry, tokens, phrase)
                if (score > 0) TextSearchMatch(entry.item, score) else null
            }
            .sortedWith(
                compareByDescending<TextSearchMatch> { it.score }
                    .thenByDescending { it.item.article.publishedAt }
                    .thenByDescending { it.item.article.id },
            )
            .take(MAX_RESULTS)
    }

    private fun tokens(query: String): List<String> =
        normalize(query)
            .split(SEPARATORS)
            .filter { token -> token.length >= 2 && token !in STOPWORDS }
            .distinct()

    /** False when nothing but stopwords or one-letter tokens remain. */
    fun isSearchable(query: String): Boolean = tokens(query).isNotEmpty()

    /**
     * Strips markup and decodes entities before indexing. Search must match the
     * text a reader sees, not tag names or attributes, and feed content is
     * untrusted. The raw input and result are both bounded.
     */
    private fun searchableText(raw: String, maxLength: Int): String {
        if (raw.isEmpty()) return ""
        val withoutMarkup = MARKUP.replace(raw.take(MAX_RAW_TEXT_LENGTH), " ")
        return WHITESPACE.replace(HtmlEntities.decode(withoutMarkup), " ")
            .trim()
            .take(maxLength)
    }

    private fun score(entry: IndexedArticle, tokens: List<String>, phrase: String): Int {
        var matched = 0
        var score = 0
        for (token in tokens) {
            if (entry.normalizedTitle.contains(token)) {
                matched++
                score += 4
            } else if (entry.normalizedExcerpt.contains(token)) {
                matched++
                score += 1
            }
        }
        if (matched == 0) return 0
        if (matched == tokens.size) score += 2
        if (tokens.size > 1) {
            if (entry.normalizedTitle.contains(phrase)) {
                score += 4
            } else if (entry.normalizedExcerpt.contains(phrase)) {
                score += 1
            }
        }
        return score
    }
}
