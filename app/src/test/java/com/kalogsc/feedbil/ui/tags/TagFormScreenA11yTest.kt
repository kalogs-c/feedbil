package com.kalogsc.feedbil.ui.tags

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.TagUpdateError
import com.kalogsc.feedbil.domain.model.Feed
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
class TagFormScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun nameAttachRowAndSaveAreDisplayed() {
        render(TagFormUiState(isLoading = false, name = "Tech"))

        composeTestRule.onNodeWithText("Tech").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tag_attach_feeds")
            .performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_save))
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun noColourSlidersAreDisplayed() {
        render(TagFormUiState(isLoading = false, name = "Tech"))

        // Sliders expose progress-bar semantics; the picker was the only one here.
        composeTestRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
        ).assertCountEquals(0)
    }

    @Test
    fun attachRowIsAboveSave() {
        render(TagFormUiState(isLoading = false, name = "Tech"))

        val attachRow = composeTestRule.onNodeWithTag("tag_attach_feeds")
            .performScrollTo().getBoundsInRoot()
        val save = composeTestRule.onNodeWithText(appString(R.string.action_save))
            .getBoundsInRoot()

        assertTrue(attachRow.bottom <= save.top)
    }

    @Test
    fun attachRowOpensTheFeedPicker() {
        var opened = false
        render(
            TagFormUiState(isLoading = false, name = "Tech"),
            onOpenFeedPicker = { opened = true },
        )

        composeTestRule.onNodeWithTag("tag_attach_feeds").performScrollTo().performClick()

        assertEquals(true, opened)
    }

    @Test
    fun feedPickerTogglesFeeds() {
        val toggled = mutableListOf<Long>()
        render(
            TagFormUiState(
                isLoading = false,
                name = "Tech",
                feeds = listOf(feed(1, "First"), feed(2, "Second")),
                feedPickerOpen = true,
            ),
            onToggleFeed = { toggled += it },
        )

        composeTestRule.onNodeWithText(appString(R.string.tag_feeds_title)).assertIsDisplayed()
        composeTestRule.onNodeWithTag("tag_feed_checkbox_1").performClick()
        assertEquals(listOf(1L), toggled)
    }

    @Test
    fun duplicateNameErrorIsDisplayed() {
        render(
            TagFormUiState(isLoading = false, name = "Tech", saveError = TagUpdateError.DUPLICATE_NAME),
        )

        composeTestRule.onNodeWithText(appString(R.string.tag_duplicate_name))
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun missingTagErrorIsDisplayed() {
        render(TagFormUiState(notFound = true, isLoading = false))

        composeTestRule.onNodeWithText(appString(R.string.tag_not_found)).assertIsDisplayed()
    }

    private fun render(
        state: TagFormUiState,
        onOpenFeedPicker: () -> Unit = {},
        onToggleFeed: (Long) -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                TagFormScreen(
                    state = state,
                    onNameChange = {},
                    onSave = {},
                    onBack = {},
                    onOpenFeedPicker = onOpenFeedPicker,
                    onDismissFeedPicker = {},
                    onToggleFeed = onToggleFeed,
                )
            }
        }
    }

    private fun feed(id: Long, name: String) = Feed(
        id = id,
        name = name,
        url = "https://example.com/$id/rss",
        addedAt = 0,
    )
}
