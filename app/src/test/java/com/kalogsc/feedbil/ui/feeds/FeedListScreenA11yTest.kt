package com.kalogsc.feedbil.ui.feeds

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.opml.OpmlImportCandidate
import com.kalogsc.feedbil.data.opml.OpmlImportStatus
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.hasRole
import com.kalogsc.feedbil.ui.hasStateDescription
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SDK 28 is required by Compose's Espresso idle strategy under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class FeedListScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun iconActionsHaveAccessibleNames() {
        render(FeedListUiState(isLoading = false, feeds = listOf(feed())))

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_add_feed))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_delete_feed))
            .assertIsDisplayed()
    }

    @Test
    fun loadingStateHasAccessibleName() {
        render(FeedListUiState(isLoading = true))

        composeTestRule.onNodeWithContentDescription(appString(R.string.feeds_loading))
            .assertIsDisplayed()
    }

    @Test
    fun feedRowIsAButtonAndEditActionWorks() {
        val edited = mutableListOf<Long>()
        render(FeedListUiState(isLoading = false, feeds = listOf(feed())), onEditFeed = { edited += it })

        // The feed row itself exposes the button role, not just its text.
        composeTestRule.onNode(
            hasRole(Role.Button) and hasText("Kotlin Blog", substring = true),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("Kotlin Blog").performClick()
        assertEquals(listOf(1L), edited)
    }

    @Test
    fun overflowMenuHasAccessibleNameAndState() {
        render(FeedListUiState(isLoading = false))

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_open_menu))
            .assertIsDisplayed()
            .assert(hasStateDescription(appString(R.string.overflow_menu_collapsed)))
    }

    @Test
    fun overflowMenuOffersImportAndExport() {
        var imports = 0
        var exports = 0
        render(
            FeedListUiState(isLoading = false),
            onImportOpml = { imports++ },
            onExportOpml = { exports++ },
        )
        val menuButton = composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_open_menu))

        menuButton.performClick()

        menuButton.assert(hasStateDescription(appString(R.string.overflow_menu_expanded)))
        composeTestRule.onNodeWithText(appString(R.string.action_import_opml))
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, imports)
        menuButton.assert(hasStateDescription(appString(R.string.overflow_menu_collapsed)))

        menuButton.performClick()
        composeTestRule.onNodeWithText(appString(R.string.action_export_opml))
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, exports)
    }

    @Test
    fun importPreviewShowsNamesAndReasons() {
        render(
            FeedListUiState(
                isLoading = false,
                importCandidates = listOf(
                    candidate(0, "New Feed", OpmlImportStatus.NEW),
                    candidate(1, "Existing", OpmlImportStatus.DUPLICATE_IN_STORAGE),
                    candidate(2, "Repeated", OpmlImportStatus.DUPLICATE_IN_FILE),
                    candidate(3, "Bad url", OpmlImportStatus.INVALID_URL),
                    candidate(4, "Long name", OpmlImportStatus.INVALID_NAME),
                ),
                selectedImportIndices = setOf(0),
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.opml_import_preview_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText("New Feed").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.opml_import_duplicate_stored)).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.opml_import_duplicate_file)).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.opml_import_invalid_url)).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.opml_import_invalid_name))
            .performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("opml_import_checkbox_0").assertIsEnabled()
        composeTestRule.onNodeWithTag("opml_import_checkbox_1").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("opml_import_checkbox_2").assertIsNotEnabled()
        // The reason is part of the checkbox's accessible name, not only a sibling text node.
        composeTestRule.onNodeWithContentDescription(
            "Existing, ${appString(R.string.opml_import_duplicate_stored)}",
        ).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            "Long name, ${appString(R.string.opml_import_invalid_name)}",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun importPreviewShowsTagsInTheRowAndItsAccessibleName() {
        render(
            FeedListUiState(
                isLoading = false,
                importCandidates = listOf(
                    OpmlImportCandidate(
                        name = "Tagged Feed",
                        url = "https://tagged.example.com/rss",
                        status = OpmlImportStatus.NEW,
                        tags = listOf("News", "Tech, Tips"),
                    ),
                ),
                selectedImportIndices = setOf(0),
            ),
        )
        val tagsLine = appString(
            R.string.opml_import_row_tags,
            "https://tagged.example.com/rss",
            listOf("News", "Tech, Tips").joinToString(appString(R.string.opml_import_tags_separator)),
        )

        composeTestRule.onNodeWithText(tagsLine).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Tagged Feed, $tagsLine").assertIsDisplayed()
    }

    @Test
    fun disabledPreviewRowsIgnoreClicks() {
        val toggled = mutableListOf<Int>()
        render(
            FeedListUiState(
                isLoading = false,
                importCandidates = listOf(
                    candidate(0, "Existing", OpmlImportStatus.DUPLICATE_IN_STORAGE),
                ),
            ),
            onToggleImport = { toggled += it },
        )

        // Disabled checkboxes cannot be clicked; an escaped click must not change the selection.
        composeTestRule.onNodeWithTag("opml_import_checkbox_0").performClick()

        assertEquals(emptyList<Int>(), toggled)
    }

    @Test
    fun importPreviewForwardsToggleAndConfirm() {
        val toggled = mutableListOf<Int>()
        var confirmed = 0
        render(
            FeedListUiState(
                isLoading = false,
                importCandidates = listOf(candidate(0, "New Feed", OpmlImportStatus.NEW)),
                selectedImportIndices = setOf(0),
            ),
            onToggleImport = { toggled += it },
            onConfirmImport = { confirmed++ },
        )

        composeTestRule.onNodeWithTag("opml_import_checkbox_0").performClick()
        composeTestRule.onNodeWithText(appString(R.string.action_import)).performClick()

        assertEquals(listOf(0), toggled)
        assertEquals(1, confirmed)
    }

    @Test
    fun importPreviewForwardsCancel() {
        var cancelled = 0
        render(
            FeedListUiState(
                isLoading = false,
                importCandidates = listOf(candidate(0, "New Feed", OpmlImportStatus.NEW)),
                selectedImportIndices = setOf(0),
            ),
            onCancelImport = { cancelled++ },
        )

        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).performClick()

        assertEquals(1, cancelled)
    }

    @Test
    fun importConfirmIsDisabledWithoutSelection() {
        render(
            FeedListUiState(
                isLoading = false,
                importCandidates = listOf(candidate(0, "New Feed", OpmlImportStatus.NEW)),
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.action_import)).assertIsNotEnabled()
    }

    private fun candidate(index: Int, name: String, status: OpmlImportStatus) = OpmlImportCandidate(
        name = name,
        url = "https://example.com/$index/rss",
        status = status,
    )

    private fun render(
        state: FeedListUiState,
        onEditFeed: (Long) -> Unit = {},
        onImportOpml: () -> Unit = {},
        onExportOpml: () -> Unit = {},
        onToggleImport: (Int) -> Unit = {},
        onConfirmImport: () -> Unit = {},
        onCancelImport: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                FeedListScreen(
                    state = state,
                    onAddFeed = {},
                    onEditFeed = onEditFeed,
                    onBack = {},
                    onImportOpml = onImportOpml,
                    onExportOpml = onExportOpml,
                    onDeleteFeed = {},
                    onRetry = {},
                    onToggleImport = onToggleImport,
                    onConfirmImport = onConfirmImport,
                    onCancelImport = onCancelImport,
                    events = MutableSharedFlow(),
                )
            }
        }
    }

    private fun feed() = Feed(
        id = 1,
        name = "Kotlin Blog",
        url = "https://example.com/rss",
        addedAt = 0,
    )
}
