package com.kalogsc.feedbil.ui.articles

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
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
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
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.FeedRefreshError
import com.kalogsc.feedbil.data.FeedRefreshFailure
import com.kalogsc.feedbil.data.remote.FeedFetchResult
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleFilter
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.ui.common.ArticleDateGroup
import com.kalogsc.feedbil.ui.common.ArticleDateGroupLabel
import com.kalogsc.feedbil.ui.common.ArticleUnreadCounts
import com.kalogsc.feedbil.ui.common.countUnreadArticles
import com.kalogsc.feedbil.ui.common.groupArticlesByDate
import com.kalogsc.feedbil.ui.common.formatDateTime
import com.kalogsc.feedbil.ui.common.TagChipGrid
import com.kalogsc.feedbil.ui.common.UnreadChip
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

private const val DRAWER_WIDTH_FRACTION = 0.80f

/** Standard small TopAppBar height; aligns the drawer list with the article list. */
private val TOP_APP_BAR_HEIGHT = 64.dp

/** Keeps the navigation menu wider than its text content. */
private val NAVIGATION_MENU_MIN_WIDTH = 220.dp
private val NAVIGATION_MENU_MAX_WIDTH = 280.dp

@Composable
fun ArticleListRoute(
    viewModel: ArticleListViewModel,
    onOpenFeeds: () -> Unit,
    onOpenTags: () -> Unit,
    onAddFeed: () -> Unit,
    onOpenArticle: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ArticleListScreen(
        state = state,
        onRefresh = viewModel::refresh,
        onDismissFailure = viewModel::dismissRefreshFailure,
        onRetryLoad = viewModel::retryLoad,
        onOpenFeeds = onOpenFeeds,
        onOpenTags = onOpenTags,
        onAddFeed = onAddFeed,
        onOpenArticle = onOpenArticle,
        onSelectFeed = viewModel::selectFeed,
        onClearFilter = viewModel::clearFilter,
        onToggleTagsExpanded = viewModel::toggleTagsExpanded,
        onToggleTag = viewModel::toggleTag,
        onToggleUnread = viewModel::toggleUnread,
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
    onAddFeed: () -> Unit,
    onOpenArticle: (Long) -> Unit,
    onSelectFeed: (Long) -> Unit,
    onClearFilter: () -> Unit,
    onToggleTagsExpanded: () -> Unit = {},
    onToggleTag: (Long) -> Unit = {},
    onToggleUnread: () -> Unit = {},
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
    val drawerScope = rememberCoroutineScope()
    val hamburgerFocus = remember { FocusRequester() }
    var drawerSessionOpened by remember { mutableStateOf(false) }
    val closeDrawer = { drawerScope.launch { drawerState.close() } }
    val unreadCounts = countUnreadArticles(state.allArticles)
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
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = { drawerScope.launch { drawerState.open() } },
                            modifier = Modifier.focusRequester(hamburgerFocus),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = stringResource(R.string.action_filter_by_feed),
                            )
                        }
                    },
                    title = { Text(stringResource(R.string.articles_title)) },
                    actions = {
                        IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                            if (state.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .semantics { contentDescription = refreshingLabel },
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.action_refresh),
                                )
                            }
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
                        NavigationMenu(
                            onOpenFeeds = onOpenFeeds,
                            onOpenTags = onOpenTags,
                        )
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .testTag("article_list_content"),
            ) {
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

                    state.articles.isEmpty() && failureMessage != null -> ErrorState(onRetry = onRefresh)

                    state.articles.isEmpty() -> when {
                        activeFilter.feedId != null && activeFilter.unreadOnly ->
                            FilterEmptyState(
                                title = stringResource(R.string.filter_feed_unread_empty_title),
                                description = stringResource(R.string.filter_feed_unread_empty_description),
                                actionTag = "feed_unread_filter_empty_show_all",
                                onShowAll = onClearFilter,
                            )

                        activeFilter.feedId != null ->
                            FilterEmptyState(
                                title = stringResource(R.string.filter_empty_title),
                                description = stringResource(R.string.filter_empty_description),
                                actionTag = "filter_empty_show_all",
                                onShowAll = onClearFilter,
                            )

                        activeFilter.unreadOnly && activeFilter.tagIds.isNotEmpty() ->
                            FilterEmptyState(
                                title = stringResource(R.string.filter_unread_tags_empty_title),
                                description = stringResource(R.string.filter_unread_tags_empty_description),
                                actionTag = "unread_tags_filter_empty_show_all",
                                onShowAll = onClearFilter,
                            )

                        activeFilter.unreadOnly ->
                            FilterEmptyState(
                                title = stringResource(R.string.filter_unread_empty_title),
                                description = stringResource(R.string.filter_unread_empty_description),
                                actionTag = "unread_filter_empty_show_all",
                                onShowAll = onClearFilter,
                            )

                        activeFilter.tagIds.isNotEmpty() ->
                            FilterEmptyState(
                                title = stringResource(R.string.filter_tag_empty_title),
                                description = stringResource(R.string.filter_tag_empty_description),
                                actionTag = "tag_filter_empty_show_all",
                                onShowAll = onClearFilter,
                            )

                        else -> EmptyState(
                            title = stringResource(R.string.articles_empty_title),
                            description = stringResource(R.string.articles_empty_description),
                            actionLabel = stringResource(R.string.action_refresh),
                            onAction = onRefresh,
                        )
                    }

                    else -> ArticleList(
                        articles = state.articles,
                        onOpenArticle = onOpenArticle,
                        now = now,
                        zoneId = zoneId,
                    )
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

/**
 * Distance between the menu anchor's trailing edge and the window edge, in pixels. Material 3
 * aligns a dropdown's trailing edge with its anchor, so this gap is used as the menu offset to
 * make the menu end at the screen edge instead. Material 3 adds a positive offset in LTR and
 * subtracts it in RTL, so returning the left-side gap as well keeps both directions aligned.
 */
internal fun navigationMenuEdgeGap(
    anchorLeft: Float,
    anchorWidth: Float,
    windowWidth: Int,
    layoutDirection: LayoutDirection,
): Float =
    if (layoutDirection == LayoutDirection.Ltr) {
        windowWidth - anchorLeft - anchorWidth
    } else {
        anchorLeft
    }

@Composable
private fun NavigationMenu(
    onOpenFeeds: () -> Unit,
    onOpenTags: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // Zero until the anchor is laid out; a click can only happen after that.
    var edgeGap by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val menuStateLabel = stringResource(
        if (expanded) R.string.navigation_menu_expanded else R.string.navigation_menu_collapsed,
    )
    // The popup anchors to the nearest layout node, so measure this Box, not the button.
    Box(
        modifier = Modifier.onGloballyPositioned { coordinates ->
            val gap = navigationMenuEdgeGap(
                anchorLeft = coordinates.positionInWindow().x,
                anchorWidth = coordinates.size.width.toFloat(),
                windowWidth = windowWidth,
                layoutDirection = layoutDirection,
            )
            edgeGap = with(density) { gap.toDp() }
        },
    ) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.semantics { stateDescription = menuStateLabel },
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.action_open_menu),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.requiredWidthIn(
                min = NAVIGATION_MENU_MIN_WIDTH,
                max = NAVIGATION_MENU_MAX_WIDTH,
            ),
            offset = DpOffset(x = edgeGap, y = 0.dp),
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_open_feeds)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_rss_feed),
                        contentDescription = null,
                    )
                },
                onClick = {
                    expanded = false
                    onOpenFeeds()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_open_tags)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_tag),
                        contentDescription = null,
                    )
                },
                onClick = {
                    expanded = false
                    onOpenTags()
                },
            )
        }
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
    val groups = groupArticlesByDate(articles, now, zoneId)
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        groups.forEach { group ->
            stickyHeader(key = "header_${group.date}") {
                ArticleDateHeader(label = group.label)
            }
            item(key = "group_${group.date}") {
                ArticleGroupCard(
                    group = group,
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
private fun ArticleGroupCard(
    group: ArticleDateGroup,
    onOpenArticle: (Long) -> Unit,
    zoneId: ZoneId,
) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            group.articles.forEachIndexed { index, item ->
                ArticleRow(
                    item = item,
                    onClick = { onOpenArticle(item.article.id) },
                    zoneId = zoneId,
                )
                if (index < group.articles.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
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
