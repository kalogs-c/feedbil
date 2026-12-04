package com.kalogsc.feedbil.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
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
import java.time.LocalTime

/** SDK 28 is required by Compose's Espresso idle strategy under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SettingsScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rowsShowCurrentValues() {
        render()

        composeTestRule.onNodeWithTag("settings_retention").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.settings_retention)).assertIsDisplayed()
        composeTestRule.onNodeWithText("7 dias · 100 artigos").assertIsDisplayed()
        composeTestRule.onNodeWithText("Gemma 4 E2B · Não baixado").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_background_sync").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.settings_background_sync)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Desativada · 6 horas").assertIsDisplayed()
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
    fun backgroundSyncRowReportsNavigation() {
        var opened = false
        render(onOpenBackgroundSync = { opened = true })

        composeTestRule.onNodeWithTag("settings_background_sync").performClick()

        assertTrue(opened)
    }

    @Test
    fun backgroundSyncRowShowsEnabledSummary() {
        render(
            backgroundSync = BackgroundSyncSettings(
                enabled = true,
                intervalMillis = 30 * 60 * 1000L,
            ),
        )

        composeTestRule.onNodeWithText("Ativada · 30 minutos").assertIsDisplayed()
    }

    @Test
    fun dailyRecommendationSummaryUsesTheScheduleCount() {
        render(
            dailyRecommendationEnabled = true,
            dailyRecommendationSchedules = listOf(LocalTime.of(8, 30), LocalTime.of(20, 0)),
        )

        composeTestRule.onNodeWithText("Ativada · 2 horários").assertIsDisplayed()
    }

    @Test
    fun dailyRecommendationSummaryUsesTheSingularAndDisabledState() {
        render(
            dailyRecommendationEnabled = false,
            dailyRecommendationSchedules = listOf(LocalTime.of(8, 30)),
        )

        composeTestRule.onNodeWithText("Desativada · 1 horário").assertIsDisplayed()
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
        backgroundSync: BackgroundSyncSettings = BackgroundSyncSettings(),
        dailyRecommendationEnabled: Boolean = false,
        dailyRecommendationSchedules: List<LocalTime> = listOf(LocalTime.of(8, 30)),
        onOpenRetention: () -> Unit = {},
        onOpenModel: () -> Unit = {},
        onOpenBackgroundSync: () -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                SettingsScreen(
                    retention = settings,
                    modelSummary = modelSummary,
                    backgroundSync = backgroundSync,
                    dailyRecommendationEnabled = dailyRecommendationEnabled,
                    dailyRecommendationSchedules = dailyRecommendationSchedules,
                    onOpenRetention = onOpenRetention,
                    onOpenModel = onOpenModel,
                    onOpenBackgroundSync = onOpenBackgroundSync,
                    onBack = onBack,
                )
            }
        }
    }
}
