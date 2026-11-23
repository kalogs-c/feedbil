package com.kalogsc.feedbil.ui.articles

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.kalogsc.feedbil.domain.ChapterTimeParser
import com.kalogsc.feedbil.domain.HttpUrlValidator
import com.kalogsc.feedbil.domain.model.Article

/** Annotation tag used for clickable chapter timestamps inside article text. */
const val TIMESTAMP_ANNOTATION_TAG = "timestamp"

/** A readable piece of feed content. Images are blocks so they can size naturally. */
sealed interface ArticleBlock {
    data class Paragraph(val text: AnnotatedString) : ArticleBlock
    data class Image(val url: String, val alt: String? = null) : ArticleBlock
    data class Heading(val text: AnnotatedString, val level: Int) : ArticleBlock
    data class ListItem(val text: AnnotatedString, val ordered: Boolean, val index: Int) : ArticleBlock
    data class Quote(val text: AnnotatedString) : ArticleBlock
    data class Table(val caption: AnnotatedString?, val rows: List<Row>) : ArticleBlock {
        data class Row(val cells: List<Cell>, val isHeader: Boolean = false)
        data class Cell(val text: AnnotatedString, val isHeader: Boolean = false)
    }
}

/**
 * Feeds often supply the hero image through the same field that also produces
 * the first inline `<img>` block. Drop that first duplicate so the picture is
 * not rendered twice; later occurrences are kept because the publisher may
 * repeat an image deliberately.
 */
fun List<ArticleBlock>.withoutHeroDuplicate(heroUrl: String?): List<ArticleBlock> {
    val hero = HttpUrlValidator.sanitize(heroUrl) ?: return this
    var removed = false
    return filter { block ->
        if (!removed && block is ArticleBlock.Image && block.url == hero) {
            removed = true
            false
        } else {
            true
        }
    }
}

/**
 * The text a block contributes to the AI prompt. Images have no feed-provided
 * text (alt text is a description, not article content), so they contribute
 * nothing; table cells are joined so their content is not lost from summaries.
 */
fun ArticleBlock.plainText(): String = when (this) {
    is ArticleBlock.Paragraph -> text.text
    is ArticleBlock.Image -> ""
    is ArticleBlock.Heading -> text.text
    is ArticleBlock.ListItem -> text.text
    is ArticleBlock.Quote -> text.text
    is ArticleBlock.Table -> buildString {
        caption?.let { append(it.text).append('\n') }
        rows.joinTo(this, separator = "\n") { row ->
            row.cells.joinToString(" | ") { it.text.text }
        }
    }
}

/**
 * Turns the HTML supplied by a feed into Compose text, image and table blocks.
 *
 * Feed content is untrusted: scripts, styles, HTML comments, iframes and every
 * non-http(s) URL are dropped. Only a small set of formatting tags is kept.
 * The parser is deliberately forgiving — malformed markup produces less
 * formatting, never an exception, and never discards the rest of the article —
 * and has no Android dependency so it can be tested on the JVM.
 */
object ArticleContentFormatter {

    private const val MAX_HTML_CHARS = 200_000
    private const val MAX_TABLE_ROWS = 50
    private const val MAX_TABLE_COLUMNS = 20
    private const val COMMENT_START = "<!--"
    private const val COMMENT_END = "-->"

    /** The structured block currently receiving text, if any. */
    private sealed interface ActiveBlock {
        data object Text : ActiveBlock
        data class Heading(val level: Int) : ActiveBlock
        data class ListItem(val ordered: Boolean, val index: Int) : ActiveBlock
        data object Quote : ActiveBlock
    }

    private val tagName = Regex("</?([A-Za-z][A-Za-z0-9:-]*)")
    private val whitespace = Regex("\\s+")
    private val timestampLink = Regex("""(?<!\d)(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?!\d)""")

