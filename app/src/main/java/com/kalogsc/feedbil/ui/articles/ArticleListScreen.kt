package com.kalogsc.feedbil.ui.articles

import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.data.FeedRefreshError
import com.kalogsc.feedbil.data.FeedRefreshFailure
import com.kalogsc.feedbil.data.remote.FeedFetchResult
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleFilter
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.ui.common.ArticleDateGroupLabel
import com.kalogsc.feedbil.ui.common.ArticleUnreadCounts
import com.kalogsc.feedbil.ui.common.countUnreadArticles
import com.kalogsc.feedbil.ui.common.groupArticlesByDate
import com.kalogsc.feedbil.ui.common.formatDateTime
import com.kalogsc.feedbil.ui.common.TagChipGrid
import com.kalogsc.feedbil.ui.common.TopBarMenuItem
import com.kalogsc.feedbil.ui.common.TopBarOverflowMenu
import com.kalogsc.feedbil.ui.common.UnreadChip
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

private const val DRAWER_WIDTH_FRACTION = 0.80f

/** Standard small TopAppBar height; aligns the drawer list with the article list. */
private val TOP_APP_BAR_HEIGHT = 64.dp

/**
 * Whether a hamburger tap should start a drawer-opening animation. The drawer must
 * be settled closed: an in-flight open job, an animation or a swipe toward another
 * state must all finish first, so rapid taps cannot launch competing animations.
 */
internal fun shouldOpenDrawer(
    openingJobActive: Boolean,
    currentValue: DrawerValue,
    targetValue: DrawerValue,
    isAnimationRunning: Boolean,
): Boolean =
    !openingJobActive &&
        currentValue == DrawerValue.Closed &&
        targetValue == DrawerValue.Closed &&
        !isAnimationRunning

