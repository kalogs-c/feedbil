package com.kalogsc.feedbil.ui.articles

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.hasStateDescription
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val progressBar = SemanticsMatcher("is a progress bar") { node ->
    node.config.contains(SemanticsProperties.ProgressBarRangeInfo)
}

/** SDK 28 is required by Compose's Espresso idle strategy under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ArticleDetailScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun topBarActionsAreLabelled() {
        render(ArticleDetailUiState(isLoading = false, article = article()))

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_back))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_share))
            .assertIsDisplayed()
        composeTestRule.onNode(
            hasStateDescription(appString(R.string.share_menu_collapsed)),
        ).assertIsDisplayed()
    }

    @Test
    fun shareMenuExposesExpandedState() {
        render(ArticleDetailUiState(isLoading = false, article = article()))

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_share)).performClick()

        composeTestRule.onNode(
            hasStateDescription(appString(R.string.share_menu_expanded)),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.share_ai_action)).assertIsDisplayed()
    }

    @Test
    fun loadingStateHasAccessibleName() {
        render(ArticleDetailUiState(isLoading = true))

        composeTestRule.onNodeWithContentDescription(appString(R.string.article_detail_loading))
            .assertIsDisplayed()
    }

    @Test
    fun articleContentShowsTitleAndOriginalLink() {
        render(ArticleDetailUiState(isLoading = false, article = article()))

        composeTestRule.onNodeWithText("Título do artigo").assertIsDisplayed()
        composeTestRule.onNodeWithText("Texto do feed.").assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_open_original)).assertIsDisplayed()
    }

    @Test
    fun cachedSummaryStartsHiddenAndTheIconOffersToShowIt() {
        render(cachedSummaryState())

        assertAbsentText(appString(R.string.ai_summary_label))
        assertAbsentText("Resumo salvo no banco")
        composeTestRule.onNodeWithContentDescription(
            appString(R.string.ai_summary_action_show),
        ).assertIsDisplayed()
        // Every summary action now starts from the icon, not from a card button.
        assertAbsentText(appString(R.string.ai_summary_download_button))
    }

    @Test
    fun summaryIconInvokesTheAction() {
        var clicks = 0
        render(cachedSummaryState(), onSummaryAction = { clicks++ })

        composeTestRule.onNodeWithContentDescription(
            appString(R.string.ai_summary_action_show),
        ).performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun generatingIconIsDisabledAndShowsLoadingLabel() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                summaryLoading = true,
                modelState = ModelState.Ready,
            ),
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.ai_summary_loading))
            .assertIsNotEnabled()
    }

    @Test
    fun loadingWithoutDraftDoesNotRenderAnEmptySummaryCard() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                summaryVisible = true,
                summaryLoading = true,
                modelState = ModelState.Ready,
            ),
        )

        assertAbsentText(appString(R.string.ai_summary_label))
        composeTestRule.onAllNodes(progressBar).assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription(
            appString(R.string.ai_summary_loading),
        ).assertIsDisplayed()
    }

    @Test
    fun revealedSummaryIsVisibleWithoutTheModel() {
        render(cachedSummaryState().copy(summaryVisible = true))

        composeTestRule.onNodeWithText(appString(R.string.ai_summary_label)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Resumo salvo no banco").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            appString(R.string.ai_summary_action_hide),
        ).assertIsDisplayed()
    }

    @Test
    fun revealedSummaryIsVisibleWhileTheModelDownloads() {
        render(
            cachedSummaryState().copy(
                summaryVisible = true,
                modelState = ModelState.Downloading(bytes = 1, total = 2),
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.ai_summary_label)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Resumo salvo no banco").assertIsDisplayed()
    }

    @Test
    fun revealedSummaryIsVisibleWhenTheModelDownloadFailed() {
        render(
            cachedSummaryState().copy(
                summaryVisible = true,
                modelState = ModelState.Failed,
            ),
        )

        composeTestRule.onNodeWithText("Resumo salvo no banco").assertIsDisplayed()
        assertAbsentText(appString(R.string.ai_summary_download_failed))
    }

    @Test
    fun modelDownloadDialogOffersDownloadAndCancel() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                modelState = ModelState.NotDownloaded,
                showModelDownloadDialog = true,
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.ai_summary_download_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.ai_summary_download_description))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.ai_summary_download_button))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).assertIsDisplayed()
    }

    @Test
    fun modelDownloadDialogShowsProgressAndCancelOnly() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                modelState = ModelState.Downloading(bytes = 1, total = 2),
                showModelDownloadDialog = true,
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.ai_summary_downloading, 50))
            .assertIsDisplayed()
        assertAbsentText(appString(R.string.ai_summary_download_button))
        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).assertIsDisplayed()
    }

    @Test
    fun downloadDialogShowsTheFailureText() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                modelState = ModelState.Failed,
                showModelDownloadDialog = true,
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.ai_summary_download_failed))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.ai_summary_download_button))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).assertIsDisplayed()
    }

    @Test
    fun streamedDraftIsVisibleWhileGenerating() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                summaryDraft = "Resumo em escrita",
                summaryVisible = true,
                summaryLoading = true,
                modelState = ModelState.Ready,
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.ai_summary_label)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Resumo em escrita").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            appString(R.string.ai_summary_loading),
        ).assertIsDisplayed()
        assertAbsentText(appString(R.string.ai_summary_download_button))
    }

    @Test
    fun streamedDraftReplacesTheCachedSummary() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                summary = "Resumo antigo",
                summaryDraft = "Resumo novo",
                summaryVisible = true,
                summaryLoading = true,
                modelState = ModelState.Ready,
            ),
        )

        composeTestRule.onNodeWithText("Resumo novo").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resumo antigo").assertIsNotDisplayed()
    }

    private fun assertAbsentText(text: String) {
        composeTestRule.onAllNodesWithText(text).assertCountEquals(0)
    }

    private fun cachedSummaryState() = ArticleDetailUiState(
        isLoading = false,
        article = article(),
        summary = "Resumo salvo no banco",
        modelState = ModelState.NotDownloaded,
    )

    private fun render(
        state: ArticleDetailUiState,
        onSummaryAction: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                ArticleDetailScreen(
                    state = state,
                    onBack = {},
                    onRetry = {},
                    onSummaryAction = onSummaryAction,
                    onDownloadModel = {},
                    onCancelModelDownload = {},
                    onDismissModelDownload = {},
                    onShareNormal = {},
                    onShareAi = {},
                    onDismissAiShareFallback = {},
                )
            }
        }
    }

    private fun article() = Article(
        id = 1,
        feedId = 1,
        guid = null,
        link = "https://example.com/article",
        title = "Título do artigo",
        description = "<p>Texto do feed.</p>",
        contentHtml = null,
        author = null,
        publishedAt = 1_800_000_000_000,
    )
}
