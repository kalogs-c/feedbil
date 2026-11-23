package com.kalogsc.feedbil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArticleIdentityTest {

    @Test
    fun `guid wins over link`() {
        assertEquals("g:guid-1", ArticleIdentity.of(" guid-1 ", "https://example.com/post"))
    }

    @Test
    fun `link is the fallback when the guid is missing or blank`() {
        val link = "https://example.com/post"

        assertEquals("l:$link", ArticleIdentity.of(null, "  $link  "))
        assertEquals("l:$link", ArticleIdentity.of("   ", link))
    }

    @Test
    fun `a guid and a link with the same text have different keys`() {
        assertEquals("g:post-1", ArticleIdentity.of("post-1", null))
        assertEquals("l:post-1", ArticleIdentity.of(null, "post-1"))
    }

    @Test
    fun `an entry with neither guid nor link has no identity`() {
        assertNull(ArticleIdentity.of(null, null))
        assertNull(ArticleIdentity.of("   ", "  "))
    }
}