    private val skippedTags = setOf(
        "script", "style", "iframe", "noscript", "svg", "object", "embed", "form",
    )
    private val headingTags = setOf("h1", "h2", "h3", "h4", "h5", "h6")
    private val paragraphTags = setOf(
        "p", "div", "section", "article", "figure", "figcaption",
    )
    private val tableTags = setOf(
        "table", "thead", "tbody", "tfoot", "tr", "th", "td", "caption",
    )
    private val skippedCloseTags = skippedTags.associateWith {
        Regex("""(?i)</\s*$it\s*>""")
    }
    private val srcAttribute = attributeRegex("src")
    private val hrefAttribute = attributeRegex("href")
    private val altAttribute = attributeRegex("alt")

    /**
     * Prefer the full `content:encoded` field; fall back to the description.
     * Timestamps become clickable annotations only for podcast articles, when
     * the caller passes `timestampsClickable = true`.
     */
    fun format(article: Article, timestampsClickable: Boolean = false): List<ArticleBlock> =
        parse(article.contentHtml ?: article.description, timestampsClickable)

    fun parse(html: String?, timestampsClickable: Boolean = false): List<ArticleBlock> {
        if (html.isNullOrBlank()) return emptyList()

        // Remove comments from the full HTML before truncating: a comment may
        // contain a fake closing tag for a skipped element, or straddle the
        // cap. Comment detection inside the loop would miss both cases.
        val source = stripComments(html).take(MAX_HTML_CHARS)
        val blocks = mutableListOf<ArticleBlock>()
        var paragraph = Paragraph()
        var table: TableBuilder? = null
        var activeBlock: ActiveBlock = ActiveBlock.Text
        val listStack = ArrayDeque<ListState>()

        /** Inline formatting applies to the cell/caption when inside a table. */
        fun activeParagraph(): Paragraph = table?.activeParagraph() ?: paragraph

        /**
         * Emits the accumulated text as whichever block is open. Block-level
         * tags inside a heading/list item/quote call this too, so the block
         * type is preserved instead of falling back to a plain paragraph.
         */
        fun finishParagraph() {
            paragraph.toAnnotatedString()?.let { text ->
                blocks += when (val block = activeBlock) {
                    ActiveBlock.Text -> ArticleBlock.Paragraph(text)
                    is ActiveBlock.Heading -> ArticleBlock.Heading(text, block.level)
                    is ActiveBlock.ListItem -> ArticleBlock.ListItem(text, block.ordered, block.index)
                    ActiveBlock.Quote -> ArticleBlock.Quote(text)
                }
            }
            paragraph = Paragraph()
        }

        fun closeActiveBlock() {
            finishParagraph()
            activeBlock = ActiveBlock.Text
        }

        fun finishTable() {
            table?.finish()?.let { blocks += it }
            table = null
        }

        fun handleTableTag(name: String, closing: Boolean) {
            val current = table
            if (name == "table") {
                when {
                    closing && current != null && current.nestedDepth > 0 -> current.nestedDepth--
                    closing -> finishTable()
                    current == null -> {
                        finishParagraph()
                        activeBlock = ActiveBlock.Text
                        table = TableBuilder()
                    }
                    current.isInsideCell() -> current.nestedDepth++
                    else -> {
                        // A sibling table with a missing closing tag: start fresh.
                        finishTable()
                        finishParagraph()
                        activeBlock = ActiveBlock.Text
                        table = TableBuilder()
                    }
                }
                return
            }
            // Nested table markup is flattened into the surrounding cell text.
            val builder = current ?: return
            if (builder.nestedDepth > 0) return
            when (name) {
                "thead", "tbody", "tfoot" -> builder.inHead = !closing && name == "thead"
                "caption" -> {
                    builder.finishCaption()
                    if (!closing) builder.inCaption = true
                }
                "tr" -> if (closing) builder.finishRow() else builder.startRow(builder.inHead)
                "th", "td" -> if (closing) builder.finishCell() else builder.startCell(name == "th")
            }
        }

        var index = 0
        while (index < source.length) {
            if (source[index] != '<') {
                val next = source.indexOf('<', index).let { if (it < 0) source.length else it }
                val text = decodeEntities(source.substring(index, next)).replace(whitespace, " ")
                if (text.isNotEmpty()) activeParagraph().append(text)
                index = next
                continue
            }

            val tagEnd = findTagEnd(source, index)
            if (tagEnd < 0) {
                activeParagraph().append("<")
                index++
                continue
            }

            val rawTag = source.substring(index, tagEnd + 1)
            index = tagEnd + 1

            val nameMatch = tagName.find(rawTag)
            if (nameMatch == null) {
                activeParagraph().append(decodeEntities(rawTag))
                continue
            }

            val closing = rawTag.startsWith("</")
            when (val name = nameMatch.groupValues[1].lowercase()) {
                in skippedTags -> if (!closing) {
                    index = skipSkippedContent(source, index, rawTag, name)
                }

                "img" -> if (!closing && table == null) {
                    val src = HttpUrlValidator.sanitize(decodeEntities(attribute(rawTag, srcAttribute)))
                    if (src != null) {
                        val alt = decodeEntities(attribute(rawTag, altAttribute))
                            .trim()
                            .takeIf { it.isNotEmpty() }
                        finishParagraph()
                        blocks += ArticleBlock.Image(src, alt)
                    }
                }

                "br" -> activeParagraph().append("\n")

                in tableTags -> handleTableTag(name, closing)

                in headingTags -> if (table == null) {
                    if (closing) {
                        closeActiveBlock()
                    } else {
                        closeActiveBlock()
                        activeBlock = ActiveBlock.Heading(name[1] - '0')
                    }
                }

                "ul", "ol" -> if (table == null) {
                    if (closing) {
                        closeActiveBlock()
                        if (listStack.isNotEmpty()) listStack.removeLast()
                    } else {
                        listStack.addLast(ListState(name == "ol"))
                    }
                }

                "li" -> if (table == null) {
                    if (closing) {
                        closeActiveBlock()
                    } else {
                        closeActiveBlock()
                        val state = listStack.lastOrNull()
                        state?.let { it.index += 1 }
                        activeBlock = ActiveBlock.ListItem(
                            ordered = state?.ordered ?: false,
                            index = state?.index ?: 1,
                        )
                    }
                }

                "blockquote" -> if (table == null) {
                    if (closing) {
                        if (activeBlock is ActiveBlock.Quote) closeActiveBlock()
                    } else {
                        closeActiveBlock()
                        activeBlock = ActiveBlock.Quote
                    }
                }

                in paragraphTags -> {
                    if (table == null) finishParagraph()
                    else table?.markBlockBoundary()
                }

                "b", "strong" -> {
                    val target = activeParagraph()
                    target.flushRun()
                    target.bold = !closing
                }

                "i", "em" -> {
                    val target = activeParagraph()
                    target.flushRun()
                    target.italic = !closing
                }

                "u" -> {
                    val target = activeParagraph()
                    target.flushRun()
                    target.underline = !closing
                }

                "a" -> {
                    val target = activeParagraph()
                    target.flushRun()
                    target.link = if (closing) null else {
                        HttpUrlValidator.sanitize(decodeEntities(attribute(rawTag, hrefAttribute)))
                    }
                }

                else -> Unit
            }
        }

        finishTable()
        finishParagraph()
        return if (timestampsClickable) blocks.withTimestampLinks() else blocks
    }

