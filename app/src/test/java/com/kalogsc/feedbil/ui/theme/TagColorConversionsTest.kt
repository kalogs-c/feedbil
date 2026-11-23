package com.kalogsc.feedbil.ui.theme

import androidx.compose.ui.graphics.Color
import com.kalogsc.feedbil.domain.TAG_COLOR_PALETTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TagColorConversionsTest {

    @Test
    fun `palette colours round-trip through HSV and hex`() {
        TAG_COLOR_PALETTE.forEach { hex ->
            val color = tagColorFromHex(hex)!!
            val roundTrip = hsvColor(
                hue = color.toHsvColor().hue,
                saturation = color.toHsvColor().saturation,
                value = color.toHsvColor().value,
            )
            assertEquals(hex, color.toTagColorHex())
            assertEquals(hex, roundTrip.toTagColorHex())
        }
    }

    @Test
    fun `arbitrary colours are represented by their hex value`() {
        assertEquals("#000000", Color.Black.toTagColorHex())
        assertEquals("#FFFFFF", Color.White.toTagColorHex())
        assertEquals("#9CD3B3", tagColorFromHex("#9CD3B3")!!.toTagColorHex())
        assertEquals("#123456", tagColorFromHex("#123456")!!.toTagColorHex())
    }

    @Test
    fun `HSV extremes produce the expected colours and inputs are clamped`() {
        assertEquals("#FF0000", hsvColor(0f, 1f, 1f).toTagColorHex())
        assertEquals("#00FF00", hsvColor(120f, 1f, 1f).toTagColorHex())
        assertEquals("#0000FF", hsvColor(240f, 1f, 1f).toTagColorHex())
        assertEquals("#FFFFFF", hsvColor(0f, 0f, 1f).toTagColorHex())
        assertEquals(hsvColor(0f, 1f, 1f).toTagColorHex(), hsvColor(360f, 1f, 1f).toTagColorHex())
        assertEquals(hsvColor(120f, 1f, 1f).toTagColorHex(), hsvColor(120f, 5f, 1f).toTagColorHex())
        assertEquals("#000000", hsvColor(0f, 1f, 0f).toTagColorHex())
    }

    @Test
    fun `round-trip keeps each colour component within one step`() {
        listOf(
            hsvColor(30f, 0.5f, 0.8f),
            hsvColor(222f, 0.9f, 0.4f),
            hsvColor(310f, 0.2f, 0.65f),
        ).forEach { color ->
            val hsv = color.toHsvColor()
            val restored = hsvColor(hsv.hue, hsv.saturation, hsv.value)
            assertTrue(abs(color.red - restored.red) <= 0.01f)
            assertTrue(abs(color.green - restored.green) <= 0.01f)
            assertTrue(abs(color.blue - restored.blue) <= 0.01f)
        }
    }
}
