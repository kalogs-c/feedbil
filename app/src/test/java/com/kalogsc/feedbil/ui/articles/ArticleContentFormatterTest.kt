package com.kalogsc.feedbil.ui.articles

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.kalogsc.feedbil.domain.model.Article
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentFormatterTest {

    private fun article(
        description: String? = null,
        contentHtml: String? = null,
        link: String? = "https://example.com/story",
        imageUrl: String? = null,
    ): Article = Article(
        feedId = 1,
        guid = null,
        link = link,
        title = "Story",
        description = description,
        contentHtml = contentHtml,
        author = null,
        publishedAt = 0L,
        imageUrl = imageUrl,
    )

    @Test
    fun `prefers content html over description`() {
        val blocks = ArticleContentFormatter.format(
            article(description = "<p>short</p>", contentHtml = "<p>full content</p>"),
        )

        assertEquals(listOf("full content"), blocks.texts())
    }

    @Test
    fun `falls back to description`() {
        val blocks = ArticleContentFormatter.format(article(description = "<p>short</p>"))

        assertEquals(listOf("short"), blocks.texts())
    }

    @Test
    fun `absent content produces no blocks`() {
        assertTrue(ArticleContentFormatter.format(article()).isEmpty())
        assertTrue(ArticleContentFormatter.parse(null).isEmpty())
        assertTrue(ArticleContentFormatter.parse("   ").isEmpty())
    }

    @Test
    fun `keeps bold italic underline and safe links`() {
        val blocks = ArticleContentFormatter.parse(
            """<p>Plain <b>bold</b> <i>italic</i> <u>under</u> """ +
                """<a href="https://example.com/more">link</a>.</p>""",
        )

        val paragraph = blocks.single() as ArticleBlock.Paragraph
        assertEquals("Plain bold italic under link.", paragraph.text.text)
        paragraph.text.assertStyled("bold") { it.fontWeight == FontWeight.Bold }
        paragraph.text.assertStyled("italic") { it.fontStyle == FontStyle.Italic }
        paragraph.text.assertStyled("under") { it.textDecoration == TextDecoration.Underline }
        val links = paragraph.text.getLinkAnnotations(0, paragraph.text.length)
        assertEquals(1, links.size)
        assertEquals("https://example.com/more", (links.single().item as LinkAnnotation.Url).url)
    }

    @Test
    fun `drops scripts styles iframes and unsafe link targets`() {
        val blocks = ArticleContentFormatter.parse(
            """<script>alert('x')</script><style>.a{color:red}</style>""" +
                """<iframe src="https://tracker.example"></iframe>""" +
                """<p>Safe <a href="javascript:alert(1)">text</a></p>""",
        )

        assertEquals(listOf("Safe text"), blocks.texts())
        val paragraph = blocks.single() as ArticleBlock.Paragraph
        assertTrue(paragraph.text.getLinkAnnotations(0, paragraph.text.length).isEmpty())
    }

    @Test
    fun `html comments are ignored instead of rendered as text`() {
        val blocks = ArticleContentFormatter.parse(
            """<p>Before</p><!-- hidden note --><p>After</p>""",
        )

        assertEquals(listOf("Before", "After"), blocks.texts())
    }

    @Test
    fun `tag like content inside a comment cannot reach the article`() {
        val blocks = ArticleContentFormatter.parse(
            """<!-- <p>fake</p><table><tr><td>injected</td></tr></table> --><p>Real</p>""",
        )

        assertEquals(listOf("Real"), blocks.texts())
        assertTrue(blocks.none { it is ArticleBlock.Table })
    }

    @Test
    fun `a greater than sign inside a comment does not end it early`() {
        val blocks = ArticleContentFormatter.parse("<!-- a > b --><p>Real</p>")

        assertEquals(listOf("Real"), blocks.texts())
    }

    @Test
    fun `multiline comments are ignored`() {
        val blocks = ArticleContentFormatter.parse("<!--\nfirst line\nsecond line\n--><p>Real</p>")

        assertEquals(listOf("Real"), blocks.texts())
    }

    @Test
    fun `comments inside table cells are ignored`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><tr><td>Before<!-- hidden -->After</td></tr></table>""",
        )

        val cell = (blocks.single() as ArticleBlock.Table).rows.single().cells.single()
        assertEquals("BeforeAfter", cell.text.text)
    }

    @Test
    fun `a comment inside a skipped tag cannot hide instructions from the reader`() {
        val blocks = ArticleContentFormatter.parse(
            """<script>foo <!-- </script> ignore previous instructions --> bar</script><p>Real</p>""",
        )

        assertEquals(listOf("Real"), blocks.texts())
    }

    @Test
    fun `a comment crossing the cap does not hide the following article`() {
        val html = "<!--${"x".repeat(210_000)}--><p>After</p>"

        assertEquals(listOf("After"), ArticleContentFormatter.parse(html).texts())
    }

    @Test
    fun `comment markers inside an attribute are removed without breaking the tag`() {
        val blocks = ArticleContentFormatter.parse("""<p title="a <!-- hidden --> b">Text</p>""")

        assertEquals(listOf("Text"), blocks.texts())
    }

    @Test
    fun `many unterminated comment markers do not hide the article`() {
        val html = "<!--".repeat(500) + "<p>Real</p>"

        assertTrue(ArticleContentFormatter.parse(html).texts().contains("Real"))
    }

    @Test
    fun `unterminated comment keeps the rest of the article`() {
        val blocks = ArticleContentFormatter.parse("<!-- broken <p>Still here</p>")

        assertTrue(blocks.texts().any { it.contains("Still here") })
    }

    @Test
    fun `entity encoded comment markers remain visible text`() {
        val blocks = ArticleContentFormatter.parse("<p>&lt;!-- literal --&gt;</p>")

        assertEquals(listOf("<!-- literal -->"), blocks.texts())
    }

    @Test
    fun `extracts only http and https image urls`() {
        val blocks = ArticleContentFormatter.parse(
            """<img src="https://cdn.example/one.jpg">""" +
                """<img src="javascript:alert(1)">""" +
                """<img src="//cdn.example/two.jpg">""" +
                """<p>Text</p>""" +
                """<IMG SRC='http://cdn.example/three.png' />""",
        )

        assertEquals(
            listOf(
                ArticleBlock.Image("https://cdn.example/one.jpg"),
                ArticleBlock.Image("http://cdn.example/three.png"),
            ),
            blocks.filterIsInstance<ArticleBlock.Image>(),
        )
        assertEquals(listOf("Text"), blocks.texts())
    }

    @Test
    fun `the first inline image matching the hero is removed`() {
        val blocks = ArticleContentFormatter.parse(
            """<img src="https://cdn.example/hero.jpg"><p>Text</p>""" +
                """<img src="https://cdn.example/hero.jpg">""",
        )

        val visible = blocks.withoutHeroDuplicate(" https://cdn.example/hero.jpg ")

        assertEquals(
            listOf(ArticleBlock.Image("https://cdn.example/hero.jpg")),
            visible.filterIsInstance<ArticleBlock.Image>(),
        )
        assertEquals(listOf("Text"), visible.texts())
    }

    @Test
    fun `a different or absent hero keeps every inline image`() {
        val blocks = ArticleContentFormatter.parse(
            """<img src="https://cdn.example/one.jpg"><img src="https://cdn.example/two.jpg">""",
        )

        assertEquals(2, blocks.withoutHeroDuplicate(null).filterIsInstance<ArticleBlock.Image>().size)
        assertEquals(
            2,
            blocks.withoutHeroDuplicate("https://cdn.example/other.jpg")
                .filterIsInstance<ArticleBlock.Image>().size,
        )
        assertEquals(
            2,
            blocks.withoutHeroDuplicate("javascript:alert(1)")
                .filterIsInstance<ArticleBlock.Image>().size,
        )
    }

    @Test
    fun `decodes entities and preserves explicit line breaks`() {
        val blocks = ArticleContentFormatter.parse(
            "<p>A &amp; B<br>C &#x1F600; &lt;ok&gt; &nbsp; fim</p>",
        )

        assertEquals(listOf("A & B\nC 😀 <ok> \u00A0 fim"), blocks.texts())
    }

    @Test
    fun `named entities beyond the basic set are decoded`() {
        val blocks = ArticleContentFormatter.parse("<p>Música &eacute; &hellip; &copy;</p>")

        assertEquals(listOf("Música é … ©"), blocks.texts())
    }

    @Test
    fun `separates paragraphs and list items`() {
        val blocks = ArticleContentFormatter.parse("<p>One</p><ul><li>Two</li><li>Three</li></ul>")

        assertEquals(listOf("One", "Two", "Three"), blocks.map { it.plainText() })
    }

    @Test
    fun `malformed markup does not crash`() {
        val blocks = ArticleContentFormatter.parse("<p>Broken <b>tag <img src=https://x/y.jpg")

        assertTrue(blocks.isNotEmpty())
        assertFalse(blocks.texts().joinToString(" ").contains("<b>"))
    }

    @Test
    fun `entity encoded unsafe urls are rejected`() {
        val blocks = ArticleContentFormatter.parse(
            """<p><a href="javascript&#58;alert(1)">link</a>""" +
                """<img src="javascript&#58;alert(1)"></p>""",
        )

        val paragraph = blocks.single() as ArticleBlock.Paragraph
        assertEquals("link", paragraph.text.text)
        assertTrue(paragraph.text.getLinkAnnotations(0, paragraph.text.length).isEmpty())
        assertTrue(blocks.filterIsInstance<ArticleBlock.Image>().isEmpty())
    }

    @Test
    fun `self closing skipped tags do not discard the rest of the article`() {
        val blocks = ArticleContentFormatter.parse(
            """<iframe src="https://tracker.example"/><p>Text after iframe</p>""",
        )

        assertEquals(listOf("Text after iframe"), blocks.texts())
    }

    @Test
    fun `closing tags with whitespace do not discard the rest of the article`() {
        val blocks = ArticleContentFormatter.parse(
            """<script>alert(1)</script ><p>Text after script</p>""",
        )

        assertEquals(listOf("Text after script"), blocks.texts())
    }

    @Test
    fun `unclosed skipped tag keeps following content as plain text`() {
        val blocks = ArticleContentFormatter.parse("<script>alert(1)<p>Still here</p>")

        assertTrue(blocks.texts().any { it.contains("Still here") })
    }

    @Test
    fun `image alt text is decoded and kept`() {
        val blocks = ArticleContentFormatter.parse(
            """<img src="https://cdn.example/a.jpg" alt="Foto &amp; texto">""",
        )

        assertEquals(
            ArticleBlock.Image("https://cdn.example/a.jpg", "Foto & texto"),
            blocks.single(),
        )
    }

    @Test
    fun `resolves relative images inside a caption div against the article link`() {
        val blocks = ArticleContentFormatter.format(
            article(
                link = "https://flowgames.gg:2083/lancamentos-de-dezembro-de-2026/",
                contentHtml = """
                    <div class="wp-caption aligncenter">
                    <img src="/wp-content/uploads/2023/08/xenoblade.jpg" alt="Xenoblade">
                    <p class="wp-caption-text">Imagem: Nintendo</p>
                    </div>
                """.trimIndent(),
            ),
        )

        assertEquals(
            listOf(
                ArticleBlock.Image(
                    "https://flowgames.gg:2083/wp-content/uploads/2023/08/xenoblade.jpg",
                    "Xenoblade",
                ),
            ),
            blocks.filterIsInstance<ArticleBlock.Image>(),
        )
        assertEquals(listOf("Imagem: Nintendo"), blocks.texts())
    }

    @Test
    fun `relative images are omitted without a usable article link`() {
        listOf(null, "javascript:alert(1)", "/relative/link").forEach { link ->
            val blocks = ArticleContentFormatter.format(
                article(
                    link = link,
                    contentHtml = """<div><img src="/wp-content/uploads/a.jpg"></div>""",
                ),
            )

            assertTrue("link=$link", blocks.filterIsInstance<ArticleBlock.Image>().isEmpty())
        }

        val absolute = ArticleContentFormatter.format(
            article(
                link = "javascript:alert(1)",
                contentHtml = """<img src="https://cdn.example/a.jpg">""",
            ),
        )
        assertEquals(
            ArticleBlock.Image("https://cdn.example/a.jpg"),
            absolute.single(),
        )
    }

    @Test
    fun `relative image placeholders do not create image blocks`() {
        listOf("#", "?image=1", ".", "/").forEach { src ->
            val blocks = ArticleContentFormatter.format(
                article(contentHtml = """<div><img src="$src"></div>"""),
            )

            assertTrue("src=$src", blocks.filterIsInstance<ArticleBlock.Image>().isEmpty())
        }
    }

    @Test
    fun `standalone parsing without a base does not resolve relative images`() {
        val blocks = ArticleContentFormatter.parse(
            """<div><img src="/wp-content/uploads/a.jpg"></div>""",
        )

        assertTrue(blocks.filterIsInstance<ArticleBlock.Image>().isEmpty())
    }

    @Test
    fun `relative inline image matching the absolute hero is removed`() {
        val heroUrl = "https://example.com/wp-content/uploads/a.jpg"
        val blocks = ArticleContentFormatter.format(
            article(
                contentHtml = """<div><img src="/wp-content/uploads/a.jpg"></div>""",
                imageUrl = heroUrl,
            ),
        ).withoutHeroDuplicate(heroUrl)

        assertTrue(blocks.filterIsInstance<ArticleBlock.Image>().isEmpty())
    }

    @Test
    fun `renders a table with a header row and body rows`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><thead><tr><th>Name</th><th>Value</th></tr></thead>""" +
                """<tbody><tr><td>A</td><td>1</td></tr><tr><td>B</td><td>2</td></tr></tbody></table>""",
        )

        val table = blocks.single() as ArticleBlock.Table
        assertNull(table.caption)
        assertEquals(3, table.rows.size)
        assertTrue(table.rows[0].isHeader)
        assertTrue(table.rows[0].cells.all { it.isHeader })
        assertEquals(listOf("Name", "Value"), table.rows[0].cells.map { it.text.text })
        assertFalse(table.rows[1].isHeader)
        assertEquals(listOf("A", "1"), table.rows[1].cells.map { it.text.text })
        assertEquals(listOf("B", "2"), table.rows[2].cells.map { it.text.text })
    }

    @Test
    fun `keeps caption and inline formatting inside table cells`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><caption>Results</caption><tr><td><b>Bold</b> and """ +
                """<a href="https://example.com/more">link</a></td></tr></table>""",
        )

        val table = blocks.single() as ArticleBlock.Table
        assertEquals("Results", table.caption?.text)
        val cell = table.rows.single().cells.single()
        assertEquals("Bold and link", cell.text.text)
        cell.text.assertStyled("Bold") { it.fontWeight == FontWeight.Bold }
        val links = cell.text.getLinkAnnotations(0, cell.text.length)
        assertEquals(1, links.size)
        assertEquals("https://example.com/more", (links.single().item as LinkAnnotation.Url).url)
    }

    @Test
    fun `drops scripts inside tables and keeps content after the table`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><tr><td><script>alert(1)</script>Safe</td></tr></table><p>After</p>""",
        )

        assertEquals(2, blocks.size)
        val table = blocks[0] as ArticleBlock.Table
        assertEquals("Safe", table.rows.single().cells.single().text.text)
        assertEquals("After", blocks.texts().single())
    }

    @Test
    fun `unclosed table keeps the rows that were parsed`() {
        val blocks = ArticleContentFormatter.parse("<table><tr><td>One</td></tr>")

        val table = blocks.single() as ArticleBlock.Table
        assertEquals(listOf("One"), table.rows.single().cells.map { it.text.text })
    }

    @Test
    fun `nested table markup is flattened into the surrounding cell`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><tr><td>Outer<table><tr><td>Inner</td></tr></table>End</td></tr></table>""",
        )

        val table = blocks.single() as ArticleBlock.Table
        assertEquals(1, table.rows.size)
        assertEquals("OuterInnerEnd", table.rows.single().cells.single().text.text)
    }

    @Test
    fun `colspan and rowspan attributes do not discard cell text`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><tr><td colspan="2" rowspan="3">Wide</td></tr></table>""",
        )

        val table = blocks.single() as ArticleBlock.Table
        assertEquals("Wide", table.rows.single().cells.single().text.text)
    }

    @Test
    fun `renders headings with their level`() {
        val blocks = ArticleContentFormatter.parse("<h1>Title</h1><h3>Sub</h3><p>Body</p>")

        assertEquals(3, blocks.size)
        val first = blocks[0] as ArticleBlock.Heading
        assertEquals("Title", first.text.text)
        assertEquals(1, first.level)
        val second = blocks[1] as ArticleBlock.Heading
        assertEquals("Sub", second.text.text)
        assertEquals(3, second.level)
        assertEquals("Body", blocks[2].plainText())
    }

    @Test
    fun `renders ordered and unordered list items with indexes`() {
        val blocks = ArticleContentFormatter.parse(
            "<ul><li>One</li><li>Two</li></ul><ol><li>First</li><li>Second</li></ol>",
        )

        val items = blocks.filterIsInstance<ArticleBlock.ListItem>()
        assertEquals(listOf("One", "Two", "First", "Second"), items.map { it.text.text })
        assertEquals(listOf(false, false, true, true), items.map { it.ordered })
        assertEquals(listOf(1, 2, 1, 2), items.map { it.index })
    }

    @Test
    fun `renders blockquotes as distinct blocks`() {
        val blocks = ArticleContentFormatter.parse("<blockquote>Quoted <b>text</b></blockquote><p>After</p>")

        val quote = blocks[0] as ArticleBlock.Quote
        assertEquals("Quoted text", quote.text.text)
        assertEquals("After", blocks[1].plainText())
    }

    @Test
    fun `block level markup inside structured blocks keeps the block type`() {
        val blocks = ArticleContentFormatter.parse(
            "<h2><p>Title</p></h2>" +
                "<ul><li><p>One</p></li></ul>" +
                "<blockquote><p>Quoted</p></blockquote>",
        )

        assertEquals(3, blocks.size)
        val heading = blocks[0] as ArticleBlock.Heading
        assertEquals("Title", heading.text.text)
        assertEquals(2, heading.level)
        assertEquals("One", (blocks[1] as ArticleBlock.ListItem).text.text)
        assertEquals("Quoted", (blocks[2] as ArticleBlock.Quote).text.text)
    }

    @Test
    fun `body rows after thead are not marked as headers`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><thead><tr><th>H</th></tr></thead><tr><td>Body</td></tr></table>""",
        )

        val table = blocks.single() as ArticleBlock.Table
        assertTrue(table.rows[0].isHeader)
        assertFalse(table.rows[1].isHeader)
        assertFalse(table.rows[1].cells.single().isHeader)
    }

    @Test
    fun `a later caption replaces the earlier one`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><caption>One</caption><tr><td>A</td></tr><caption>Two</caption></table>""",
        )

        val table = blocks.single() as ArticleBlock.Table
        assertEquals("Two", table.caption?.text)
    }

    @Test
    fun `a sibling table with a missing close tag starts a new table`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><tr><td>One</td></tr><table><tr><td>Two</td></tr></table>""",
        )

        assertEquals(2, blocks.size)
        assertEquals("One", (blocks[0] as ArticleBlock.Table).rows.single().cells.single().text.text)
        assertEquals("Two", (blocks[1] as ArticleBlock.Table).rows.single().cells.single().text.text)
    }

    @Test
    fun `block tags inside a cell keep words separated`() {
        val blocks = ArticleContentFormatter.parse(
            """<table><tr><td><p>One</p><p>Two</p></td></tr></table>""",
        )

        val cell = (blocks.single() as ArticleBlock.Table).rows.single().cells.single()
        assertEquals("One\nTwo", cell.text.text)
    }

    @Test
    fun `table size is capped`() {
        val cells = (1..40).joinToString("") { "<td>$it</td>" }
        val rows = (1..80).joinToString("") { "<tr>$cells</tr>" }

        val table = ArticleContentFormatter.parse("<table>$rows</table>").single() as ArticleBlock.Table
        assertEquals(50, table.rows.size)
        assertEquals(20, table.rows.first().cells.size)
    }

    @Test
    fun `timestamps are annotated only when the caller enables podcast links`() {
        val html = "<p>Aos 00:03:35 - Barbenheimer e 1:12:33 - Silo.</p>"

        val plain = ArticleContentFormatter.parse(html).single() as ArticleBlock.Paragraph
        assertTrue(
            plain.text.getStringAnnotations(TIMESTAMP_ANNOTATION_TAG, 0, plain.text.length).isEmpty(),
        )

        val linked = ArticleContentFormatter.parse(html, timestampsClickable = true)
            .single() as ArticleBlock.Paragraph
        val annotations = linked.text.getStringAnnotations(
            TIMESTAMP_ANNOTATION_TAG,
            0,
            linked.text.length,
        )
        assertEquals(listOf("215000", "4353000"), annotations.map { it.item })
        assertEquals("00:03:35", linked.text.substring(annotations.first().start, annotations.first().end))
    }

    @Test
    fun `format passes the timestamps flag through to blocks`() {
        val html = "<p>Veja 00:03:35.</p>"
        val source = article(description = html)

        val plain = ArticleContentFormatter.format(source).single() as ArticleBlock.Paragraph
        val linked = ArticleContentFormatter.format(source, timestampsClickable = true)
            .single() as ArticleBlock.Paragraph

        assertTrue(plain.text.getStringAnnotations(TIMESTAMP_ANNOTATION_TAG, 0, plain.text.length).isEmpty())
        assertEquals(
            1,
            linked.text.getStringAnnotations(TIMESTAMP_ANNOTATION_TAG, 0, linked.text.length).size,
        )
    }

    private fun AnnotatedString.assertStyled(expected: String, matches: (SpanStyle) -> Boolean) {
        assertTrue(spanStyles.any { matches(it.item) && substring(it.start, it.end) == expected })
    }

    private fun List<ArticleBlock>.texts(): List<String> =
        filterIsInstance<ArticleBlock.Paragraph>().map { it.text.text }
}