    /** Adds non-destructive string annotations so the UI can seek on tap. */
    private fun List<ArticleBlock>.withTimestampLinks(): List<ArticleBlock> = map { block ->
        when (block) {
            is ArticleBlock.Paragraph -> block.copy(text = block.text.withTimestampLinks())
            is ArticleBlock.Heading -> block.copy(text = block.text.withTimestampLinks())
            is ArticleBlock.ListItem -> block.copy(text = block.text.withTimestampLinks())
            is ArticleBlock.Quote -> block.copy(text = block.text.withTimestampLinks())
            is ArticleBlock.Table -> block.copy(
                caption = block.caption?.withTimestampLinks(),
                rows = block.rows.map { row ->
                    row.copy(cells = row.cells.map { it.copy(text = it.text.withTimestampLinks()) })
                },
            )
            is ArticleBlock.Image -> block
        }
    }

    private fun AnnotatedString.withTimestampLinks(): AnnotatedString {
        val builder = AnnotatedString.Builder(this)
        val links = getLinkAnnotations(0, text.length)
        timestampLink.findAll(text).forEach { match ->
            if (links.any { match.range.first < it.end && it.start < match.range.last + 1 }) {
                return@forEach
            }
            val startMs = ChapterTimeParser.parse(match.value) ?: return@forEach
            builder.addStringAnnotation(
                TIMESTAMP_ANNOTATION_TAG,
                startMs.toString(),
                match.range.first,
                match.range.last + 1,
            )
        }
        return builder.toAnnotatedString()
    }

