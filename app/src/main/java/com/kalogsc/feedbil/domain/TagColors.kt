package com.kalogsc.feedbil.domain

/**
 * Fixed colours assigned to new tags. True black is excluded because it is
 * invisible on the OLED background, and the primary mint is excluded because
 * it signals a selected chip. New tags start here; the edit page can set any
 * colour.
 */
val TAG_COLOR_PALETTE: List<String> = listOf(
    "#EF767A", // coral
    "#FFB74D", // orange
    "#F7D154", // yellow
    "#4DD0E1", // cyan
    "#64B5F6", // blue
    "#9575CD", // purple
    "#F06292", // pink
    "#A1887F", // brown
)

/** Stored tag colours are always six hex digits with a leading `#`. */
private val COLOR_HEX = Regex("#[0-9A-Fa-f]{6}")

fun isValidTagColorHex(hex: String): Boolean = COLOR_HEX.matches(hex)
