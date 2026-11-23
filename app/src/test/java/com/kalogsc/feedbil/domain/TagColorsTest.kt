package com.kalogsc.feedbil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagColorsTest {

    @Test
    fun `palette colours are unique valid six-digit hex codes`() {
        assertTrue(TAG_COLOR_PALETTE.isNotEmpty())
        assertEquals(TAG_COLOR_PALETTE.size, TAG_COLOR_PALETTE.toSet().size)
        assertTrue(TAG_COLOR_PALETTE.all { Regex("#[0-9A-Fa-f]{6}").matches(it) })
    }
}
