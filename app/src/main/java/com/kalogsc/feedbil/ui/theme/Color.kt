package com.kalogsc.feedbil.ui.theme

import androidx.compose.ui.graphics.Color

// OLED-friendly dark palette: true-black background/surface with muted,
// low-saturation accents to minimize unnecessary bright pixels.
val OledBackground = Color(0xFF000000)
val OledSurface = Color(0xFF000000)
val OledSurfaceVariant = Color(0xFF191B1F)

val OledPrimary = Color(0xFF9CD3B3)
val OledOnPrimary = Color(0xFF073822)
// Container roles share the primary tone so FABs and filled buttons match.
val OledPrimaryContainer = OledPrimary
val OledOnPrimaryContainer = OledOnPrimary

val OledSecondary = Color(0xFFB8CCB9)
val OledOnSecondary = Color(0xFF233428)
val OledSecondaryContainer = Color(0xFF33483A)
val OledOnSecondaryContainer = Color(0xFFD4E7D5)

val OledTertiary = Color(0xFFE9C36B)
val OledOnTertiary = Color(0xFF3E3000)
val OledTertiaryContainer = Color(0xFF5A470F)
val OledOnTertiaryContainer = Color(0xFFF5DFA5)

val OledError = Color(0xFFFFB4AB)
val OledOnError = Color(0xFF690005)
val OledErrorContainer = Color(0xFF93000A)
val OledOnErrorContainer = Color(0xFFFFDAD6)

val OledOnBackground = Color(0xFFE3E2E6)
val OledOnSurface = Color(0xFFE3E2E6)
val OledOnSurfaceVariant = Color(0xFFC7C7CC)
val OledOutline = Color(0xFF8E9199)
val OledOutlineVariant = Color(0xFF5A5E66)

// Tonal steps of the dark surface palette, used by dialogs and menus. They keep
// those components OLED-friendly instead of taking Material 3's neutral grays.
val OledSurfaceDim = Color(0xFF000000)
val OledSurfaceBright = Color(0xFF23262B)
val OledSurfaceContainerLowest = Color(0xFF000000)
val OledSurfaceContainerLow = Color(0xFF101215)
val OledSurfaceContainer = OledSurfaceVariant
val OledSurfaceContainerHigh = Color(0xFF22252A)
val OledSurfaceContainerHighest = Color(0xFF2B2F35)

// These roles reuse colors already in the palette: snackbars invert the dark
// surfaces, elevated surfaces carry the accent tint, and the scrim stays black.
val OledInversePrimary = OledOnPrimary
val OledInverseSurface = OledOnSurface
val OledInverseOnSurface = OledSurfaceVariant
val OledSurfaceTint = OledPrimary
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
