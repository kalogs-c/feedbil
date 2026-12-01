package com.kalogsc.feedbil.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Guards against colored components falling back to Material 3's defaults. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ThemeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun themeSuppliesTheSharedColorSchemeAndShapes() {
        var suppliedScheme: ColorScheme? = null
        var suppliedShapes: Shapes? = null
        composeTestRule.setContent {
            FeedbilTheme {
                val scheme = MaterialTheme.colorScheme
                val shapes = MaterialTheme.shapes
                SideEffect {
                    suppliedScheme = scheme
                    suppliedShapes = shapes
                }
            }
        }

        composeTestRule.runOnIdle {
            assertEquals(FeedbilColorScheme, suppliedScheme)
            assertEquals(FeedbilShapes, suppliedShapes)
        }
    }

    @Test
    fun containerRolesMatchTheOriginalMintPrimaryRoles() {
        val container = FeedbilColorScheme.primaryContainer
        val onContainer = FeedbilColorScheme.onPrimaryContainer

        // The FAB and arrow use container roles; filled buttons use primary.
        assertEquals(Color(0xFF9CD3B3), FeedbilColorScheme.primary)
        assertEquals(Color(0xFF073822), FeedbilColorScheme.onPrimary)
        assertEquals(FeedbilColorScheme.primary, container)
        assertEquals(FeedbilColorScheme.onPrimary, onContainer)
        assertEquals(OledPrimaryContainer, container)
        assertEquals(OledOnPrimaryContainer, onContainer)
        // The single signal stays in the mint/green family.
        assertTrue(container.green > container.red && container.green > container.blue)
        assertTrue(onContainer.green > onContainer.red && onContainer.green > onContainer.blue)

        assertEquals(OledSecondaryContainer, FeedbilColorScheme.secondaryContainer)
        assertEquals(OledTertiaryContainer, FeedbilColorScheme.tertiaryContainer)
        assertEquals(OledSurfaceContainer, FeedbilColorScheme.surfaceContainer)
        assertEquals(OledSurfaceContainerHigh, FeedbilColorScheme.surfaceContainerHigh)
    }

    @Test
    fun trueBlackRemainsTheOledBaseAndSurfacesStayFlat() {
        assertEquals(Color.Black, FeedbilColorScheme.background)
        assertEquals(Color.Black, FeedbilColorScheme.surface)
        assertEquals(Color.Black, FeedbilColorScheme.surfaceDim)
        assertEquals(Color.Black, FeedbilColorScheme.surfaceContainerLowest)
        assertEquals(Color.Transparent, FeedbilColorScheme.surfaceTint)
    }

    @Test
    fun textAndControlRolesKeepAccessibleContrast() {
        assertContrast(FeedbilColorScheme.onBackground, FeedbilColorScheme.background, 4.5)
        assertContrast(FeedbilColorScheme.onSurface, FeedbilColorScheme.surface, 4.5)
        assertContrast(
            FeedbilColorScheme.onSurfaceVariant,
            FeedbilColorScheme.surfaceVariant,
            4.5,
        )
        assertContrast(FeedbilColorScheme.onPrimary, FeedbilColorScheme.primary, 4.5)
        assertContrast(
            FeedbilColorScheme.onPrimaryContainer,
            FeedbilColorScheme.primaryContainer,
            4.5,
        )
        assertContrast(FeedbilColorScheme.onSecondary, FeedbilColorScheme.secondary, 4.5)
        assertContrast(
            FeedbilColorScheme.onSecondaryContainer,
            FeedbilColorScheme.secondaryContainer,
            4.5,
        )
        assertContrast(FeedbilColorScheme.onTertiary, FeedbilColorScheme.tertiary, 4.5)
        assertContrast(
            FeedbilColorScheme.onTertiaryContainer,
            FeedbilColorScheme.tertiaryContainer,
            4.5,
        )
        assertContrast(FeedbilColorScheme.onError, FeedbilColorScheme.error, 4.5)
        assertContrast(
            FeedbilColorScheme.onErrorContainer,
            FeedbilColorScheme.errorContainer,
            4.5,
        )
        assertContrast(
            FeedbilColorScheme.inverseOnSurface,
            FeedbilColorScheme.inverseSurface,
            4.5,
        )
        // Interactive boundaries need 3:1 against the adjacent surface.
        assertContrast(FeedbilColorScheme.outline, FeedbilColorScheme.background, 3.0)
    }

    @Test
    fun typographyUsesGeologicaForDisplayAndReading() {
        val styles = listOf(
            Typography.displayLarge,
            Typography.headlineLarge,
            Typography.headlineSmall,
            Typography.titleMedium,
            Typography.bodyLarge,
            Typography.bodyMedium,
            Typography.bodySmall,
            Typography.labelLarge,
        )

        styles.forEach { style ->
            assertNotEquals(FontFamily.Default, style.fontFamily)
        }
        assertEquals(FontWeight.Light, Typography.headlineSmall.fontWeight)
        assertEquals(FontWeight.Normal, Typography.bodyLarge.fontWeight)
    }

    private fun assertContrast(foreground: Color, background: Color, minimum: Double) {
        val lighter = maxOf(foreground.luminance(), background.luminance())
        val darker = minOf(foreground.luminance(), background.luminance())
        val contrast = (lighter + 0.05) / (darker + 0.05)

        assertTrue(
            "Expected at least $minimum:1 contrast, was ${"%.2f".format(contrast)}:1",
            contrast >= minimum,
        )
    }
}
