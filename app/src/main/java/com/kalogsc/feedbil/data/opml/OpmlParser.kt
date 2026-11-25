package com.kalogsc.feedbil.data.opml

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.StringReader

/**
 * Reads the small OPML subset Feedbil needs: nested `outline` elements with an
 * `xmlUrl`, using `title` or `text` as the suggested name and `category` as the
 * suggested tags. Folders are flattened.
 *
 * The input is untrusted: a DOCTYPE (and therefore entity declarations) is
 * rejected before parsing, and oversized documents are refused outright.
 */
object OpmlParser {

    fun parse(xml: String): OpmlParseResult {
        if (xml.length > MAX_CHARS || DOCTYPE.containsMatchIn(xml)) {
            return OpmlParseResult.InvalidDocument
        }
        return try {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(xml))

            var event = parser.next()
            while (event != XmlPullParser.START_TAG && event != XmlPullParser.END_DOCUMENT) {
                event = parser.next()
            }
            if (event != XmlPullParser.START_TAG || parser.name != ROOT_TAG) {
                return OpmlParseResult.InvalidDocument
            }

            val outlines = mutableListOf<OpmlOutline>()
            var rootClosed = false
            while (true) {
                event = parser.next()
                when (event) {
                    XmlPullParser.END_DOCUMENT -> break
                    XmlPullParser.START_TAG -> {
                        if (parser.name == OUTLINE_TAG) {
                            val url = parser.attributeValue(URL_ATTRIBUTE)?.trim()
                            if (!url.isNullOrEmpty()) {
                                val name = listOf(TITLE_ATTRIBUTE, TEXT_ATTRIBUTE)
                                    .firstNotNullOfOrNull { attribute ->
                                        parser.attributeValue(attribute)?.trim()?.takeIf { it.isNotEmpty() }
                                    }
                                val categories = parser.attributeValue(CATEGORY_ATTRIBUTE)
                                outlines += OpmlOutline(
                                    name = name,
                                    url = url,
                                    categories = categories?.takeIf { it.isNotBlank() },
                                )
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> if (parser.name == ROOT_TAG) rootClosed = true
                }
            }
            // Android's pull parser accepts an unclosed root at EOF; reject it ourselves.
            if (!rootClosed) OpmlParseResult.InvalidDocument else OpmlParseResult.Success(outlines)
        } catch (_: XmlPullParserException) {
            OpmlParseResult.InvalidDocument
        } catch (_: IOException) {
            OpmlParseResult.InvalidDocument
        }
    }

    private fun XmlPullParser.attributeValue(name: String): String? = getAttributeValue(null, name)

    private const val ROOT_TAG = "opml"
    private const val OUTLINE_TAG = "outline"
    private const val URL_ATTRIBUTE = "xmlUrl"
    private const val TITLE_ATTRIBUTE = "title"
    private const val TEXT_ATTRIBUTE = "text"
    private const val CATEGORY_ATTRIBUTE = "category"
    // Mirrors DocumentTextStore's byte cap for callers that parse text directly.
    private const val MAX_CHARS = 2 * 1024 * 1024
    private val DOCTYPE = Regex("""<!DOCTYPE""", RegexOption.IGNORE_CASE)
}
