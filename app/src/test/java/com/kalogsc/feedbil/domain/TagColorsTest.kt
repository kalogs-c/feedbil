package com.kalogsc.feedbil.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagColorsTest {

    @Test
    fun `palette colours are valid and arbitrary six-digit colours are accepted`() {
        assertTrue(TAG_COLOR_PALETTE.all { isValidTagColorHex(it) })
        assertTrue(isValidTagColorHex("#000000"))
        assertTrue(isValidTagColorHex("#9CD3B3"))
        assertTrue(isValidTagColorHex("#abcdef"))
    }

    @Test
    fun `malformed colours are rejected`() {
        listOf("", "#FFF", "123456", "#12345G", "#1234567", "# 23456").forEach {
            assertFalse(isValidTagColorHex(it))
        }
    }
}
