package com.kalogsc.feedbil.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.FakeRetentionSettingsStore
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

/** SDK 28 is required by Compose's Espresso idle strategy under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class RetentionScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun retentionRowsShowDefaults() {
        render()

        composeTestRule.onNodeWithText(appString(R.string.settings_retention_age)).assertIsDisplayed()
        composeTestRule.onNodeWithText("7 dias").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.settings_retention_count)).assertIsDisplayed()
        composeTestRule.onNodeWithText("100 artigos").assertIsDisplayed()
    }

    @Test
    fun rowsShowDisabledLimits() {
        render(RetentionSettings(maxAgeDays = null, maxArticlesPerFeed = null))

        composeTestRule.onAllNodesWithText(appString(R.string.settings_retention_disabled)).assertCountEquals(2)
    }

    @Test
    fun ageRowOpensTheAgeDialog() {
        val opened = mutableListOf<RetentionField>()
        render(onOpenDialog = { opened += it })

        composeTestRule.onNodeWithTag("settings_retention_age").performClick()

        assertEquals(listOf(RetentionField.AGE_DAYS), opened)
    }

    @Test
    fun countRowOpensTheCountDialog() {
        val opened = mutableListOf<RetentionField>()
        render(onOpenDialog = { opened += it })

        composeTestRule.onNodeWithTag("settings_retention_count").performClick()

        assertEquals(listOf(RetentionField.ARTICLE_COUNT), opened)
    }

    @Test
    fun choosingAnAgePresetReportsTheNewLimit() {
        val selected = mutableListOf<Pair<RetentionField, Int?>>()
        render(openDialog = RetentionField.AGE_DAYS, onSelect = { field, value -> selected += field to value })

        composeTestRule.onNodeWithText("14 dias").performClick()

        assertEquals(listOf(RetentionField.AGE_DAYS to 14), selected)
    }

    @Test
    fun tappingTheRadioCircleSelectsThePreset() {
        val selected = mutableListOf<Pair<RetentionField, Int?>>()
        render(openDialog = RetentionField.AGE_DAYS, onSelect = { field, value -> selected += field to value })

        // Exactly one radio node for the option: no duplicate TalkBack focus.
        composeTestRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
                .and(hasText("30 dias")),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasTestTag("settings_retention_option_AGE_DAYS_30"),
            useUnmergedTree = true,
        ).performTouchInput { click(center) }

        assertEquals(listOf(RetentionField.AGE_DAYS to 30), selected)
    }

    @Test
    fun choosingDisabledReportsANullLimit() {
        val selected = mutableListOf<Pair<RetentionField, Int?>>()
        render(openDialog = RetentionField.ARTICLE_COUNT, onSelect = { field, value -> selected += field to value })

        composeTestRule.onNodeWithText(appString(R.string.settings_retention_disabled)).performClick()

        assertEquals(listOf(RetentionField.ARTICLE_COUNT to null), selected)
    }

    @Test
    fun savingAPresetShowsTheSavedNote() {
        val viewModel = RetentionSettingsViewModel(FakeRetentionSettingsStore())
        composeTestRule.setContent {
            FeedbilTheme {
                RetentionRoute(viewModel = viewModel, onBack = {})
            }
        }

        composeTestRule.onNodeWithTag("settings_retention_age").performClick()
        composeTestRule.onNodeWithText("30 dias").performClick()

        composeTestRule.onNodeWithText(appString(R.string.settings_retention_saved)).assertIsDisplayed()
    }

    @Test
    fun settingsSummaryFollowsValuesSavedOnRetentionPage() {
        // NavHost shares one ViewModel between the two destinations.
        val viewModel = RetentionSettingsViewModel(FakeRetentionSettingsStore())
        composeTestRule.setContent {
            val showRetention = remember { mutableStateOf(false) }
            FeedbilTheme {
                if (showRetention.value) {
                    RetentionRoute(
                        viewModel = viewModel,
                        onBack = { showRetention.value = false },
                    )
                } else {
                    SettingsRoute(
                        viewModel = viewModel,
                        modelSummary = "Gemma 4 E2B · Não baixado",
                        backgroundSync = BackgroundSyncSettings(),
                        onOpenRetention = { showRetention.value = true },
                        onOpenModel = {},
                        onOpenBackgroundSync = {},
                        onBack = {},
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("settings_retention").performClick()
        composeTestRule.onNodeWithTag("settings_retention_age").performClick()
        composeTestRule.onNodeWithText("30 dias").performClick()
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back)).performClick()

        composeTestRule.onNodeWithText("30 dias · 100 artigos").assertIsDisplayed()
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
        openDialog: RetentionField? = null,
        onOpenDialog: (RetentionField) -> Unit = {},
        onSelect: (RetentionField, Int?) -> Unit = { _, _ -> },
        onBack: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                RetentionScreen(
                    retention = settings,
                    openDialog = openDialog,
                    onBack = onBack,
                    onOpenDialog = onOpenDialog,
                    onSelect = onSelect,
                    onDismissDialog = {},
                    snackbarHostState = SnackbarHostState(),
                )
            }
        }
    }
}
