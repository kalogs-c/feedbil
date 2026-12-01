package com.kalogsc.feedbil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HttpUrlValidatorTest {

    @Test
    fun `accepts absolute http and https urls`() {
        assertEquals("https://example.com/a?b=1", HttpUrlValidator.sanitize(" https://example.com/a?b=1 "))
        assertEquals("http://example.com", HttpUrlValidator.sanitize("http://example.com"))
        assertEquals("HTTPS://example.com", HttpUrlValidator.sanitize("HTTPS://example.com"))
    }

    @Test
    fun `rejects non http schemes and relative urls`() {
        listOf(
            "javascript:alert(1)",
            "file:///sdcard/a.jpg",
            "data:image/png;base64,abc",
            "//example.com/a.jpg",
            "/local/path",
            "https:",
            "not a url",
            "https://example.com/a b",
            "https://example.com/a\u0000b",
            "",
            null,
        ).forEach { assertNull(HttpUrlValidator.sanitize(it)) }
    }

    @Test
    fun `resolves root path relative and protocol relative urls against the base`() {
        assertEquals(
            "https://example.com:2083/wp-content/uploads/a.jpg",
            HttpUrlValidator.resolve(
                "/wp-content/uploads/a.jpg",
                "https://example.com:2083/lancamentos-de-novembro-de-2026/",
            ),
        )
        assertEquals(
            "https://example.com/posts/2026/image.jpg",
            HttpUrlValidator.resolve("image.jpg", "https://example.com/posts/2026/story"),
        )
        assertEquals(
            "https://example.com/posts/img/a.jpg",
            HttpUrlValidator.resolve("../img/a.jpg", "https://example.com/posts/2026/story"),
        )
        assertEquals(
            "https://cdn.example/a.jpg",
            HttpUrlValidator.resolve("//cdn.example/a.jpg", "https://example.com/story"),
        )
    }

    @Test
    fun `absolute urls do not require a base`() {
        assertEquals(
            "https://cdn.example/a.jpg",
            HttpUrlValidator.resolve("https://cdn.example/a.jpg", null),
        )
        assertEquals(
            "https://cdn.example/a.jpg",
            HttpUrlValidator.resolve("https://cdn.example/a.jpg", "not a url"),
        )
    }

    @Test
    fun `relative urls require a valid absolute http base`() {
        listOf(null, "", "not a url", "/relative/base", "javascript:alert(1)")
            .forEach { base ->
                assertNull("base=$base", HttpUrlValidator.resolve("/local/path", base))
            }
    }

    @Test
    fun `resolved unsafe or malformed urls are rejected`() {
        val base = "https://example.com/posts/story"
        listOf<String?>(
            null,
            "",
            "   ",
            "javascript:alert(1)",
            "data:image/png;base64,abc",
            "file:///sdcard/a.jpg",
            "not a url",
            "image with spaces.jpg",
        ).forEach { value ->
            assertNull("value=$value", HttpUrlValidator.resolve(value, base))
            assertNull("image value=$value", HttpUrlValidator.resolveImage(value, base))
        }
    }

    @Test
    fun `image resolution rejects relative placeholders and directories`() {
        val base = "https://example.com/posts/2026/story"
        listOf("#", "#image", "?", "?image=1", ".", "..", "./", "/", "/images/")
            .forEach { value ->
                assertNull("value=$value", HttpUrlValidator.resolveImage(value, base))
            }

        assertEquals(
            "https://example.com:2083/wp-content/uploads/a.jpg",
            HttpUrlValidator.resolveImage(
                "/wp-content/uploads/a.jpg",
                "https://example.com:2083/posts/story",
            ),
        )
        assertEquals(
            "https://cdn.example/",
            HttpUrlValidator.resolveImage("https://cdn.example/", null),
        )
    }
}
