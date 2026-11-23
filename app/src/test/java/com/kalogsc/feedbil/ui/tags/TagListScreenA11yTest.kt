package com.kalogsc.feedbil.ui.tags

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.hasRole
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SDK 28 is required by Compose's Espresso idle strategy under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TagListScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun searchInputAndAddButtonHaveAccessibleNames() {
        render(TagListUiState(isLoading = false))

        composeTestRule.onNodeWithText(appString(R.string.tag_search_label)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.tag_add)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back)).assertIsDisplayed()
    }

    @Test
    fun tagRowsOpenTheEditorAndDeleteAsksForConfirmation() {
        var opened: Long? = null
        val deleted = mutableListOf<Long>()
        render(
            TagListUiState(isLoading = false, tags = listOf(tag(1, "Tech"), tag(2, "News"))),
            onOpenTag = { opened = it },
            onDelete = { deleted += it },
        )

        composeTestRule.onNode(
            hasRole(Role.Button) and hasText("Tech", substring = true),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("Tech").performClick()
        assertEquals(1L, opened)

        composeTestRule.onNodeWithTag("tag_delete_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tag_delete_1").performClick()
        composeTestRule.onNodeWithText(appString(R.string.tag_delete_title, "Tech"))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).performClick()
        composeTestRule.onNodeWithText(appString(R.string.tag_delete_title, "Tech"))
            .assertIsNotDisplayed()
        assertEquals(emptyList<Long>(), deleted)

        composeTestRule.onNodeWithTag("tag_delete_1").performClick()
        composeTestRule.onNodeWithText(appString(R.string.action_remove)).performClick()
        assertEquals(listOf(1L), deleted)
    }

    @Test
    fun searchNarrowsTheVisibleTags() {
        render(
            TagListUiState(
                isLoading = false,
                tags = listOf(tag(1, "Tech"), tag(2, "News")),
                search = "tEc",
            ),
        )

        composeTestRule.onNodeWithText("Tech").assertIsDisplayed()
        composeTestRule.onNodeWithText("News").assertIsNotDisplayed()
    }

    @Test
    fun emptyStateIsLabelled() {
        render(TagListUiState(isLoading = false))

        composeTestRule.onNodeWithText(appString(R.string.tag_list_empty_title)).assertIsDisplayed()
    }

    @Test
    fun errorStateIsLabelled() {
        render(TagListUiState(loadFailed = true, isLoading = false))

        composeTestRule.onNodeWithText(appString(R.string.tag_list_error_title)).assertIsDisplayed()
    }

    private fun render(
        state: TagListUiState,
        onOpenTag: (Long) -> Unit = {},
        onDelete: (Long) -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                TagListScreen(
                    state = state,
                    onBack = {},
                    onOpenTag = onOpenTag,
                    onSearchChange = {},
                    onAddTag = {},
                    onDelete = onDelete,
                    onRetry = {},
                    onDeleteFailureShown = {},
                    onAddFailureShown = {},
                )
            }
        }
    }

    private fun tag(id: Long, name: String) = Tag(id = id, name = name, colorHex = "#EF767A")
}