@Composable
fun ArticleListRoute(
    viewModel: ArticleListViewModel,
    onOpenFeeds: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddFeed: () -> Unit,
    onOpenArticle: (Long) -> Unit,
    embeddingState: ModelState = ModelState.NotDownloaded,
    showSearchModelPrompt: Boolean = true,
    onDownloadSearchModel: () -> Unit = {},
    onCancelSearchModelDownload: () -> Unit = {},
    onDismissSearchModelPrompt: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ArticleListScreen(
        state = state,
        embeddingState = embeddingState,
        showSearchModelPrompt = showSearchModelPrompt,
        onRefresh = viewModel::refresh,
        onDismissFailure = viewModel::dismissRefreshFailure,
        onRetryLoad = viewModel::retryLoad,
        onOpenFeeds = onOpenFeeds,
        onOpenTags = onOpenTags,
        onOpenSettings = onOpenSettings,
        onAddFeed = onAddFeed,
        onOpenArticle = onOpenArticle,
        onSelectFeed = viewModel::selectFeed,
        onClearFilter = viewModel::clearFilter,
        onToggleTagsExpanded = viewModel::toggleTagsExpanded,
        onToggleTag = viewModel::toggleTag,
        onToggleUnread = viewModel::toggleUnread,
        onOpenSearch = viewModel::openSearch,
        onCloseSearch = viewModel::closeSearch,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onDownloadSearchModel = onDownloadSearchModel,
        onCancelSearchModelDownload = onCancelSearchModelDownload,
        onDismissSearchModelPrompt = onDismissSearchModelPrompt,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleListScreen(
    state: ArticleListUiState,
    onRefresh: () -> Unit,
    onDismissFailure: () -> Unit,
    onRetryLoad: () -> Unit,
    onOpenFeeds: () -> Unit,
    onOpenTags: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onAddFeed: () -> Unit,
    onOpenArticle: (Long) -> Unit,
    onSelectFeed: (Long) -> Unit,
    onClearFilter: () -> Unit,
    onToggleTagsExpanded: () -> Unit = {},
    onToggleTag: (Long) -> Unit = {},
    onToggleUnread: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    embeddingState: ModelState = ModelState.NotDownloaded,
    showSearchModelPrompt: Boolean = true,
    onDownloadSearchModel: () -> Unit = {},
    onCancelSearchModelDownload: () -> Unit = {},
    onDismissSearchModelPrompt: () -> Unit = {},
    modifier: Modifier = Modifier,
    now: Instant = Instant.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
) {
    var showFailureDetails by remember { mutableStateOf(false) }
    val refreshingLabel = stringResource(R.string.articles_refreshing)
    val activeFilter = state.activeFilter
    val feedName = activeFilter.feedId?.let { id ->
        state.feeds.firstOrNull { feed -> feed.id == id }?.name
    }
    val activeFilterLabel = when {
        activeFilter.feedId != null && activeFilter.unreadOnly && feedName != null ->
            stringResource(R.string.filter_active_feed_unread, feedName)

        activeFilter.feedId != null && activeFilter.unreadOnly ->
            stringResource(R.string.filter_active_unread)

        activeFilter.feedId != null && feedName != null ->
            stringResource(R.string.filter_active_label, feedName)

        activeFilter.feedId != null -> stringResource(R.string.filter_active_generic)
        activeFilter.unreadOnly && activeFilter.tagIds.isNotEmpty() ->
            pluralStringResource(
                R.plurals.filter_active_unread_tags,
                activeFilter.tagIds.size,
                activeFilter.tagIds.size,
            )

        activeFilter.unreadOnly -> stringResource(R.string.filter_active_unread)
        activeFilter.tagIds.isNotEmpty() ->
            pluralStringResource(
                R.plurals.filter_active_tags,
                activeFilter.tagIds.size,
                activeFilter.tagIds.size,
            )

        else -> null
    }
    val failureMessage = when {
        state.refreshFailed -> stringResource(R.string.refresh_failed_generic)
        state.failures.isNotEmpty() -> pluralStringResource(
            R.plurals.refresh_failed_summary,
            state.failures.size,
            state.failures.size,
        )

        else -> null
    }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val pullRefreshState = rememberPullToRefreshState()
    val drawerScope = rememberCoroutineScope()
    val hamburgerFocus = remember { FocusRequester() }
    var drawerSessionOpened by remember { mutableStateOf(false) }
    var openDrawerJob by remember { mutableStateOf<Job?>(null) }
    val searchActive = state.search.isActive

    BackHandler(enabled = searchActive) {
        onCloseSearch()
    }
    val closeDrawer = { drawerScope.launch { drawerState.close() } }
    // Keep the hamburger responsive during navigation transitions while the job
    // and drawer state checks still prevent competing open animations.
    val openDrawer = {
        if (
            shouldOpenDrawer(
                openingJobActive = openDrawerJob?.isActive == true,
                currentValue = drawerState.currentValue,
                targetValue = drawerState.targetValue,
                isAnimationRunning = drawerState.isAnimationRunning,
            )
        ) {
            openDrawerJob = drawerScope.launch { drawerState.open() }
        }
    }
    val unreadCounts = remember(state.allArticles) { countUnreadArticles(state.allArticles) }
    LaunchedEffect(drawerState.isOpen) {
        // Track state, not clicks: swipe-opened sessions also need focus back.
        if (drawerState.isOpen) {
            drawerSessionOpened = true
        } else if (drawerSessionOpened) {
            hamburgerFocus.requestFocus()
            drawerSessionOpened = false
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !searchActive,
        drawerContent = {
            FilterDrawer(
                drawerState = drawerState,
                feeds = state.feeds,
                activeFilter = activeFilter,
                unreadCounts = unreadCounts,
                onSelectFeed = { feedId ->
                    onSelectFeed(feedId)
                    closeDrawer()
                },
                onShowAll = {
                    onClearFilter()
                    closeDrawer()
                },
            )
        },
    ) {
        Scaffold(
            modifier = modifier,
            topBar = {
                if (searchActive) {
                    ArticleSearchTopBar(
                        query = state.search.query,
                        onQueryChange = onSearchQueryChange,
                        onClose = onCloseSearch,
                    )
                } else {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(
                                onClick = openDrawer,
                                modifier = Modifier.focusRequester(hamburgerFocus),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Menu,
                                    contentDescription = stringResource(R.string.action_filter_by_feed),
                                )
                            }
                        },
                        title = { Text(stringResource(R.string.app_name)) },
                        actions = {
                            IconButton(onClick = onOpenSearch) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = stringResource(R.string.action_search),
                                )
                            }
                            val tagFilterStateLabel = stringResource(
                                if (state.tagsExpanded) {
                                    R.string.tag_filter_expanded
                                } else {
                                    R.string.tag_filter_collapsed
                                },
                            )
                            IconButton(
                                onClick = onToggleTagsExpanded,
                                modifier = Modifier.semantics {
                                    stateDescription = tagFilterStateLabel
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_filter),
                                    contentDescription = stringResource(R.string.action_filter_by_tags),
                                )
                            }
                            TopBarOverflowMenu(
                                items = listOf(
                                    TopBarMenuItem(
                                        labelRes = R.string.action_refresh,
                                        iconRes = R.drawable.ic_refresh,
                                        onClick = onRefresh,
                                        enabled = !state.isRefreshing,
                                    ),
                                    TopBarMenuItem(
                                        labelRes = R.string.action_open_feeds,
                                        iconRes = R.drawable.ic_rss_feed,
                                        onClick = onOpenFeeds,
                                    ),
                                    TopBarMenuItem(
                                        labelRes = R.string.action_open_tags,
                                        iconRes = R.drawable.ic_tag,
                                        onClick = onOpenTags,
                                    ),
                                    TopBarMenuItem(
                                        labelRes = R.string.settings_title,
                                        iconRes = R.drawable.ic_settings,
                                        onClick = onOpenSettings,
                                    ),
                                ),
                            )
                        },
                    )
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .testTag("article_list_content"),
            ) {
                if (searchActive) {
                    ArticleSearchContent(
                        state = state.search,
                        embeddingState = embeddingState,
                        showModelPrompt = showSearchModelPrompt,
                        onDownloadModel = onDownloadSearchModel,
                        onCancelModelDownload = onCancelSearchModelDownload,
                        onDismissModelPrompt = onDismissSearchModelPrompt,
                        onOpenArticle = onOpenArticle,
                        zoneId = zoneId,
                    )
                } else {
                    if (state.isRefreshing && state.articles.isNotEmpty()) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = refreshingLabel },
                        )
                    }
                    AnimatedVisibility(
                        visible = state.tagsExpanded,
                        enter = expandVertically(),
                        exit = shrinkVertically(),
                    ) {
                        TagFilterPanel(
                            tags = state.tags,
                            activeFilter = activeFilter,
                            onToggleTag = onToggleTag,
                            onToggleUnread = onToggleUnread,
                        )
                    }
                    activeFilterLabel?.let { label ->
                        ActiveFilterBanner(label = label, onShowAll = onClearFilter)
                    }
                    failureMessage?.let { message ->
                        FailureBanner(
                            message = message,
                            hasDetails = state.failures.isNotEmpty(),
                            onDetails = { showFailureDetails = true },
                            onDismiss = onDismissFailure,
                        )
                    }

                    when {
                        state.isLoading -> LoadingState(stringResource(R.string.articles_loading))
                        state.loadFailed -> ErrorState(onRetry = onRetryLoad)
                        !state.hasFeeds -> EmptyState(
                            title = stringResource(R.string.feed_list_empty_title),
                            description = stringResource(R.string.feed_list_empty_description),
                            actionLabel = stringResource(R.string.action_add_feed),
                            onAction = onAddFeed,
                        )

                        state.articles.isEmpty() && state.isRefreshing ->
                            LoadingState(stringResource(R.string.articles_refreshing))

                        state.articles.isEmpty() && failureMessage != null ->
                            ErrorState(onRetry = onRefresh)

                        state.articles.isEmpty() -> {
                            val content = filterEmptyContent(activeFilter)
                            if (content != null) {
                                FilterEmptyState(
                                    title = stringResource(content.title),
                                    description = stringResource(content.description),
                                    actionTag = content.actionTag,
                                    onShowAll = onClearFilter,
                                )
                            } else {
                                EmptyState(
                                    title = stringResource(R.string.articles_empty_title),
                                    description = stringResource(R.string.articles_empty_description),
                                    actionLabel = stringResource(R.string.action_refresh),
                                    onAction = onRefresh,
                                )
                            }
                        }

                        else -> PullToRefreshBox(
                            state = pullRefreshState,
                            isRefreshing = state.isRefreshing,
                            onRefresh = onRefresh,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("article_pull_refresh"),
                        ) {
                            ArticleList(
                                articles = state.articles,
                                onOpenArticle = onOpenArticle,
                                now = now,
                                zoneId = zoneId,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFailureDetails && state.failures.isNotEmpty()) {
        FailureDetailsDialog(
            failures = state.failures,
            onDismiss = { showFailureDetails = false },
            onRetry = {
                showFailureDetails = false
                onRefresh()
            },
        )
    }
}

/** Sliding drawer that picks which feed (or all feeds) the list shows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterDrawer(
    drawerState: DrawerState,
    feeds: List<Feed>,
    activeFilter: ArticleFilter,
    unreadCounts: ArticleUnreadCounts,
    onSelectFeed: (Long) -> Unit,
    onShowAll: () -> Unit,
) {
    val itemColors = NavigationDrawerItemDefaults.colors(
        selectedContainerColor = Color.Transparent,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        unselectedTextColor = MaterialTheme.colorScheme.onSurface,
        selectedBadgeColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedBadgeColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ModalDrawerSheet(
        drawerState = drawerState,
        modifier = Modifier
            .fillMaxWidth(DRAWER_WIDTH_FRACTION)
            .testTag("filter_drawer"),
    ) {
        Column(
            modifier = Modifier
                .padding(top = TOP_APP_BAR_HEIGHT)
                .verticalScroll(rememberScrollState()),
        ) {
            NavigationDrawerItem(
                label = { Text(stringResource(R.string.filter_all_articles)) },
                selected = !activeFilter.isActive,
                onClick = onShowAll,
                colors = itemColors,
                badge = unreadBadge(unreadCounts.total, "unread_badge_all"),
            )
            HorizontalDivider()
            feeds.forEach { feed ->
                NavigationDrawerItem(
                    label = { Text(feed.name) },
                    selected = activeFilter.feedId == feed.id,
                    onClick = { onSelectFeed(feed.id) },
                    colors = itemColors,
                    badge = unreadBadge(
                        count = unreadCounts.byFeed[feed.id] ?: 0,
                        tag = "unread_badge_${feed.id}",
                    ),
                )
            }
        }
    }
}

/** Badge shown only for destinations with unread articles. */
@Composable
private fun unreadBadge(count: Int, tag: String): (@Composable () -> Unit)? {
    if (count <= 0) return null
    val label = pluralStringResource(R.plurals.filter_unread_count, count, count)
    return {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .testTag(tag)
                .semantics { contentDescription = label },
        )
    }
}

