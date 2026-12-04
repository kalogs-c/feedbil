package com.kalogsc.feedbil.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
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
import java.time.LocalTime

/** SDK 28 is required by Compose's Espresso idle strategy under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DailyRecommendationSettingsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `saved schedules show the time, the daily label and a delete action`() {
        render(schedules = listOf(LocalTime.of(8, 30), LocalTime.of(20, 0)))

        composeTestRule.onNodeWithTag("settings_daily_recommendation_schedule_0830")
            .assertExists()
        composeTestRule.onNodeWithTag("settings_daily_recommendation_schedule_2000")
            .assertExists()
        composeTestRule.onNodeWithText("08:30").assertExists()
        composeTestRule.onAllNodesWithText("Todos os dias").assertCountEquals(2)
        composeTestRule.onNodeWithContentDescription("Remover horário 08:30")
            .assertExists()
    }

    @Test
    fun `deleting a schedule reports its time`() {
        var removed: LocalTime? = null
        render(
            schedules = listOf(LocalTime.of(8, 30), LocalTime.of(20, 0)),
            onRemove = { removed = it },
        )

        composeTestRule.onNodeWithContentDescription("Remover horário 08:30").performClick()

        assertEquals(LocalTime.of(8, 30), removed)
    }

    @Test
    fun `the last schedule has no delete action`() {
        render(schedules = listOf(LocalTime.of(8, 30)))

        composeTestRule.onNodeWithTag("settings_daily_recommendation_delete_0830")
            .assertDoesNotExist()
        composeTestRule.onNodeWithText(
            appString(R.string.settings_daily_recommendation_last_schedule),
        ).assertExists()
    }

    @Test
    fun `the add row opens the time dialog`() {
        render(schedules = listOf(LocalTime.of(8, 30)))

        composeTestRule.onNodeWithTag("settings_daily_recommendation_add_time").performClick()

        composeTestRule.onNodeWithTag("settings_daily_recommendation_time_dialog")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_daily_recommendation_time_save")
            .assertExists()
    }

    @Test
    fun `a duplicate time shows an inline error and disables save`() {
        render(
            schedules = listOf(LocalTime.of(8, 30)),
            initialTime = { LocalTime.of(8, 30) },
        )

        composeTestRule.onNodeWithTag("settings_daily_recommendation_add_time").performClick()

        composeTestRule.onNodeWithText("Este horário já foi adicionado.").assertExists()
        composeTestRule.onNodeWithTag("settings_daily_recommendation_time_save")
            .assertIsNotEnabled()
    }

    @Test
    fun `a time closer than thirty minutes shows an inline error`() {
        render(
            schedules = listOf(LocalTime.of(8, 30)),
            initialTime = { LocalTime.of(8, 45) },
        )

        composeTestRule.onNodeWithTag("settings_daily_recommendation_add_time").performClick()

        composeTestRule.onNodeWithText(
            "Escolha um horário com pelo menos 30 minutos de diferença dos demais.",
        ).assertExists()
        composeTestRule.onNodeWithTag("settings_daily_recommendation_time_save")
            .assertIsNotEnabled()
    }

    @Test
    fun `the time dialog can be cancelled`() {
        render(schedules = listOf(LocalTime.of(8, 30)))

        composeTestRule.onNodeWithTag("settings_daily_recommendation_add_time").performClick()
        composeTestRule.onNodeWithTag("settings_daily_recommendation_time_cancel").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_daily_recommendation_time_dialog")
            .assertDoesNotExist()
    }

    @Test
    fun `the top-bar switch reports changes`() {
        var enabled = true
        render(schedules = listOf(LocalTime.of(8, 30)), enabled = true, onEnabledChange = {
            enabled = it
        })

        composeTestRule.onNodeWithContentDescription(
            appString(R.string.settings_daily_recommendation_toggle),
        ).performClick()

        assertFalse(enabled)
    }

    @Test
    fun `the back button reports back`() {
        var backed = false
        render(schedules = listOf(LocalTime.of(8, 30)), onBack = { backed = true })

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back)).performClick()

        assertTrue(backed)
    }

    private fun render(
        schedules: List<LocalTime>,
        enabled: Boolean = true,
        onEnabledChange: (Boolean) -> Unit = {},
        onRemove: (LocalTime) -> Unit = {},
        onBack: () -> Unit = {},
        initialTime: () -> LocalTime = { LocalTime.of(12, 0) },
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                DailyRecommendationSettingsScreen(
                    enabled = enabled,
                    schedules = schedules,
                    onEnabledChange = onEnabledChange,
                    onAddSchedule = { true },
                    onRemoveSchedule = {
                        onRemove(it)
                        true
                    },
                    onBack = onBack,
                    snackbarHostState = remember { SnackbarHostState() },
                    initialTime = initialTime,
                )
            }
        }
    }
}
