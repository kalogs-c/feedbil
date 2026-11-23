package com.kalogsc.feedbil.ui.feeds

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.FeedInputError
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.hasStateDescription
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
class FeedFormScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun urlStepHasPromptBackActionAndNextArrow() {
        render(FeedFormUiState())

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.feed_form_url_prompt))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.feed_form_url_label))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_next))
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText(appString(R.string.action_save)).assertCountEquals(0)
    }

    @Test
    fun nameStepHasAddTitlePrefilledNameAndSave() {
        render(
            FeedFormUiState(
                name = "Kotlin Blog",
                step = FeedFormStep.NAME,
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.action_add_feed)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Kotlin Blog").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_save)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(appString(R.string.feed_form_url_prompt))
            .assertCountEquals(0)
    }

    @Test
    fun verificationErrorsAreDisplayedOnTheUrlStep() {
        render(FeedFormUiState(submitError = FeedSubmitError.Network))

        composeTestRule.onNodeWithText(appString(R.string.error_network)).assertIsDisplayed()
    }

    @Test
    fun urlValidationErrorIsDisplayedOnTheUrlStep() {
        render(FeedFormUiState(urlError = FeedInputError.INVALID_URL))

        composeTestRule.onNodeWithText(appString(R.string.error_url_invalid)).assertIsDisplayed()
    }

    @Test
    fun nameErrorIsDisplayedOnTheNameStep() {
        render(
            FeedFormUiState(
                step = FeedFormStep.NAME,
                nameError = FeedInputError.BLANK_NAME,
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.error_name_blank)).assertIsDisplayed()
    }

    @Test
    fun checkingStateIsLabelledOnTheUrlStep() {
        render(FeedFormUiState(isVerifying = true))

        composeTestRule.onNodeWithText(appString(R.string.feed_form_checking))
            .assertIsDisplayed()
    }

    @Test
    fun savingStateIsLabelledOnTheNameStep() {
        render(FeedFormUiState(step = FeedFormStep.NAME, isSaving = true))

        composeTestRule.onNodeWithText(appString(R.string.feed_form_saving)).assertIsDisplayed()
    }

    @Test
    fun loadingStateHasAccessibleName() {
        render(FeedFormUiState(isEditing = true, isLoadingFeed = true))

        composeTestRule.onNodeWithContentDescription(appString(R.string.feed_form_loading))
            .assertIsDisplayed()
    }

    @Test
    fun editScreenStillHasAllFieldsAndSave() {
        render(FeedFormUiState(isEditing = true))

        composeTestRule.onNodeWithText(appString(R.string.feed_form_edit_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.feed_form_name_label))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.feed_form_url_label))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_save)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(appString(R.string.feed_form_url_prompt))
            .assertCountEquals(0)
    }

    @Test
    fun nameStepShowsNameAboveTags() {
        render(
            FeedFormUiState(
                name = "Kotlin Blog",
                step = FeedFormStep.NAME,
                availableTags = listOf(tag(1, "Tech")),
            ),
        )

        val nameLabel = composeTestRule
            .onNodeWithText(appString(R.string.feed_form_name_label))
            .getBoundsInRoot()
        val tagsLabel = composeTestRule
            .onNodeWithText(appString(R.string.tag_picker_label))
            .getBoundsInRoot()

        assertTrue(nameLabel.bottom <= tagsLabel.top)
    }

    @Test
    fun editScreenShowsUrlThenNameThenTags() {
        render(
            FeedFormUiState(
                isEditing = true,
                availableTags = listOf(tag(1, "Tech")),
            ),
        )

        val urlLabel = composeTestRule
            .onNodeWithText(appString(R.string.feed_form_url_label))
            .getBoundsInRoot()
        val nameLabel = composeTestRule
            .onNodeWithText(appString(R.string.feed_form_name_label))
            .getBoundsInRoot()
        val tagsLabel = composeTestRule
            .onNodeWithText(appString(R.string.tag_picker_label))
            .getBoundsInRoot()

        assertTrue(urlLabel.bottom <= nameLabel.top)
        assertTrue(nameLabel.bottom <= tagsLabel.top)
    }

    @Test
    fun nextArrowCallsOnNext() {
        var nextCalls = 0
        render(FeedFormUiState(), onNext = { nextCalls++ })

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_next))
            .performClick()

        assertEquals(1, nextCalls)
    }

    @Test
    fun urlStepBackArrowCallsBack() {
        var backCalls = 0
        render(FeedFormUiState(), onBack = { backCalls++ })

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back))
            .performClick()

        assertEquals(1, backCalls)
    }

    @Test
    fun nameStepBackArrowCallsBack() {
        var backCalls = 0
        render(FeedFormUiState(step = FeedFormStep.NAME), onBack = { backCalls++ })

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back))
            .performClick()

        assertEquals(1, backCalls)
    }

    @Test
    fun tagChipsShowNamesAndSelectedState() {
        render(
            FeedFormUiState(
                step = FeedFormStep.NAME,
                availableTags = listOf(tag(1, "Tech")),
                selectedTagIds = setOf(1L),
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.tag_picker_label)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Tech").assertIsDisplayed()
        composeTestRule.onNode(hasStateDescription(appString(R.string.tag_selected)))
            .assertIsDisplayed()
    }

    @Test
    fun tagSearchFiltersTheVisibleChips() {
        render(
            FeedFormUiState(
                step = FeedFormStep.NAME,
                availableTags = listOf(tag(1, "Tech"), tag(2, "News")),
                tagSearch = "new",
            ),
        )

        composeTestRule.onNodeWithText("News").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tech").assertIsNotDisplayed()
    }

    @Test
    fun addButtonAndChipReportTheirActions() {
        var added = 0
        var toggled: Long? = null
        render(
            FeedFormUiState(
                step = FeedFormStep.NAME,
                availableTags = listOf(tag(1, "Tech")),
            ),
            onAddTag = { added++ },
            onToggleTag = { toggled = it },
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.tag_add)).performClick()
        composeTestRule.onNodeWithText("Tech").performClick()

        assertEquals(1, added)
        assertEquals(1L, toggled)
    }

    private fun tag(id: Long, name: String) = Tag(
        id = id,
        name = name,
        colorHex = "#EF767A",
    )

    private fun render(
        state: FeedFormUiState,
        onNameChange: (String) -> Unit = {},
        onUrlChange: (String) -> Unit = {},
        onNext: () -> Unit = {},
        onSave: () -> Unit = {},
        onBack: () -> Unit = {},
        onTagSearchChange: (String) -> Unit = {},
        onAddTag: () -> Unit = {},
        onToggleTag: (Long) -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                FeedFormScreen(
                    state = state,
                    onNameChange = onNameChange,
                    onUrlChange = onUrlChange,
                    onNext = onNext,
                    onSave = onSave,
                    onBack = onBack,
                    onTagSearchChange = onTagSearchChange,
                    onAddTag = onAddTag,
                    onToggleTag = onToggleTag,
                )
            }
        }
    }
}