/** Accordion panel below the top bar with the unread chip and all tag chips. */
@Composable
private fun TagFilterPanel(
    tags: List<Tag>,
    activeFilter: ArticleFilter,
    onToggleTag: (Long) -> Unit,
    onToggleUnread: () -> Unit,
) {
    TagChipGrid(
        tags = tags,
        selectedIds = activeFilter.tagIds,
        onToggle = onToggleTag,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("tag_filter_panel"),
        leadingContent = { enabled ->
            UnreadChip(
                selected = activeFilter.unreadOnly,
                onClick = onToggleUnread,
                enabled = enabled,
            )
        },
    )
}

/** Resource IDs and test tag for the empty state of one active filter. */
private data class FilterEmptyContent(
    @StringRes val title: Int,
    @StringRes val description: Int,
    val actionTag: String,
)

/** Picks the message for an active filter, or null when no filter narrows the list. */
private fun filterEmptyContent(filter: ArticleFilter): FilterEmptyContent? = when {
    filter.feedId != null && filter.unreadOnly -> FilterEmptyContent(
        title = R.string.filter_feed_unread_empty_title,
        description = R.string.filter_feed_unread_empty_description,
        actionTag = "feed_unread_filter_empty_show_all",
    )

    filter.feedId != null -> FilterEmptyContent(
        title = R.string.filter_empty_title,
        description = R.string.filter_empty_description,
        actionTag = "filter_empty_show_all",
    )

    filter.unreadOnly && filter.tagIds.isNotEmpty() -> FilterEmptyContent(
        title = R.string.filter_unread_tags_empty_title,
        description = R.string.filter_unread_tags_empty_description,
        actionTag = "unread_tags_filter_empty_show_all",
    )

    filter.unreadOnly -> FilterEmptyContent(
        title = R.string.filter_unread_empty_title,
        description = R.string.filter_unread_empty_description,
        actionTag = "unread_filter_empty_show_all",
    )

    filter.tagIds.isNotEmpty() -> FilterEmptyContent(
        title = R.string.filter_tag_empty_title,
        description = R.string.filter_tag_empty_description,
        actionTag = "tag_filter_empty_show_all",
    )

    else -> null
}

