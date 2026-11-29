package com.kalogsc.feedbil.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class BackgroundSyncScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `sync is off and its options are disabled`() {
        render()

        composeTestRule.onNodeWithTag("settings_background_sync_toggle").assertIsOff()
        composeTestRule.onNodeWithTag("settings_background_sync_period").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("settings_background_sync_notify_toggle").assertIsNotEnabled()
    }

    @Test
    fun `top bar toggle reports enablement`() {
        var enabled = false
        render(onEnabledChange = { enabled = it })

        composeTestRule.onNodeWithTag("settings_background_sync_toggle").performClick()

        assertTrue(enabled)
    }

    @Test
    fun `enabled page shows the interval and an enabled notify switch`() {
        render(BackgroundSyncSettings(enabled = true, intervalMillis = 3 * 60 * 60 * 1000L))

        composeTestRule.onNodeWithTag("settings_background_sync_toggle").assertIsOn()
        composeTestRule.onNodeWithTag("settings_background_sync_period").assertIsDisplayed()
        composeTestRule.onNodeWithText("3 horas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_background_sync_notify_toggle").assertIsDisplayed()
    }

    @Test
    fun `period row chooses a preset when enabled`() {
        val selected = mutableListOf<Long>()
        render(
            settings = BackgroundSyncSettings(enabled = true),
            onIntervalChange = { selected += it },
        )

        composeTestRule.onNodeWithTag("settings_background_sync_period").performClick()
        composeTestRule.onNodeWithText("15 minutos").performClick()

        assertEquals(listOf(15 * 60 * 1000L), selected)
    }

    @Test
    fun `notify switch has an accessible label`() {
        render(BackgroundSyncSettings(enabled = true))

        composeTestRule
            .onNodeWithContentDescription(appString(R.string.settings_background_sync_notify))
            .assertIsDisplayed()
    }

    @Test
    fun `the current interval radio reports its selected state`() {
        render(settings = BackgroundSyncSettings(enabled = true))

        composeTestRule.onNodeWithTag("settings_background_sync_period").performClick()
        composeTestRule
            .onNodeWithTag("settings_sync_interval_${BackgroundSyncSettings.DEFAULT_INTERVAL_MILLIS}")
            .assertIsSelected()
    }

    @Test
    fun `battery warning explains the restriction and offers a settings shortcut`() {
        var opened = false
        var dismissed = false
        render(
            showBatteryWarning = true,
            onOpenBatterySettings = { opened = true; true },
            onBatteryWarningDismissed = { dismissed = true },
        )

        composeTestRule
            .onNodeWithText(appString(R.string.settings_background_sync_battery_title))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(appString(R.string.settings_background_sync_battery_body))
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText(appString(R.string.settings_background_sync_battery_open))
            .performClick()

        assertTrue(opened)
        assertTrue(dismissed)
    }

    @Test
    fun `battery warning stays when no settings screen can be opened`() {
        var dismissed = false
        render(
            showBatteryWarning = true,
            onOpenBatterySettings = { false },
            onBatteryWarningDismissed = { dismissed = true },
        )

        composeTestRule
            .onNodeWithText(appString(R.string.settings_background_sync_battery_open))
            .performClick()

        assertFalse(dismissed)
    }

    @Test
    fun `battery warning can be acknowledged`() {
        var dismissed = false
        render(
            showBatteryWarning = true,
            onBatteryWarningDismissed = { dismissed = true },
        )

        composeTestRule
            .onNodeWithText(appString(R.string.action_understood))
            .performClick()

        assertTrue(dismissed)
    }

    @Test
    fun `back button reports back`() {
        var backed = false
        render(onBack = { backed = true })

        composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_back))
            .performClick()

        assertTrue(backed)
    }

    private fun render(
        settings: BackgroundSyncSettings = BackgroundSyncSettings(),
        onBack: () -> Unit = {},
        onEnabledChange: (Boolean) -> Unit = {},
        onIntervalChange: (Long) -> Unit = {},
        onNotifyChange: (Boolean) -> Unit = {},
        showBatteryWarning: Boolean = false,
        onBatteryWarningDismissed: () -> Unit = {},
        onOpenBatterySettings: () -> Boolean = { true },
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                BackgroundSyncScreen(
                    settings = settings,
                    onBack = onBack,
                    onEnabledChange = onEnabledChange,
                    onIntervalChange = onIntervalChange,
                    onNotifyChange = onNotifyChange,
                    snackbarHostState = SnackbarHostState(),
                    showBatteryWarning = showBatteryWarning,
                    onBatteryWarningDismissed = onBatteryWarningDismissed,
                    onOpenBatterySettings = onOpenBatterySettings,
                )
            }
        }
    }
}
