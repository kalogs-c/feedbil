package com.kalogsc.feedbil.domain

/**
 * Fixed colours assigned to new tags. True black is excluded because it is
 * invisible on the OLED background, and the primary mint is excluded because
 * it signals a selected chip. Tags keep the colour they get here for their
 * whole lifetime; the edit page cannot change it.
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
