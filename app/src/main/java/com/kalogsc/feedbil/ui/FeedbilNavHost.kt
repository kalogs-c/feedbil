package com.kalogsc.feedbil.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kalogsc.feedbil.AppContainer
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.ui.articles.ArticleDetailRoute
import com.kalogsc.feedbil.ui.settings.BackgroundSyncRoute
import com.kalogsc.feedbil.ui.settings.BackgroundSyncViewModel
import com.kalogsc.feedbil.ui.settings.DailyRecommendationSettingsRoute
import com.kalogsc.feedbil.ui.settings.DailyRecommendationSettingsViewModel
import com.kalogsc.feedbil.ui.articles.ArticleDetailViewModel
import com.kalogsc.feedbil.ui.articles.ArticleListRoute
import com.kalogsc.feedbil.ui.articles.ArticleListViewModel
import com.kalogsc.feedbil.ui.feeds.FeedFormRoute
import com.kalogsc.feedbil.ui.feeds.FeedFormViewModel
import com.kalogsc.feedbil.ui.feeds.FeedListRoute
import com.kalogsc.feedbil.ui.feeds.FeedListViewModel
import com.kalogsc.feedbil.ui.settings.ModelConfigRoute
import com.kalogsc.feedbil.ui.settings.ModelConfigViewModel
import com.kalogsc.feedbil.ui.settings.modelSummary
import com.kalogsc.feedbil.ui.settings.RetentionRoute
import com.kalogsc.feedbil.ui.settings.RetentionSettingsViewModel
import com.kalogsc.feedbil.ui.settings.SettingsRoute
import com.kalogsc.feedbil.ui.tags.TagFormRoute
import com.kalogsc.feedbil.ui.tags.TagFormViewModel
import com.kalogsc.feedbil.ui.tags.TagListRoute
import com.kalogsc.feedbil.ui.tags.TagListViewModel
import kotlinx.coroutines.launch

/**
 * Plain string routes (see `DECISIONS.md`). The combined article list is the
 * start destination; the feed list, tags and settings are reachable from its
 * top bar, and opening a row pushes the article detail with its id. Settings
 * opens a separate retention page; the feed and tag ids travel as optional
 * arguments so their forms serve both add and edit.
 */
object FeedRoutes {
    const val ARTICLE_LIST = "articles"
    const val FEED_LIST = "feeds"
    const val FEED_ID_ARG = "feedId"
    const val FEED_FORM = "feedForm?$FEED_ID_ARG={$FEED_ID_ARG}"
    const val ARTICLE_ID_ARG = "articleId"
    const val ARTICLE_DETAIL = "articleDetail?$ARTICLE_ID_ARG={$ARTICLE_ID_ARG}"
    const val TAG_LIST = "tags"
    const val SETTINGS = "settings"
    const val RETENTION = "retention"
    const val MODEL = "model"
    const val BACKGROUND_SYNC = "backgroundSync"
    const val DAILY_RECOMMENDATION = "dailyRecommendation"
    const val TAG_ID_ARG = "tagId"
    const val TAG_FORM = "tagForm?$TAG_ID_ARG={$TAG_ID_ARG}"

    fun feedForm(feedId: Long? = null): String =
        if (feedId == null) "feedForm" else "feedForm?$FEED_ID_ARG=$feedId"

    fun articleDetail(articleId: Long): String = "articleDetail?$ARTICLE_ID_ARG=$articleId"

    fun tagForm(tagId: Long): String = "tagForm?$TAG_ID_ARG=$tagId"
}

/**
 * Pops the current destination only when another destination is below it. A rapid
 * second back tap can otherwise pop the start destination and leave the NavHost
 * blank, which the user can only escape by restarting the app.
 */
internal fun NavController.popBackStackAboveRoot(): Boolean {
    if (previousBackStackEntry == null) return false
    return popBackStack()
}

/**
 * A pop action that ignores calls while this destination is leaving composition.
 * The wrapper is created inside each destination, so it observes that destination's
 * lifecycle rather than the activity's lifecycle.
 */
@Composable
private fun safePopAction(navController: NavController): () -> Unit =
    dropUnlessResumed { navController.popBackStackAboveRoot() }

