package com.kalogsc.feedbil.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * The single source of truth for app colors. Every role used by the app's
 * components is set explicitly, so none falls back to Material 3's defaults.
 * The unused `*Fixed` roles still use library values.
 *
 * Vantage keeps the base OLED-black, removes colored surface tinting, and
 * keeps the original mint primary signal after device review.
 */
val FeedbilColorScheme = darkColorScheme(
    primary = OledPrimary,
    onPrimary = OledOnPrimary,
    primaryContainer = OledPrimaryContainer,
    onPrimaryContainer = OledOnPrimaryContainer,
    secondary = OledSecondary,
    onSecondary = OledOnSecondary,
    secondaryContainer = OledSecondaryContainer,
    onSecondaryContainer = OledOnSecondaryContainer,
    tertiary = OledTertiary,
    onTertiary = OledOnTertiary,
    tertiaryContainer = OledTertiaryContainer,
    onTertiaryContainer = OledOnTertiaryContainer,
    error = OledError,
    onError = OledOnError,
    errorContainer = OledErrorContainer,
    onErrorContainer = OledOnErrorContainer,
    background = OledBackground,
    onBackground = OledOnBackground,
    surface = OledSurface,
    onSurface = OledOnSurface,
    surfaceVariant = OledSurfaceVariant,
    onSurfaceVariant = OledOnSurfaceVariant,
    surfaceDim = OledSurfaceDim,
    surfaceBright = OledSurfaceBright,
    surfaceContainerLowest = OledSurfaceContainerLowest,
    surfaceContainerLow = OledSurfaceContainerLow,
    surfaceContainer = OledSurfaceContainer,
    surfaceContainerHigh = OledSurfaceContainerHigh,
    surfaceContainerHighest = OledSurfaceContainerHighest,
    surfaceTint = OledSurfaceTint,
    inversePrimary = OledInversePrimary,
    inverseSurface = OledInverseSurface,
    inverseOnSurface = OledInverseOnSurface,
    outline = OledOutline,
    outlineVariant = OledOutlineVariant,
    scrim = OledScrim,
)

@Composable
fun FeedbilTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FeedbilColorScheme,
        typography = Typography,
        shapes = FeedbilShapes,
        content = content
    )
}
