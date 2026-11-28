package com.kalogsc.feedbil.ui.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.RetentionSettings
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SDK 28 is required by Compose's Espresso idle strategy under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SettingsScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun retentionRowShowsCurrentValuesAndOtherSectionsStayPlanned() {
        render()

        composeTestRule.onNodeWithTag("settings_retention").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.settings_retention)).assertIsDisplayed()
        composeTestRule.onNodeWithText("7 dias · 100 artigos").assertIsDisplayed()
        composeTestRule.onNodeWithText("Gemma 4 E2B · Não baixado").assertIsDisplayed()
        composeTestRule.onAllNodesWithText(appString(R.string.settings_coming_soon)).assertCountEquals(1)
    }

    @Test
    fun rowShowsDisabledLimits() {
        render(RetentionSettings(maxAgeDays = null, maxArticlesPerFeed = null))

        composeTestRule.onNodeWithText("Desativado · Desativado").assertIsDisplayed()
    }

    @Test
    fun modelRowReportsNavigation() {
        var opened = false
        render(onOpenModel = { opened = true })

        composeTestRule.onNodeWithTag("settings_model").performClick()

        assertTrue(opened)
    }

    @Test
    fun retentionRowReportsNavigation() {
        var opened = false
        render(onOpenRetention = { opened = true })

        composeTestRule.onNodeWithTag("settings_retention").performClick()

        assertTrue(opened)
    }

    @Test
    fun backButtonReportsBack() {
        var backed = false
        render(onBack = { backed = true })

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back)).performClick()

        assertTrue(backed)
    }

    private fun render(
        settings: RetentionSettings = RetentionSettings.DEFAULT,
        modelSummary: String = "Gemma 4 E2B · Não baixado",
        onOpenRetention: () -> Unit = {},
        onOpenModel: () -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                SettingsScreen(
                    retention = settings,
                    modelSummary = modelSummary,
                    onOpenRetention = onOpenRetention,
                    onOpenModel = onOpenModel,
                    onBack = onBack,
                )
            }
        }
    }
}