    /**
     * Moves past the body of a skipped tag. Self-closing tags have no body, and
     * closing tags tolerate whitespace. If no closing tag is found, parsing
     * continues after the opening tag: its body may be shown as plain text, but
     * a malformed tag can never hide the rest of the article.
     */
    private fun skipSkippedContent(source: String, start: Int, rawTag: String, name: String): Int {
        if (rawTag.trimEnd().endsWith("/")) return start
        val close = skippedCloseTags.getValue(name).find(source, start) ?: return start
        return close.range.last + 1
    }

    /**
     * Removes complete comments from the whole source before it is capped.
     * A linear scan is deliberate: a lazy DOTALL regex backtracks once per
     * unterminated `<!--`, which is quadratic on hostile feeds and runs on the
     * UI thread. Unterminated markers are left for the main loop, which degrades
     * them to plain text without hiding the rest of the article.
     */
    private fun stripComments(html: String): String {
        val cleaned = StringBuilder(html.length)
        var copied = 0
        var search = 0
        while (true) {
            val start = html.indexOf(COMMENT_START, search)
            if (start < 0) break
            val end = html.indexOf(COMMENT_END, start + COMMENT_START.length)
            if (end < 0) break
            cleaned.append(html, copied, start)
            copied = end + COMMENT_END.length
            search = copied
        }
        if (copied == 0) return html
        return cleaned.append(html, copied, html.length).toString()
    }

    /** Finds the `>` that closes a tag, ignoring `>` inside quoted attributes. */
    private fun findTagEnd(source: String, start: Int): Int {
        var quote: Char? = null
        for (i in start + 1 until source.length) {
            val char = source[i]
            when {
                quote != null -> if (char == quote) quote = null
                char == '"' || char == '\'' -> quote = char
                char == '>' -> return i
            }
        }
        return -1
    }

