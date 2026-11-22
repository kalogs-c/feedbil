package com.kalogsc.feedbil.ui.theme

import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toArgb
import com.kalogsc.feedbil.domain.TAG_COLOR_PALETTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColorTest {

    @Test
    fun `every palette colour parses to the expected sRGB colour`() {
        TAG_COLOR_PALETTE.forEach { hex ->
            val expectedArgb = ("FF" + hex.removePrefix("#")).toUInt(16).toInt()

            val parsed = tagColorFromHex(hex)!!

            // Reading the colour space first reproduces the old crash path:
            // a corrupted 6-bit index threw before any pixel was drawn.
            assertEquals(ColorSpaces.Srgb, parsed.colorSpace)
            assertEquals(expectedArgb, parsed.toArgb())
        }
    }

    @Test
    fun `malformed tag colours are rejected`() {
        assertNull(tagColorFromHex("#12345"))
        assertNull(tagColorFromHex("#GGGGGG"))
        assertNull(tagColorFromHex("11223344"))
    }
}
