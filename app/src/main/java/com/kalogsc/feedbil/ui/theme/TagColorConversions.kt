package com.kalogsc.feedbil.ui.theme

import androidx.compose.ui.graphics.Color
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Hue in degrees (0..360) and saturation/value as fractions (0..1). */
data class HsvColor(
    val hue: Float,
    val saturation: Float,
    val value: Float,
)

/** Builds an sRGB colour from HSV sliders. All inputs are clamped. */
fun hsvColor(hue: Float, saturation: Float, value: Float): Color {
    val h = hue.coerceIn(0f, 360f)
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val chroma = v * s
    val second = chroma * (1f - abs((h / 60f) % 2f - 1f))
    val match = v - chroma
    val (red, green, blue) = when {
        h < 60f -> Triple(chroma, second, 0f)
        h < 120f -> Triple(second, chroma, 0f)
        h < 180f -> Triple(0f, chroma, second)
        h < 240f -> Triple(0f, second, chroma)
        h < 300f -> Triple(second, 0f, chroma)
        else -> Triple(chroma, 0f, second)
    }
    return Color(red + match, green + match, blue + match)
}

fun Color.toHsvColor(): HsvColor {
    val largest = max(red, max(green, blue))
    val smallest = min(red, min(green, blue))
    val delta = largest - smallest
    val hue = when {
        delta == 0f -> 0f
        largest == red -> (60f * (((green - blue) / delta) % 6f)).let {
            if (it < 0f) it + 360f else it
        }
        largest == green -> 60f * ((blue - red) / delta + 2f)
        else -> 60f * ((red - green) / delta + 4f)
    }
    return HsvColor(
        hue = hue,
        saturation = if (largest == 0f) 0f else delta / largest,
        value = largest,
    )
}

/** Storage format for a user-chosen tag colour. */
fun Color.toTagColorHex(): String = String.format(
    Locale.US,
    "#%02X%02X%02X",
    (red * 255f).roundToInt().coerceIn(0, 255),
    (green * 255f).roundToInt().coerceIn(0, 255),
    (blue * 255f).roundToInt().coerceIn(0, 255),
)