    private fun attributeRegex(name: String): Regex = Regex(
        """(?i)(?<=\s)${Regex.escape(name)}\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
    )

    private fun attribute(tag: String, regex: Regex): String? {
        val match = regex.find(tag) ?: return null
        return match.groupValues[1]
            .ifEmpty { match.groupValues[2] }
            .ifEmpty { match.groupValues[3] }
    }

    private val namedEntities = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to "\u00A0", "ndash" to "–", "mdash" to "—", "hellip" to "…",
        "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”",
        "bull" to "•", "middot" to "·", "copy" to "©", "reg" to "®", "trade" to "™",
        "aacute" to "á", "Aacute" to "Á", "eacute" to "é", "Eacute" to "É",
        "iacute" to "í", "Iacute" to "Í", "oacute" to "ó", "Oacute" to "Ó",
        "uacute" to "ú", "Uacute" to "Ú", "atilde" to "ã", "Atilde" to "Ã",
        "ccedil" to "ç", "Ccedil" to "Ç",
    )

    private fun decodeEntities(text: String?): String {
        if (text == null) return ""
        if ('&' !in text) return text
        val result = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            if (text[index] != '&') {
                result.append(text[index])
                index++
                continue
            }
            val semicolon = text.indexOf(';', index + 1)
            if (semicolon < 0 || semicolon - index > 12) {
                result.append('&')
                index++
                continue
            }
            val entity = text.substring(index + 1, semicolon)
            val decoded = when {
                entity.startsWith("#x", ignoreCase = true) ->
                    entity.substring(2).toIntOrNull(16)?.let(::codePoint)
                entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let(::codePoint)
                else -> namedEntities[entity]
            }
            if (decoded != null) {
                result.append(decoded)
                index = semicolon + 1
            } else {
                result.append('&')
                index++
            }
        }
        return result.toString()
    }

    private fun codePoint(value: Int): String? =
        if (value in 0..0x10FFFF && value !in 0xD800..0xDFFF) {
            String(Character.toChars(value))
        } else {
            null
        }

    /** Accumulates one paragraph, applying style spans to each text run. */
    private class Paragraph {
        private val builder = AnnotatedString.Builder()
        private val run = StringBuilder()

        var bold = false
        var italic = false
        var underline = false
        var link: String? = null

        fun append(text: String) {
            run.append(text)
        }

        fun appendBlockSeparator() {
            if (run.isNotEmpty() && !run.last().isWhitespace()) run.append('\n')
        }

        fun flushRun() {
            if (run.isEmpty()) return
            val start = builder.length
            builder.append(run.toString())
            val end = builder.length
            if (bold) builder.addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
            if (italic) builder.addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
            if (underline) {
                builder.addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
            }
            link?.let { builder.addLink(LinkAnnotation.Url(it), start, end) }
            run.setLength(0)
        }

        fun toAnnotatedString(): AnnotatedString? {
            flushRun()
            if (builder.length == 0) return null
            val full = builder.toAnnotatedString()
            val leading = full.text.takeWhile { it.isWhitespace() }.length
            val trailing = full.text.takeLastWhile { it.isWhitespace() }.length
            if (leading + trailing >= full.text.length) return null
            return full.subSequence(leading, full.text.length - trailing)
        }
    }

    private class ListState(val ordered: Boolean) {
        var index = 0
    }

    /** Collects rows and cells while a `<table>` is open. */
    private class TableBuilder {
        var caption: AnnotatedString? = null
            private set
        var inCaption = false
        var inHead = false
        var nestedDepth = 0

        private var captionParagraph = Paragraph()
        private val strayParagraph = Paragraph()
        private val rows = mutableListOf<ArticleBlock.Table.Row>()
        private val cells = mutableListOf<ArticleBlock.Table.Cell>()
        private var currentCell: Paragraph? = null
        private var cellIsHeader = false
        private var rowIsHeader = false

        fun isInsideCell(): Boolean = currentCell != null

        fun activeParagraph(): Paragraph = when {
            inCaption -> captionParagraph
            currentCell != null -> currentCell!!
            else -> strayParagraph
        }

        /** Keeps words in separate block-level elements inside a cell apart. */
        fun markBlockBoundary() {
            if (inCaption) captionParagraph.appendBlockSeparator()
            else currentCell?.appendBlockSeparator()
        }

        fun startRow(isHeader: Boolean) {
            finishRow()
            rowIsHeader = isHeader
        }

        fun startCell(isHeader: Boolean) {
            finishCell()
            currentCell = Paragraph()
            cellIsHeader = isHeader
            if (isHeader) rowIsHeader = true
        }

        fun finishCell() {
            val cell = currentCell ?: return
            if (cells.size < MAX_TABLE_COLUMNS) {
                cell.toAnnotatedString()?.let { cells += ArticleBlock.Table.Cell(it, cellIsHeader) }
            }
            currentCell = null
            cellIsHeader = false
        }

        fun finishRow() {
            finishCell()
            if (cells.isNotEmpty() && rows.size < MAX_TABLE_ROWS) {
                rows += ArticleBlock.Table.Row(cells.toList(), rowIsHeader)
            }
            cells.clear()
            rowIsHeader = false
        }

        fun finishCaption() {
            if (!inCaption) return
            captionParagraph.toAnnotatedString()?.let { caption = it }
            captionParagraph = Paragraph()
            inCaption = false
        }

        fun finish(): ArticleBlock.Table? {
            finishCaption()
            finishRow()
            return if (rows.isEmpty()) null else ArticleBlock.Table(caption, rows)
        }
    }
}
