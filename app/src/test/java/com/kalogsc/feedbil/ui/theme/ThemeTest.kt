package com.kalogsc.feedbil.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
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
    fun themeSuppliesTheSharedColorScheme() {
        var supplied: ColorScheme? = null
        composeTestRule.setContent {
            FeedbilTheme {
                val scheme = MaterialTheme.colorScheme
                SideEffect { supplied = scheme }
            }
        }

        composeTestRule.runOnIdle { assertEquals(FeedbilColorScheme, supplied) }
    }

    @Test
    fun containerRolesMatchThePrimaryRolesAndStayGreen() {
        val container = FeedbilColorScheme.primaryContainer
        val onContainer = FeedbilColorScheme.onPrimaryContainer

        // The FAB and arrow use container roles; filled buttons use primary.
        assertEquals(FeedbilColorScheme.primary, container)
        assertEquals(FeedbilColorScheme.onPrimary, onContainer)
        assertEquals(OledPrimaryContainer, container)
        assertEquals(OledOnPrimaryContainer, onContainer)
        // A future shade may change, but these roles must stay in the green family.
        assertTrue(container.green > container.red && container.green > container.blue)
        assertTrue(onContainer.green > onContainer.red && onContainer.green > onContainer.blue)

        assertEquals(OledSecondaryContainer, FeedbilColorScheme.secondaryContainer)
        assertEquals(OledTertiaryContainer, FeedbilColorScheme.tertiaryContainer)
        assertEquals(OledSurfaceContainer, FeedbilColorScheme.surfaceContainer)
        assertEquals(OledSurfaceContainerHigh, FeedbilColorScheme.surfaceContainerHigh)
    }
}