/** Empty state for a narrowing filter, with a "show all" escape action. */
@Composable
private fun FilterEmptyState(
    title: String,
    description: String,
    actionTag: String,
    onShowAll: () -> Unit,
) = EmptyState(
    title = title,
    description = description,
    actionLabel = stringResource(R.string.action_show_all),
    onAction = onShowAll,
    actionTag = actionTag,
)

/** Banner shown while a filter is active, styled like the failure banner. */
@Composable
private fun ActiveFilterBanner(label: String, onShowAll: () -> Unit) {
    InfoBanner(message = label) {
        TextButton(onClick = onShowAll) {
            Text(stringResource(R.string.action_show_all))
        }
    }
}

/** Shared surface, message and padding for the informational banners. */
@Composable
private fun InfoBanner(message: String, actions: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
private fun FailureBanner(
    message: String,
    hasDetails: Boolean,
    onDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    InfoBanner(message = message) {
        if (hasDetails) {
            TextButton(onClick = onDetails) {
                Text(stringResource(R.string.action_details))
            }
        }
        TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun FailureDetailsDialog(
    failures: List<FeedRefreshFailure>,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.refresh_failures_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                failures.forEach { failure ->
                    Text(
                        text = stringResource(
                            R.string.refresh_failure_item,
                            failure.feedName,
                            failureReasonText(failure.reason),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.action_retry))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun failureReasonText(error: FeedRefreshError): String = when (error) {
    is FeedRefreshError.Fetch -> fetchResultText(error.result)
    FeedRefreshError.Storage -> stringResource(R.string.error_articles_storage)
    FeedRefreshError.Unknown -> stringResource(R.string.error_unknown)
}

@Composable
private fun fetchResultText(result: FeedFetchResult): String = when (result) {
    is FeedFetchResult.HttpError -> stringResource(R.string.error_http, result.code)
    FeedFetchResult.InvalidUrl -> stringResource(R.string.error_url_invalid)
    FeedFetchResult.NotAFeed -> stringResource(R.string.error_not_a_feed)
    FeedFetchResult.Network -> stringResource(R.string.error_network)
    FeedFetchResult.Timeout -> stringResource(R.string.error_timeout)
    FeedFetchResult.Unknown -> stringResource(R.string.error_unknown)
    is FeedFetchResult.Success -> stringResource(R.string.error_unknown)
}

@Composable
private fun ArticleList(
    articles: List<ArticleListItem>,
    onOpenArticle: (Long) -> Unit,
    now: Instant,
    zoneId: ZoneId,
) {
    val today = now.atZone(zoneId).toLocalDate()
    val groups = remember(articles, today, zoneId) {
        groupArticlesByDate(articles, now, zoneId)
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        groups.forEach { group ->
            stickyHeader(key = "header_${group.date}", contentType = "date_header") {
                ArticleDateHeader(label = group.label)
            }
            itemsIndexed(
                items = group.articles,
                key = { _, item -> item.article.id },
                contentType = { _, _ -> "article" },
            ) { index, item ->
                ArticleGroupRow(
                    item = item,
                    isFirst = index == 0,
                    isLast = index == group.articles.lastIndex,
                    onOpenArticle = onOpenArticle,
                    zoneId = zoneId,
                )
            }
        }
    }
}

@Composable
private fun ArticleDateHeader(label: ArticleDateGroupLabel) {
    Text(
        text = stringResource(articleDateGroupLabelRes(label)),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() },
    )
}

private fun articleDateGroupLabelRes(label: ArticleDateGroupLabel): Int = when (label) {
    ArticleDateGroupLabel.Today -> R.string.date_group_today
    ArticleDateGroupLabel.Yesterday -> R.string.date_group_yesterday
    is ArticleDateGroupLabel.Weekday -> when (label.dayOfWeek) {
        DayOfWeek.MONDAY -> R.string.date_weekday_monday
        DayOfWeek.TUESDAY -> R.string.date_weekday_tuesday
        DayOfWeek.WEDNESDAY -> R.string.date_weekday_wednesday
        DayOfWeek.THURSDAY -> R.string.date_weekday_thursday
        DayOfWeek.FRIDAY -> R.string.date_weekday_friday
        DayOfWeek.SATURDAY -> R.string.date_weekday_saturday
        DayOfWeek.SUNDAY -> R.string.date_weekday_sunday
    }
}

@Composable
internal fun ArticleGroupRow(
    item: ArticleListItem,
    isFirst: Boolean,
    isLast: Boolean,
    onOpenArticle: (Long) -> Unit,
    zoneId: ZoneId,
) {
    val groupShape = MaterialTheme.shapes.medium
    val shape = when {
        isFirst && isLast -> groupShape
        isFirst -> groupShape.copy(
            bottomStart = CornerSize(0.dp),
            bottomEnd = CornerSize(0.dp),
        )
        isLast -> groupShape.copy(
            topStart = CornerSize(0.dp),
            topEnd = CornerSize(0.dp),
        )
        else -> RectangleShape
    }
    Column(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(
                top = if (isFirst) 4.dp else 0.dp,
                bottom = if (isLast) 4.dp else 0.dp,
            )
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        ArticleRow(
            item = item,
            onClick = { onOpenArticle(item.article.id) },
            zoneId = zoneId,
        )
        if (!isLast) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun ArticleRow(item: ArticleListItem, onClick: () -> Unit, zoneId: ZoneId) {
    val unread = !item.article.isRead
    val readStateLabel = stringResource(
        if (unread) R.string.article_unread else R.string.article_read,
    )

    ListItem(
        modifier = Modifier
            .clickable(
                onClick = onClick,
                role = Role.Button,
                onClickLabel = stringResource(R.string.action_open_article),
            )
            .semantics { stateDescription = readStateLabel },
        leadingContent = {
            Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                if (unread) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        },
        headlineContent = {
            Text(
                text = item.article.title ?: stringResource(R.string.article_untitled),
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp),
                fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        },
        supportingContent = {
            Text(
                text = stringResource(
                    R.string.article_list_meta,
                    item.feedName,
                    formatDateTime(item.article.publishedAt, zoneId),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
private fun LoadingState(label: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun EmptyState(
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    actionTag: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onAction,
            modifier = if (actionTag != null) Modifier.testTag(actionTag) else Modifier,
        ) {
            Text(actionLabel)
        }
    }
}

@Composable
private fun ErrorState(onRetry: () -> Unit) {
    EmptyState(
        title = stringResource(R.string.articles_error_title),
        description = stringResource(R.string.articles_error_description),
        actionLabel = stringResource(R.string.action_retry),
        onAction = onRetry,
    )
}

@Preview(showBackground = true)
@Composable
private fun ArticleListScreenPreview() {
    FeedbilTheme {
        ArticleListScreen(
            state = ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                articles = listOf(
                    ArticleListItem(
                        article = Article(
                            id = 1,
                            feedId = 1,
                            guid = null,
                            link = "https://example.com/one",
                            title = "First post",
                            description = null,
                            contentHtml = null,
                            author = null,
                            publishedAt = 1_800_000_000_000,
                        ),
                        feedName = "Kotlin Blog",
                    ),
                    ArticleListItem(
                        article = Article(
                            id = 2,
                            feedId = 2,
                            guid = null,
                            link = "https://example.com/two",
                            title = null,
                            description = null,
                            contentHtml = null,
                            author = null,
                            publishedAt = 1_799_900_000_000,
                            lastReadAt = 1_799_950_000_000,
                        ),
                        feedName = "Android Weekly",
                    ),
                ),
            ),
            onRefresh = {},
            onDismissFailure = {},
            onRetryLoad = {},
            onOpenFeeds = {},
            onAddFeed = {},
            onOpenArticle = {},
            onSelectFeed = {},
            onClearFilter = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ArticleListEmptyPreview() {
    FeedbilTheme {
        ArticleListScreen(
            state = ArticleListUiState(isLoading = false),
            onRefresh = {},
            onDismissFailure = {},
            onRetryLoad = {},
            onOpenFeeds = {},
            onAddFeed = {},
            onOpenArticle = {},
            onSelectFeed = {},
            onClearFilter = {},
        )
    }
}
