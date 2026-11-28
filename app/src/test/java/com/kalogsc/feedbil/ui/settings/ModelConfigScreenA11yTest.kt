package com.kalogsc.feedbil.ui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.domain.model.ModelSelection
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ModelConfigScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun missingGemmaOffersDownloadAndShowsStatus() {
        render()

        composeTestRule.onNodeWithTag("model_config_download").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.model_status_not_downloaded)).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.model_config_gemma_description)).assertIsDisplayed()
    }

    @Test
    fun downloadingGemmaShowsProgressAndCancel() {
        var cancelled = false
        render(
            state = ModelConfigUiState(gemmaState = ModelState.Downloading(4L, 8L)),
            onCancelDownload = { cancelled = true },
        )

        composeTestRule.onNodeWithTag("model_config_progress")
            .assertIsDisplayed()
            .assertTextEquals(appString(R.string.download_progress, 50))
        composeTestRule.onNodeWithTag("model_config_cancel").performClick()

        assertTrue(cancelled)
    }

    @Test
    fun activeGemmaShowsInUse() {
        render(state = ModelConfigUiState(gemmaState = ModelState.Ready))

        composeTestRule.onNodeWithTag("model_config_active").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.model_config_active)).assertIsDisplayed()
    }

    @Test
    fun customModelCanBeActivated() {
        val custom = ModelSelection.Custom("local.litertlm", 4_096L)
        var activated: ModelSelection.Custom? = null
        render(
            state = ModelConfigUiState(
                gemmaState = ModelState.Ready,
                customModel = custom,
            ),
            onUseCustom = { activated = it },
        )

        composeTestRule.onNodeWithText("Arquivo: local.litertlm").assertIsDisplayed()
        composeTestRule.onNodeWithTag("model_config_use_custom").performClick()

        assertEquals(custom, activated)
    }

    @Test
    fun importedCustomModelShowsGemmaUseButton() {
        render(
            state = ModelConfigUiState(
                selection = ModelSelection.Custom("local.litertlm", 4_096L),
                modelState = ModelState.Ready,
                gemmaState = ModelState.Ready,
                customModel = ModelSelection.Custom("local.litertlm", 4_096L),
            ),
        )

        composeTestRule.onNodeWithTag("model_config_use_gemma").assertIsDisplayed()
    }

    @Test
    fun missingGemmaIsNotOfferedAsUseButtonWhileCustomIsActive() {
        val custom = ModelSelection.Custom("local.litertlm", 4_096L)
        render(
            state = ModelConfigUiState(
                selection = custom,
                modelState = ModelState.Ready,
                gemmaState = ModelState.NotDownloaded,
                customModel = custom,
            ),
        )

        composeTestRule.onNodeWithTag("model_config_download").assertIsDisplayed()
        composeTestRule.onNodeWithTag("model_config_use_gemma").assertDoesNotExist()
    }

    @Test
    fun switchDialogReportsConfirmationAndDismissal() {
        var confirmed = false
        var dismissed = false
        render(
            state = ModelConfigUiState(showSwitchConfirmation = true),
            onConfirmSwitch = { confirmed = true },
            onDismissSwitch = { dismissed = true },
        )

        composeTestRule.onNodeWithTag("model_config_switch_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.model_config_switch_message)).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.model_config_switch_confirm)).performClick()
        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).performClick()

        assertTrue(confirmed)
        assertTrue(dismissed)
    }

    @Test
    fun importAndBackButtonsReportClicks() {
        var imported = false
        var backed = false
        render(onImport = { imported = true }, onBack = { backed = true })

        composeTestRule.onNodeWithTag("model_config_import").performClick()
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back)).performClick()

        assertTrue(imported)
        assertTrue(backed)
    }

    private fun render(
        state: ModelConfigUiState = ModelConfigUiState(),
        onBack: () -> Unit = {},
        onDownloadModel: () -> Unit = {},
        onCancelDownload: () -> Unit = {},
        onUseGemma: () -> Unit = {},
        onUseCustom: (ModelSelection.Custom) -> Unit = {},
        onImport: () -> Unit = {},
        onConfirmSwitch: () -> Unit = {},
        onDismissSwitch: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                ModelConfigScreen(
                    state = state,
                    onBack = onBack,
                    onDownloadModel = onDownloadModel,
                    onCancelDownload = onCancelDownload,
                    onUseGemma = onUseGemma,
                    onUseCustom = onUseCustom,
                    onImport = onImport,
                    onConfirmSwitch = onConfirmSwitch,
                    onDismissSwitch = onDismissSwitch,
                    onDownloadRationaleAllowed = {},
                    onDismissDownloadRationale = {},
                    snackbarHostState = remember { SnackbarHostState() },
                )
            }
        }
    }
}
