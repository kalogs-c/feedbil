package com.kalogsc.feedbil.ui.theme

import androidx.compose.ui.graphics.Color

// OLED-first Vantage palette with the app's original mint primary retained
// after device review. The main background and surface stay true black for
// OLED power use; the blue-black Vantage ground is reserved for grouped and
// elevated surfaces. Vantage OKLCH values are converted to sRGB, with a lighter
// steel outline so interactive boundaries reach 3:1 contrast against black.
val OledBackground = Color(0xFF000000)
val OledSurface = Color(0xFF000000)
val OledSurfaceVariant = Color(0xFF091015)

val OledPrimary = Color(0xFF9CD3B3)
val OledOnPrimary = Color(0xFF073822)
// Container roles share the primary tone so FABs and filled buttons match.
val OledPrimaryContainer = OledPrimary
val OledOnPrimaryContainer = OledOnPrimary

val OledSecondary = Color(0xFFBDC6CA)
val OledOnSecondary = Color(0xFF000000)
val OledSecondaryContainer = Color(0xFF111A1F)
val OledOnSecondaryContainer = Color(0xFFEBEFF2)

val OledTertiary = Color(0xFF86A3B3)
val OledOnTertiary = Color(0xFF000000)
val OledTertiaryContainer = Color(0xFF3B5062)
val OledOnTertiaryContainer = Color(0xFFE4F6FA)

// Error stays a semantic exception to the one-hue Vantage signal.
val OledError = Color(0xFFFFB4AB)
val OledOnError = Color(0xFF690005)
val OledErrorContainer = Color(0xFF93000A)
val OledOnErrorContainer = Color(0xFFFFDAD6)

val OledOnBackground = Color(0xFFEBEFF2)
val OledOnSurface = OledOnBackground
val OledOnSurfaceVariant = Color(0xFF89949A)
// Vantage hairline and the lighter steel boundary used by controls.
val OledOutline = Color(0xFF5A656B)
val OledOutlineVariant = Color(0xFF30393F)

// Tonal steps of the blue-black surface palette. Lowest and the main surfaces
// remain black; higher containers use Vantage paper tones instead of gray.
val OledSurfaceDim = OledBackground
val OledSurfaceBright = Color(0xFF202A31)
val OledSurfaceContainerLowest = OledBackground
val OledSurfaceContainerLow = Color(0xFF04090C)
val OledSurfaceContainer = OledSurfaceVariant
val OledSurfaceContainerHigh = Color(0xFF111A1F)
val OledSurfaceContainerHighest = Color(0xFF192329)

// Snackbars invert to steel; the surface tint stays transparent because Vantage
// surfaces are flat and must not pick up a colored Material elevation overlay.
val OledInversePrimary = OledOnPrimary
val OledInverseSurface = OledOnSurface
val OledInverseOnSurface = OledBackground
val OledSurfaceTint = Color.Transparent
val OledScrim = OledBackground

/** Parses a stored `#RRGGBB` tag colour; invalid values have no colour. */
fun tagColorFromHex(hex: String): Color? {
    val rgb = hex.removePrefix("#")
    if (rgb.length != 6) return null
    val value = rgb.toUIntOrNull(16) ?: return null
    // Color(Int) shifts ARGB into the high 32 bits; the low 6 bits are the
    // colour-space index. Passing a raw ULong here corrupts that index.
    return Color((0xFF000000u or value).toInt())
}
