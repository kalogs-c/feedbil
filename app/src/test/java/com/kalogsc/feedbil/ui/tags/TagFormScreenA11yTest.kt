package com.kalogsc.feedbil.ui.tags

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.TagUpdateError
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import com.kalogsc.feedbil.ui.theme.toTagColorHex
import org.junit.Assert.assertEquals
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
    fun nameColourSlidersAndAttachRowAreDisplayed() {
        render(TagFormUiState(isLoading = false, name = "Tech", color = Color.Red))

        composeTestRule.onNodeWithText("Tech").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.tag_color_preview))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(
            appString(R.string.tag_color_hex, Color.Red.toTagColorHex()),
        ).assertIsDisplayed()
        // Sliders below the fold exist in the scrollable column but are offscreen.
        composeTestRule.onNodeWithText(appString(R.string.tag_color_hue))
            .performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.tag_color_saturation))
            .performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.tag_color_value))
            .performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_save))
            .performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tag_attach_feeds")
            .performScrollTo().assertIsDisplayed()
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
        composeTestRule.setContent {
            FeedbilTheme {
                TagFormScreen(
                    state = TagFormUiState(notFound = true, isLoading = false),
                    onNameChange = {},
                    onHueChange = {},
                    onSaturationChange = {},
                    onValueChange = {},
                    onSave = {},
                    onBack = {},
                    onOpenFeedPicker = {},
                    onDismissFeedPicker = {},
                    onToggleFeed = {},
                    onFeedErrorShown = {},
                )
            }
        }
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
                    onHueChange = {},
                    onSaturationChange = {},
                    onValueChange = {},
                    onSave = {},
                    onBack = {},
                    onOpenFeedPicker = onOpenFeedPicker,
                    onDismissFeedPicker = {},
                    onToggleFeed = onToggleFeed,
                    onFeedErrorShown = {},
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