@Composable
fun FeedbilNavHost(
    container: AppContainer,
    initialArticleId: Long? = null,
    openedFromDailyRecommendation: Boolean = false,
    onInitialArticleHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    // One instance shared by the settings and retention destinations.
    val retentionViewModel: RetentionSettingsViewModel = viewModel {
        RetentionSettingsViewModel(container.retentionSettingsStore)
    }
    // Shared so the settings summary updates after a model change.
    val modelConfigViewModel: ModelConfigViewModel = viewModel {
        ModelConfigViewModel(
            modelManager = container.modelManager,
            importer = container.modelFileImporter,
            downloadPreferences = container.downloadPreferences,
        )
    }
    // Shared so the settings row summary updates when the detail page changes.
    val backgroundSyncViewModel: BackgroundSyncViewModel = viewModel {
        BackgroundSyncViewModel(
            store = container.backgroundSyncSettingsStore,
            scheduler = container.feedSyncScheduler,
            notificationPreferences = container.syncNotificationPreferences,
            hasNotificationPermission = container.hasSyncNotificationPermission,
        )
    }
    val dailyRecommendationViewModel: DailyRecommendationSettingsViewModel = viewModel {
        DailyRecommendationSettingsViewModel(
            store = container.dailyRecommendationSettingsStore,
            hasNotificationPermission = container.hasSyncNotificationPermission,
            startEmbeddingDownload = container.modelManager::downloadEmbedding,
            sync = container.dailyRecommendationScheduler::sync,
            cancelAll = container.dailyRecommendationScheduler::cancelAll,
        )
    }

    // A completed-download or daily-recommendation notification can arrive cold
    // or while the app is open; either way it opens the article exactly once.
    LaunchedEffect(initialArticleId, openedFromDailyRecommendation) {
        if (initialArticleId != null) {
            navController.navigate(FeedRoutes.articleDetail(initialArticleId)) {
                launchSingleTop = true
            }
            if (openedFromDailyRecommendation) {
                container.recommendationRepository.markOpened(initialArticleId)
            }
            onInitialArticleHandled()
        }
    }

    NavHost(
        navController = navController,
        startDestination = FeedRoutes.ARTICLE_LIST,
        modifier = modifier,
        // Spring fades settle quicker than Navigation's 700 ms default tween,
        // keeping the outgoing screen from intercepting rapid taps for long.
        enterTransition = { fadeIn() },
        exitTransition = { fadeOut() },
    ) {
        composable(FeedRoutes.ARTICLE_LIST) {
            val viewModel: ArticleListViewModel = viewModel {
                ArticleListViewModel(
                    articleRepository = container.articleRepository,
                    feedRepository = container.feedRepository,
                    tagRepository = container.tagRepository,
                    backgroundSyncSettingsStore = container.backgroundSyncSettingsStore,
                    refreshAll = container.feedRefreshService::refreshAll,
                    semanticSearcher = container.semanticSearcher,
                    ensureSearchIndex = container.searchIndexCoordinator::ensureIndexed,
                )
            }
            val embeddingState by container.modelManager.embeddingState
                .collectAsStateWithLifecycle()
            var searchPromptDismissed by remember {
                mutableStateOf(container.searchModelPromptStore.isDismissed())
            }
            val searchScope = rememberCoroutineScope()
            // The article list is the launch destination, so this also starts the
            // backfill at app start. A model downloaded later must start filling
            // vectors without waiting for the next process start.
            LaunchedEffect(embeddingState) {
                if (embeddingState is ModelState.Ready) viewModel.ensureSearchIndexed()
            }
            ArticleListRoute(
                viewModel = viewModel,
                embeddingState = embeddingState,
                showSearchModelPrompt = !searchPromptDismissed,
                onDownloadSearchModel = {
                    searchScope.launch {
                        runCatching { container.modelManager.downloadEmbedding() }
                    }
                },
                onCancelSearchModelDownload = {
                    searchScope.launch {
                        runCatching { container.modelManager.cancelEmbeddingDownload() }
                    }
                },
                onDismissSearchModelPrompt = {
                    searchPromptDismissed = true
                    container.searchModelPromptStore.markDismissed()
                },
                onOpenFeeds = {
                    navController.navigate(FeedRoutes.FEED_LIST) {
                        launchSingleTop = true
                    }
                },
                onOpenTags = {
                    navController.navigate(FeedRoutes.TAG_LIST) {
                        launchSingleTop = true
                    }
                },
                onOpenSettings = {
                    navController.navigate(FeedRoutes.SETTINGS) {
                        launchSingleTop = true
                    }
                },
                onAddFeed = { navController.navigate(FeedRoutes.feedForm()) },
                onOpenArticle = { articleId ->
                    navController.navigate(FeedRoutes.articleDetail(articleId))
                },
            )
        }

        composable(FeedRoutes.SETTINGS) {
            val modelConfig by modelConfigViewModel.uiState.collectAsStateWithLifecycle()
            val backgroundSync by backgroundSyncViewModel.uiState.collectAsStateWithLifecycle()
            val dailyRecommendation by dailyRecommendationViewModel.uiState.collectAsStateWithLifecycle()
            SettingsRoute(
                viewModel = retentionViewModel,
                modelSummary = modelSummary(modelConfig.selection, modelConfig.modelState),
                backgroundSync = backgroundSync.settings,
                dailyRecommendationEnabled = dailyRecommendation.enabled,
                dailyRecommendationSchedules = dailyRecommendation.schedules,
                onOpenBackgroundSync = {
                    navController.navigate(FeedRoutes.BACKGROUND_SYNC) {
                        launchSingleTop = true
                    }
                },
                onOpenDailyRecommendation = {
                    navController.navigate(FeedRoutes.DAILY_RECOMMENDATION) {
                        launchSingleTop = true
                    }
                },
                onOpenRetention = {
                    navController.navigate(FeedRoutes.RETENTION) {
                        launchSingleTop = true
                    }
                },
                onOpenModel = {
                    navController.navigate(FeedRoutes.MODEL) {
                        launchSingleTop = true
                    }
                },
                onBack = safePopAction(navController),
            )
        }

        composable(FeedRoutes.MODEL) {
            ModelConfigRoute(
                viewModel = modelConfigViewModel,
                onBack = safePopAction(navController),
            )
        }

        composable(FeedRoutes.RETENTION) {
            RetentionRoute(
                viewModel = retentionViewModel,
                onBack = safePopAction(navController),
            )
        }

        composable(FeedRoutes.BACKGROUND_SYNC) {
            BackgroundSyncRoute(
                viewModel = backgroundSyncViewModel,
                onBack = safePopAction(navController),
            )
        }

        composable(FeedRoutes.DAILY_RECOMMENDATION) {
            DailyRecommendationSettingsRoute(
                viewModel = dailyRecommendationViewModel,
                onBack = safePopAction(navController),
            )
        }

        composable(
            route = FeedRoutes.ARTICLE_DETAIL,
            arguments = listOf(navArgument(FeedRoutes.ARTICLE_ID_ARG) { type = NavType.LongType }),
        ) { entry ->
            val articleId = entry.arguments?.getLong(FeedRoutes.ARTICLE_ID_ARG)
                ?: error("Article detail requires an article id")
            val viewModel: ArticleDetailViewModel = viewModel {
                ArticleDetailViewModel(
                    loadArticle = container.articleRepository::getById,
                    markRead = container.articleRepository::markRead,
                    articleId = articleId,
                    summarizer = container.articleSummarizer,
                    modelManager = container.modelManager,
                    loadSummary = container.articleRepository::getSummary,
                    saveSummary = container.articleRepository::saveSummary,
                    playbackController = container.playbackController,
                    loadChapters = container.articleRepository::getChapters,
                    loadPlaybackPosition = { id ->
                        container.articleRepository.getPlaybackPosition(id)?.positionMs
                    },
                    savePlaybackPosition = container.articleRepository::savePlaybackPosition,
                    loadFeedName = { feedId -> container.feedRepository.findById(feedId)?.name },
                    downloads = container.downloadRepository,
                    downloadPreferences = container.downloadPreferences,
                )
            }
            ArticleDetailRoute(
                viewModel = viewModel,
                onBack = safePopAction(navController),
            )
        }

        composable(FeedRoutes.FEED_LIST) {
            val viewModel: FeedListViewModel = viewModel {
                FeedListViewModel(container.feedRepository, container.opmlService)
            }
            FeedListRoute(
                viewModel = viewModel,
                documentStore = container.documentTextStore,
                onAddFeed = { navController.navigate(FeedRoutes.feedForm()) },
                onEditFeed = { feedId -> navController.navigate(FeedRoutes.feedForm(feedId)) },
                onBack = safePopAction(navController),
            )
        }

        composable(
            route = FeedRoutes.FEED_FORM,
            arguments = listOf(
                navArgument(FeedRoutes.FEED_ID_ARG) {
                    type = NavType.LongType
                    defaultValue = Feed.UNSAVED_ID
                },
            ),
        ) { entry ->
            val feedId = entry.arguments?.getLong(FeedRoutes.FEED_ID_ARG) ?: Feed.UNSAVED_ID
            val viewModel: FeedFormViewModel = viewModel {
                FeedFormViewModel(
                    feedRepository = container.feedRepository,
                    articleRepository = container.articleRepository,
                    tagRepository = container.tagRepository,
                    feedFetcher = container.feedFetcher,
                    feedId = feedId,
                )
            }
            FeedFormRoute(
                viewModel = viewModel,
                onSaved = safePopAction(navController),
                onBack = safePopAction(navController),
            )
        }

        composable(FeedRoutes.TAG_LIST) {
            val viewModel: TagListViewModel = viewModel {
                TagListViewModel(container.tagRepository)
            }
            TagListRoute(
                viewModel = viewModel,
                onOpenTag = { tagId -> navController.navigate(FeedRoutes.tagForm(tagId)) },
                onBack = safePopAction(navController),
            )
        }

        composable(
            route = FeedRoutes.TAG_FORM,
            arguments = listOf(
                navArgument(FeedRoutes.TAG_ID_ARG) { type = NavType.LongType },
            ),
        ) { entry ->
            val tagId = entry.arguments?.getLong(FeedRoutes.TAG_ID_ARG)
                ?: error("Tag form requires a tag id")
            val viewModel: TagFormViewModel = viewModel {
                TagFormViewModel(
                    tagRepository = container.tagRepository,
                    feedRepository = container.feedRepository,
                    tagId = tagId,
                )
            }
            TagFormRoute(
                viewModel = viewModel,
                onSaved = safePopAction(navController),
                onBack = safePopAction(navController),
            )
        }
    }
}
