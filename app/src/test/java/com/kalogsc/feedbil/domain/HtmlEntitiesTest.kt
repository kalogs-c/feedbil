package com.kalogsc.feedbil.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlEntitiesTest {

    @Test
    fun `named entities are decoded for articles and chapter titles alike`() {
        val encoded = "&amp; &lt; &gt; &quot; &apos; &hellip; &ndash; &mdash; " +
            "&eacute; &Aacute; &copy;"

        assertEquals("& < > \" ' … – — é Á ©", HtmlEntities.decode(encoded))
    }

    @Test
    fun `decimal and hexadecimal character references are decoded`() {
        assertEquals("' 😀 —", HtmlEntities.decode("&#39; &#x1F600; &#x2014;"))
    }

    @Test
    fun `uppercase names fall back to the lowercase mapping`() {
        assertEquals("& á …", HtmlEntities.decode("&AMP; &AACUTE; &HELLIP;"))
    }

    @Test
    fun `numeric references at the length limit are decoded`() {
        assertEquals("A", HtmlEntities.decode("&#0000000065;"))
    }

    @Test
    fun `non-breaking spaces are preserved as non-breaking`() {
        assertEquals("a\u00A0b", HtmlEntities.decode("a&nbsp;b"))
    }

    @Test
    fun `unknown oversized and invalid references stay literal`() {
        val encoded = "&unknown; &#xD800; &#1114112; &abcdefghijkl;"

        assertEquals(encoded, HtmlEntities.decode(encoded))
    }

    @Test
    fun `null becomes empty and plain text is unchanged`() {
        assertEquals("", HtmlEntities.decode(null))
        assertEquals("plain text", HtmlEntities.decode("plain text"))
    }

    @Test
    fun `an unterminated ampersand is kept`() {
        assertEquals("A & B", HtmlEntities.decode("A & B"))
    }
}
