package com.kalogsc.feedbil.ui.articles

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.domain.model.ChapterSource
import com.kalogsc.feedbil.domain.model.DownloadFailure
import com.kalogsc.feedbil.domain.model.DownloadState
import com.kalogsc.feedbil.playback.PlaybackSnapshot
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
    fun topBarShowsTheFeedName() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                feedName = "Feed do dia",
            ),
        )

        composeTestRule.onNodeWithText("Feed do dia").assertIsDisplayed()
        assertAbsentText(appString(R.string.article_detail_title))
    }

    @Test
    fun topBarFallsBackToTheGenericTitleWithoutAFeedName() {
        render(ArticleDetailUiState(isLoading = false, article = article()))

        composeTestRule.onNodeWithText(appString(R.string.article_detail_title)).assertIsDisplayed()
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
    fun anArticleWithoutAnImageHasNoHero() {
        render(ArticleDetailUiState(isLoading = false, article = article()))

        composeTestRule.onAllNodesWithContentDescription(appString(R.string.article_detail_image))
            .assertCountEquals(0)
    }

    @Test
    fun aFeedProvidedImageIsShownAsTheHero() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article().copy(imageUrl = "https://img.example.com/cover.jpg"),
            ),
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.article_detail_image))
            .assertIsDisplayed()
    }

    @Test
    fun aHeroMatchingAnInlineImageIsRenderedOnlyOnce() {
        val imageUrl = "https://img.example.com/cover.jpg"
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article().copy(
                    imageUrl = imageUrl,
                    description = """<img src="$imageUrl"><p>Texto do feed.</p>""",
                ),
            ),
        )

        composeTestRule.onAllNodesWithContentDescription(appString(R.string.article_detail_image))
            .assertCountEquals(1)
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

        composeTestRule.onNodeWithText(appString(R.string.download_progress, 50))
            .assertIsDisplayed()
        assertAbsentText(appString(R.string.ai_summary_download_button))
        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.download_keep_reading)).assertIsDisplayed()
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

    @Test
    fun aiShareMenuKeepsItsLoadingIconWhileGenerating() {
        var shareLoading by mutableStateOf(false)
        composeTestRule.setContent {
            FeedbilTheme {
                ArticleDetailScreen(
                    state = ArticleDetailUiState(
                        isLoading = false,
                        article = article(),
                        shareLoading = shareLoading,
                        modelState = ModelState.Ready,
                    ),
                    onBack = {},
                    onRetry = {},
                    onSummaryAction = {},
                    onDownloadModel = {},
                    onCancelModelDownload = {},
                    onDismissModelDownload = {},
                    onKeepReadingModelDownload = {},
                    onShareNormal = {},
                    onShareAi = {},
                    onConfirmShare = {},
                    onCancelSharePreview = {},
                    onDismissAiShareFallback = {},
                    onRequestEpisodeDownload = {},
                    onCancelEpisodeDownload = {},
                    onRemoveEpisodeDownload = {},
                    onDownloadRationaleAllowed = {},
                    onDismissDownloadRationale = {},
                    onPlayPause = {},
                    onChapterClick = {},
                    onTimestampClick = {},
                )
            }
        }
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_share)).performClick()
        composeTestRule.onNodeWithText(appString(R.string.share_ai_action)).assertIsDisplayed()

        // The ViewModel publishes shareLoading on tap; the menu must stay open
        // so its trailing spinner is actually visible before the preview opens.
        shareLoading = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(appString(R.string.share_ai_action)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.ai_summary_loading))
            .assertIsDisplayed()
        composeTestRule.onNode(
            hasStateDescription(appString(R.string.share_menu_expanded)),
        ).assertIsDisplayed()
    }

    @Test
    fun streamedSharePreviewShowsTheFullTextWithConfirmDisabled() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                shareDraft = "Resumo em escrita",
                shareLoading = true,
                showSharePreview = true,
                modelState = ModelState.Ready,
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.share_preview_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Resumo em escrita\n\nhttps://example.com/article")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_share)).assertIsNotEnabled()
        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).assertIsDisplayed()
    }

    @Test
    fun finishedSharePreviewEnablesConfirm() {
        var confirms = 0
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                shareSummary = "Resumo curto.",
                showSharePreview = true,
                modelState = ModelState.Ready,
            ),
            onConfirmShare = { confirms++ },
        )

        composeTestRule.onNodeWithText("Resumo curto.\n\nhttps://example.com/article")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_share)).performClick()

        assertEquals(1, confirms)
    }

    @Test
    fun cancellingTheSharePreviewInvokesCancel() {
        var cancels = 0
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                shareSummary = "Resumo curto.",
                showSharePreview = true,
                modelState = ModelState.Ready,
            ),
            onCancelSharePreview = { cancels++ },
        )

        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).performClick()

        assertEquals(1, cancels)
    }

    @Test
    fun noPreviewIsShownWithoutAnExplicitShareRequest() {
        render(ArticleDetailUiState(isLoading = false, article = article()))

        assertAbsentText(appString(R.string.share_preview_title))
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
        onConfirmShare: () -> Unit = {},
        onCancelSharePreview: () -> Unit = {},
        onRequestEpisodeDownload: () -> Unit = {},
        onCancelEpisodeDownload: () -> Unit = {},
        onRemoveEpisodeDownload: () -> Unit = {},
        onPlayPause: () -> Unit = {},
        onChapterClick: (Chapter) -> Unit = {},
        onTimestampClick: (Long) -> Unit = {},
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
                    onKeepReadingModelDownload = {},
                    onShareNormal = {},
                    onShareAi = {},
                    onConfirmShare = onConfirmShare,
                    onCancelSharePreview = onCancelSharePreview,
                    onDismissAiShareFallback = {},
                    onRequestEpisodeDownload = onRequestEpisodeDownload,
                    onCancelEpisodeDownload = onCancelEpisodeDownload,
                    onRemoveEpisodeDownload = onRemoveEpisodeDownload,
                    onDownloadRationaleAllowed = {},
                    onDismissDownloadRationale = {},
                    onPlayPause = onPlayPause,
                    onChapterClick = onChapterClick,
                    onTimestampClick = onTimestampClick,
                )
            }
        }
    }

    @Test
    fun textArticleHasNoPlayerBar() {
        render(ArticleDetailUiState(isLoading = false, article = article()))

        composeTestRule.onNodeWithContentDescription(appString(R.string.player_play))
            .assertIsNotDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.player_chapters)).assertIsNotDisplayed()
    }

    @Test
    fun podcastBarShowsPlayButtonAndCurrentChapter() {
        val podcast = podcastArticle()
        val chapter = barbenheimerChapter(podcast.id)
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcast,
                chapters = listOf(chapter),
                player = PlaybackSnapshot(mediaId = podcast.id.toString(), positionMs = 300_000L),
            ),
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.player_play))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Barbenheimer").assertIsDisplayed()
        composeTestRule.onNodeWithTag(PODCAST_SCRUBBER_TAG).assertIsDisplayed()
    }

    @Test
    fun podcastWithoutChaptersHidesChapterBarButKeepsControls() {
        val podcast = podcastArticle()
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcast,
                player = PlaybackSnapshot(mediaId = podcast.id.toString()),
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.player_chapters)).assertIsNotDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.player_no_chapter)).assertIsNotDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.player_play))
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag(PODCAST_SCRUBBER_TAG).assertIsDisplayed()
    }

    @Test
    fun chapterBarShowsFallbackWhenPositionPrecedesFirstChapter() {
        val podcast = podcastArticle()
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcast,
                chapters = listOf(barbenheimerChapter(podcast.id)),
                player = PlaybackSnapshot(mediaId = podcast.id.toString(), positionMs = 0L),
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.player_no_chapter)).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.player_chapters)).assertIsDisplayed()
    }

    @Test
    fun chapterSheetRowsSeekToTheirOffset() {
        val podcast = podcastArticle()
        val chapter = barbenheimerChapter(podcast.id)
        var clicked: Long? = null
        render(
            ArticleDetailUiState(isLoading = false, article = podcast, chapters = listOf(chapter)),
            onChapterClick = { clicked = it.startMs },
        )

        composeTestRule.onNodeWithText(appString(R.string.player_chapters)).performClick()
        composeTestRule.onNodeWithContentDescription(appString(R.string.player_chapter_row, "3:35", "Barbenheimer"))
            .performClick()

        assertEquals(215_000L, clicked)
    }

    @Test
    fun longChapterTitleRowGrowsToShowEveryLine() {
        val podcast = podcastArticle()
        val longTitle = "Um título deliberadamente longo que precisa ocupar várias linhas " +
            "dentro da folha de capítulos, para garantir que o nome inteiro aparece " +
            "sem ser cortado quando ele não cabe em uma única linha"
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcast,
                chapters = listOf(barbenheimerChapter(podcast.id).copy(title = longTitle)),
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.player_chapters)).performClick()
        composeTestRule.onNodeWithContentDescription(
            appString(R.string.player_chapter_row, "3:35", longTitle),
        ).assertHeightIsAtLeast(57.dp)
    }

    @Test
    fun loadingEpisodeShowsSpinnerAndHidesPlay() {
        val podcast = podcastArticle()
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcast,
                player = PlaybackSnapshot(mediaId = podcast.id.toString(), isLoading = true),
            ),
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.player_loading))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.player_play))
            .assertIsNotDisplayed()
    }

    @Test
    fun inlineTimestampClickSeeksInPodcastArticles() {
        val podcast = podcastArticle().copy(description = "<p>00:03:35</p>")
        var clicked: Long? = null
        render(
            ArticleDetailUiState(isLoading = false, article = podcast),
            onTimestampClick = { clicked = it },
        )

        composeTestRule.onNodeWithText("00:03:35").performClick()

        assertEquals(215_000L, clicked)
    }

    @Test
    fun inlineTimestampIsStyledAsALink() {
        val podcast = podcastArticle().copy(description = "<p>00:03:35</p>")
        render(ArticleDetailUiState(isLoading = false, article = podcast))

        val node = composeTestRule.onNodeWithText("00:03:35").fetchSemanticsNode()
        val styled = node.config[SemanticsProperties.Text].firstOrNull()
        val span = styled?.spanStyles?.firstOrNull { it.start == 0 && it.end == styled.length }

        assertEquals(TextDecoration.Underline, span?.item?.textDecoration)
        assertTrue(span?.item?.color != Color.Unspecified)
    }

    @Test
    fun restingPlayerExposesOnlyOneProgressNode() {
        val podcast = podcastArticle()
        render(ArticleDetailUiState(isLoading = false, article = podcast))

        composeTestRule.onAllNodes(progressBar).assertCountEquals(1)
    }

    @Test
    fun scrubberWaitsForTheRealDuration() {
        val podcast = podcastArticle()
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcast,
                player = PlaybackSnapshot(mediaId = podcast.id.toString(), positionMs = 10_000L),
            ),
        )

        composeTestRule.onNodeWithTag(PODCAST_SCRUBBER_TAG).assertIsNotEnabled()
    }

    @Test
    fun textArticleHasNoEpisodeDownloadIcon() {
        render(ArticleDetailUiState(isLoading = false, article = article()))

        composeTestRule.onAllNodesWithContentDescription(
            appString(R.string.download_episode_action),
        ).assertCountEquals(0)
    }

    @Test
    fun episodeDownloadIconSitsToTheLeftOfTheSummaryIcon() {
        render(ArticleDetailUiState(isLoading = false, article = podcastArticle()))

        val download = composeTestRule
            .onNodeWithContentDescription(appString(R.string.download_episode_action))
            .fetchSemanticsNode().boundsInRoot
        val summary = composeTestRule
            .onNodeWithContentDescription(appString(R.string.ai_summary_action_generate))
            .fetchSemanticsNode().boundsInRoot

        assertTrue(download.right <= summary.left)
    }

    @Test
    fun episodeDownloadIconStartsTheDownload() {
        var downloads = 0
        render(
            ArticleDetailUiState(isLoading = false, article = podcastArticle()),
            onRequestEpisodeDownload = { downloads++ },
        )

        composeTestRule.onNodeWithContentDescription(
            appString(R.string.download_episode_action),
        ).performClick()

        assertEquals(1, downloads)
    }

    @Test
    fun downloadingIconCancelsAndExposesProgress() {
        var cancels = 0
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcastArticle(),
                downloadState = DownloadState.Downloading(bytes = 1, total = 2),
            ),
            onCancelEpisodeDownload = { cancels++ },
        )

        composeTestRule.onNode(
            hasStateDescription(appString(R.string.download_progress, 50)),
        ).assertIsDisplayed()
        // Only the player scrubber may expose progress; the ring is decorative.
        composeTestRule.onAllNodes(progressBar).assertCountEquals(1)
        composeTestRule.onNodeWithContentDescription(
            appString(R.string.download_episode_cancel),
        ).performClick()

        assertEquals(1, cancels)
    }

    @Test
    fun queuedIconExposesUnknownProgressAndCancels() {
        var cancels = 0
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcastArticle(),
                downloadState = DownloadState.Queued,
            ),
            onCancelEpisodeDownload = { cancels++ },
        )

        composeTestRule.onNode(
            hasStateDescription(appString(R.string.download_progress_unknown)),
        ).assertIsDisplayed()
        composeTestRule.onAllNodes(progressBar).assertCountEquals(1)
        composeTestRule.onNodeWithContentDescription(
            appString(R.string.download_episode_cancel),
        ).performClick()

        assertEquals(1, cancels)
    }

    @Test
    fun downloadingWithoutTotalIsIndeterminate() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcastArticle(),
                downloadState = DownloadState.Downloading(bytes = 0, total = null),
            ),
        )

        composeTestRule.onNode(
            hasStateDescription(appString(R.string.download_progress_unknown)),
        ).assertIsDisplayed()
        composeTestRule.onAllNodes(progressBar).assertCountEquals(1)
    }

    @Test
    fun downloadingWithZeroTotalIsIndeterminate() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcastArticle(),
                downloadState = DownloadState.Downloading(bytes = 10, total = 0),
            ),
        )

        composeTestRule.onNode(
            hasStateDescription(appString(R.string.download_progress_unknown)),
        ).assertIsDisplayed()
        composeTestRule.onAllNodes(progressBar).assertCountEquals(1)
    }

    @Test
    fun downloadingBeyondTotalIsCappedAtOneHundredPercent() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcastArticle(),
                downloadState = DownloadState.Downloading(bytes = 3, total = 2),
            ),
        )

        composeTestRule.onNode(
            hasStateDescription(appString(R.string.download_progress, 100)),
        ).assertIsDisplayed()
        composeTestRule.onAllNodes(progressBar).assertCountEquals(1)
    }

    @Test
    fun completedIconAsksBeforeRemovingTheDownload() {
        var removes = 0
        render(completedDownloadState(), onRemoveEpisodeDownload = { removes++ })

        composeTestRule.onNodeWithContentDescription(
            appString(R.string.download_episode_remove),
        ).performClick()

        composeTestRule.onNodeWithText(appString(R.string.download_episode_remove_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.download_episode_remove_message))
            .assertIsDisplayed()
        assertEquals(0, removes)
    }

    @Test
    fun confirmingRemovalDeletesTheDownload() {
        var removes = 0
        render(completedDownloadState(), onRemoveEpisodeDownload = { removes++ })

        composeTestRule.onNodeWithContentDescription(
            appString(R.string.download_episode_remove),
        ).performClick()
        composeTestRule.onNodeWithText(appString(R.string.action_remove)).performClick()

        assertEquals(1, removes)
        assertAbsentText(appString(R.string.download_episode_remove_title))
    }

    @Test
    fun cancellingRemovalKeepsTheDownload() {
        var removes = 0
        render(completedDownloadState(), onRemoveEpisodeDownload = { removes++ })

        composeTestRule.onNodeWithContentDescription(
            appString(R.string.download_episode_remove),
        ).performClick()
        composeTestRule.onNodeWithText(appString(R.string.action_cancel)).performClick()

        assertEquals(0, removes)
        assertAbsentText(appString(R.string.download_episode_remove_title))
    }

    @Test
    fun removalDialogIsNotShownInitially() {
        render(completedDownloadState())

        assertAbsentText(appString(R.string.download_episode_remove_title))
    }

    @Test
    fun failedDownloadIconOffersARetry() {
        var downloads = 0
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcastArticle(),
                downloadState = DownloadState.Failed(DownloadFailure.Network),
            ),
            onRequestEpisodeDownload = { downloads++ },
        )

        composeTestRule.onNodeWithContentDescription(
            appString(R.string.download_episode_action),
        ).performClick()

        assertEquals(1, downloads)
    }

    @Test
    fun deniedNotificationCaptionIsShownForPodcasts() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = podcastArticle(),
                downloadPermissionDenied = true,
            ),
        )

        composeTestRule.onNodeWithText(appString(R.string.download_notification_denied))
            .assertIsDisplayed()
    }

    @Test
    fun deniedNotificationCaptionIsAbsentForTextArticles() {
        render(
            ArticleDetailUiState(
                isLoading = false,
                article = article(),
                downloadPermissionDenied = true,
            ),
        )

        assertAbsentText(appString(R.string.download_notification_denied))
    }

    private fun completedDownloadState() = ArticleDetailUiState(
        isLoading = false,
        article = podcastArticle(),
        downloadState = DownloadState.Completed("/downloads/episode.bin"),
    )

    private fun podcastArticle() = article().copy(audioUrl = "https://media.example.com/ep.mp3")

    private fun barbenheimerChapter(articleId: Long) = Chapter(
        articleId = articleId,
        startMs = 215_000L,
        title = "Barbenheimer",
        source = ChapterSource.PODLOVE,
    )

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
