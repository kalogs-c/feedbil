package com.kalogsc.feedbil.ui.articles

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleFilter
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.ui.appPluralString
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.hasHeading
import com.kalogsc.feedbil.ui.hasRole
import com.kalogsc.feedbil.ui.common.topBarMenuEdgeGap
import com.kalogsc.feedbil.ui.hasStateDescription
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import kotlin.math.abs
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** SDK 28 is required by Compose's Espresso idle strategy under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ArticleListScreenA11yTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun topBarActionsHaveAccessibleNames() {
        render(ArticleListUiState(isLoading = false, hasFeeds = true))

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_open_menu))
            .assertIsDisplayed()
        composeTestRule.onNode(
            hasStateDescription(appString(R.string.overflow_menu_collapsed)),
        ).assertIsDisplayed()
    }

    @Test
    fun topBarMenuOffersRefreshAction() {
        var refreshed = false
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                articles = listOf(article(id = 1, read = false)),
            ),
            onRefresh = { refreshed = true },
        )

        composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_open_menu))
            .performClick()
        composeTestRule.onNodeWithText(appString(R.string.action_refresh)).performClick()

        assertTrue(refreshed)
    }

    @Test
    fun refreshMenuItemIsDisabledWhileRefreshing() {
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                isRefreshing = true,
                articles = listOf(article(id = 1, read = false)),
            ),
        )

        composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_open_menu))
            .performClick()
        composeTestRule.onNodeWithText(appString(R.string.action_refresh)).assertIsNotEnabled()
    }

    @Test
    fun pullingDownTheListRefreshes() {
        var refreshed = false
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                articles = listOf(article(id = 1, read = false)),
            ),
            onRefresh = { refreshed = true },
        )

        composeTestRule.onNodeWithTag("article_pull_refresh").performTouchInput {
            down(Offset(center.x, top + 1))
            moveBy(Offset(0f, 24f)) // pass touch slop
            moveBy(Offset(0f, 600f)) // drag past the pull threshold
            up()
        }
        composeTestRule.waitForIdle()

        assertTrue(refreshed)
    }

    @Test
    fun topBarMenuOpensFeedsPage() {
        var feedsOpened = false
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            onOpenFeeds = { feedsOpened = true },
        )

        val menuButton = composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_open_menu))
        menuButton.performClick()

        menuButton.assert(hasStateDescription(appString(R.string.overflow_menu_expanded)))
        composeTestRule.onNodeWithText(appString(R.string.action_open_feeds))
            .assertIsDisplayed()
            .performClick()

        assertTrue(feedsOpened)
        menuButton.assert(hasStateDescription(appString(R.string.overflow_menu_collapsed)))
        composeTestRule.onNodeWithText(appString(R.string.action_open_feeds)).assertIsNotDisplayed()
    }

    @Test
    fun topBarMenuOpensTagsPageBelowFeeds() {
        var tagsOpened = false
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            onOpenTags = { tagsOpened = true },
        )

        val menuButton = composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_open_menu))
        menuButton.performClick()

        val feedsItem = composeTestRule.onNodeWithText(appString(R.string.action_open_feeds))
        val tagsItem = composeTestRule.onNodeWithText(appString(R.string.action_open_tags))
        tagsItem.assertIsDisplayed()
        assertTrue(tagsItem.getBoundsInRoot().top >= feedsItem.getBoundsInRoot().bottom)

        tagsItem.performClick()

        assertTrue(tagsOpened)
        tagsItem.assertIsNotDisplayed()
    }

    @Test
    fun topBarMenuOpensSettingsPageBelowTags() {
        var settingsOpened = false
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            onOpenSettings = { settingsOpened = true },
        )

        val menuButton = composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_open_menu))
        menuButton.performClick()

        val tagsItem = composeTestRule.onNodeWithText(appString(R.string.action_open_tags))
        val settingsItem = composeTestRule.onNodeWithText(appString(R.string.settings_title))
        settingsItem.assertIsDisplayed()
        assertTrue(settingsItem.getBoundsInRoot().top >= tagsItem.getBoundsInRoot().bottom)

        settingsItem.performClick()

        assertTrue(settingsOpened)
        settingsItem.assertIsNotDisplayed()
    }

    @Test
    fun topBarMenuIsWide() {
        render(ArticleListUiState(isLoading = false, hasFeeds = true))

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_open_menu))
            .performClick()

        val menuBounds = composeTestRule.onNodeWithText(appString(R.string.action_open_feeds))
            .getBoundsInRoot()
        val menuWidth = menuBounds.right - menuBounds.left

        assertTrue("menu width=$menuWidth", menuWidth >= 220.dp)
    }

    @Test
    fun topBarMenuEdgeGapMatchesWindowEdges() {
        assertEquals(
            8f,
            topBarMenuEdgeGap(300f, 12f, 320, LayoutDirection.Ltr),
            0.01f,
        )
        assertEquals(
            12f,
            topBarMenuEdgeGap(12f, 40f, 320, LayoutDirection.Rtl),
            0.01f,
        )
    }

    @Test
    fun drawerListsFeedsAndSelectsOne() {
        var selectedFeedId: Long? = null
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            feeds = listOf(feed(), feed(id = 2, name = "Feed Two")),
            onSelectFeed = { selectedFeedId = it },
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()
        composeTestRule.onNodeWithText(appString(R.string.filter_all_articles)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Feed One").assertIsDisplayed()
        composeTestRule.onNodeWithText("Feed Two").assertIsDisplayed().performClick()

        assertEquals(2L, selectedFeedId)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Feed Two").assertIsNotDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .assertIsFocused()
    }

    @Test
    fun selectedFeedIsMarkedInTheDrawer() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            feeds = listOf(feed(), feed(id = 2, name = "Feed Two")),
            activeFilter = ArticleFilter(feedId = 2),
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()
        composeTestRule.onNodeWithText("Feed Two").assertIsSelected()
        composeTestRule.onNodeWithText(appString(R.string.filter_all_articles)).assertIsNotSelected()
    }

    @Test
    fun selectedFeedIsStillMarkedWhenUnreadIsAlsoActive() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            feeds = listOf(feed(), feed(id = 2, name = "Feed Two")),
            activeFilter = ArticleFilter(feedId = 2, unreadOnly = true),
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()
        composeTestRule.onNodeWithText("Feed Two").assertIsSelected()
        composeTestRule.onNodeWithText(appString(R.string.filter_all_articles)).assertIsNotSelected()
    }

    @Test
    fun drawerIsNarrowAndItsListStartsBelowTheTopBar() {
        render(ArticleListUiState(isLoading = false, hasFeeds = true), feeds = listOf(feed()))

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()

        val rootBounds = composeTestRule.onRoot().getBoundsInRoot()
        val drawerBounds = composeTestRule.onNodeWithTag("filter_drawer").getBoundsInRoot()
        val screenWidth = rootBounds.right - rootBounds.left
        val drawerWidth = drawerBounds.right - drawerBounds.left
        assertTrue(abs((drawerWidth - screenWidth * 0.80f).value) <= 1f)

        val contentTop = composeTestRule.onNodeWithTag("article_list_content")
            .getBoundsInRoot().top
        val firstItemTop = composeTestRule.onNodeWithText(appString(R.string.filter_all_articles))
            .getBoundsInRoot().top
        assertTrue(abs((firstItemTop - contentTop).value) <= 8f)
    }

    @Test
    @Config(sdk = [28], qualifiers = "w600dp")
    fun drawerWidthIsCappedOnWideScreens() {
        render(ArticleListUiState(isLoading = false, hasFeeds = true), feeds = listOf(feed()))

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()

        val rootBounds = composeTestRule.onRoot().getBoundsInRoot()
        val drawerBounds = composeTestRule.onNodeWithTag("filter_drawer").getBoundsInRoot()
        val drawerWidth = drawerBounds.right - drawerBounds.left
        val screenWidth = rootBounds.right - rootBounds.left
        assertTrue(abs((drawerWidth - screenWidth * 0.80f).value) <= 1f)
        assertTrue(drawerWidth < screenWidth)
    }

    @Test
    fun drawerShowsAllFeedsWhenThereAreMany() {
        val feeds = (1..12).map { feed(id = it.toLong(), name = "Feed $it") }
        render(ArticleListUiState(isLoading = false, hasFeeds = true), feeds = feeds)

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()
        composeTestRule.onNodeWithText(appString(R.string.filter_all_articles)).assertIsDisplayed()
        feeds.forEach { composeTestRule.onNodeWithText(it.name).assertExists() }
    }

    @Test
    fun allArticlesItemClearsTheFilter() {
        var cleared = false
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            feeds = listOf(feed()),
            activeFilter = ArticleFilter(feedId = 1),
            onClearFilter = { cleared = true },
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()
        composeTestRule.onNodeWithText(appString(R.string.filter_all_articles))
            .assertIsDisplayed()
            .performClick()

        assertTrue(cleared)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(appString(R.string.filter_all_articles))
            .assertIsNotDisplayed()
    }

    @Test
    fun drawerShowsUnreadCountsForAllAndEachFeed() {
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                allArticles = listOf(
                    articleOfFeed(id = 1, feedId = 1),
                    articleOfFeed(id = 2, feedId = 1),
                    articleOfFeed(id = 3, feedId = 2),
                    articleOfFeed(id = 4, feedId = 1, read = true),
                ),
            ),
            feeds = listOf(feed(), feed(id = 2, name = "Feed Two")),
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()

        composeTestRule.onNodeWithTag("unread_badge_all", useUnmergedTree = true)
            .assert(hasText("3"))
        composeTestRule.onNodeWithTag("unread_badge_1", useUnmergedTree = true)
            .assert(hasText("2"))
        composeTestRule.onNodeWithTag("unread_badge_2", useUnmergedTree = true)
            .assert(hasText("1"))
        composeTestRule.onNodeWithContentDescription(
            appPluralString(R.plurals.filter_unread_count, 3, 3),
        ).assertIsDisplayed()
    }

    @Test
    fun badgesAreKeyedByFeedIdAndHideZeroCounts() {
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                allArticles = listOf(
                    articleOfFeed(id = 1, feedId = 1),
                    articleOfFeed(id = 2, feedId = 1),
                    articleOfFeed(id = 3, feedId = 2),
                    articleOfFeed(id = 4, feedId = 2),
                    articleOfFeed(id = 5, feedId = 3, read = true),
                ),
            ),
            feeds = listOf(
                feed(),
                feed(id = 2, name = "Feed Two"),
                feed(id = 3, name = "Feed Three"),
            ),
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()
        composeTestRule.onNodeWithTag("unread_badge_1", useUnmergedTree = true)
            .assert(hasText("2"))
        composeTestRule.onNodeWithTag("unread_badge_2", useUnmergedTree = true)
            .assert(hasText("2"))
        composeTestRule.onNodeWithTag("unread_badge_3", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("unread_badge_all", useUnmergedTree = true)
            .assert(hasText("4"))
    }

    @Test
    fun filterBannerIsHiddenWithoutAFilter() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            feeds = listOf(feed()),
        )

        composeTestRule.onNodeWithText(appString(R.string.action_show_all))
            .assertIsNotDisplayed()
    }

    @Test
    fun filterBannerCanBeCleared() {
        var cleared = false
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                articles = listOf(article(id = 1, read = false)),
            ),
            feeds = listOf(feed()),
            activeFilter = ArticleFilter(feedId = 1),
            onClearFilter = { cleared = true },
        )

        composeTestRule.onNodeWithText(appString(R.string.filter_active_label, "Feed One"))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_show_all))
            .assertIsDisplayed()
            .performClick()

        assertTrue(cleared)
    }

    @Test
    fun filterBannerHasAFallbackLabelForAnUnknownFeed() {
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                articles = listOf(article(id = 1, read = false)),
            ),
            activeFilter = ArticleFilter(feedId = 99),
        )

        composeTestRule.onNodeWithText(appString(R.string.filter_active_generic))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.action_show_all))
            .assertIsDisplayed()
    }

    @Test
    fun filterBannerIsShownBeforeTheFailureBanner() {
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                articles = listOf(article(id = 1, read = false)),
                refreshFailed = true,
            ),
            feeds = listOf(feed()),
            activeFilter = ArticleFilter(feedId = 1),
        )

        val filterBanner = composeTestRule
            .onNodeWithText(appString(R.string.filter_active_label, "Feed One"))
            .getBoundsInRoot()
        val failureBanner = composeTestRule
            .onNodeWithText(appString(R.string.refresh_failed_generic))
            .getBoundsInRoot()

        assertTrue(filterBanner.bottom <= failureBanner.top)
    }

    @Test
    fun filteredEmptyStateOffersClearAction() {
        var cleared = false
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                allArticles = listOf(article(id = 1, read = false)),
                articles = emptyList(),
            ),
            feeds = listOf(feed()),
            activeFilter = ArticleFilter(feedId = 1),
            onClearFilter = { cleared = true },
        )

        composeTestRule.onNodeWithText(appString(R.string.filter_empty_title)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(appString(R.string.action_show_all))
            .assertCountEquals(2)
        composeTestRule.onNodeWithTag("filter_empty_show_all").performClick()

        assertTrue(cleared)
    }

    @Test
    fun filteredEmptyStateIsShownWhenNothingIsStored() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            feeds = listOf(feed()),
            activeFilter = ArticleFilter(feedId = 1),
        )

        composeTestRule.onNodeWithText(appString(R.string.filter_empty_title)).assertIsDisplayed()
    }

    @Test
    fun refreshingProgressHasAccessibleName() {
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                isRefreshing = true,
                articles = listOf(article(id = 1, read = false)),
            ),
        )

        // The linear bar announces the refresh state while the list is visible.
        composeTestRule.onAllNodesWithContentDescription(appString(R.string.articles_refreshing))
            .assertCountEquals(1)
    }

    @Test
    fun articleRowsExposeButtonRoleAndReadState() {
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                articles = listOf(
                    article(id = 1, read = false),
                    article(id = 2, read = true),
                ),
            ),
        )

        composeTestRule.onNode(
            hasRole(Role.Button) and hasStateDescription(appString(R.string.article_unread)),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasRole(Role.Button) and hasStateDescription(appString(R.string.article_read)),
        ).assertIsDisplayed()
    }

    @Test
    fun articleRowsInTheSameDateGroupOpenTheirOwnArticle() {
        var openedId: Long? = null
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                articles = listOf(
                    article(id = 1, read = false),
                    article(id = 2, read = true),
                ),
            ),
            onOpenArticle = { openedId = it },
        )

        composeTestRule.onNodeWithText("Title 2").performClick()

        assertEquals(2L, openedId)
    }

    @Test
    fun dateGroupHeadersAreDisplayed() {
        val now = Instant.parse("2026-11-17T12:00:00Z") // Tuesday
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                articles = listOf(
                    article(id = 1, read = false, publishedAt = now.toEpochMilli()),
                    article(
                        id = 2,
                        read = false,
                        publishedAt = now.minus(1, ChronoUnit.DAYS).toEpochMilli(),
                    ),
                    article(
                        id = 3,
                        read = false,
                        publishedAt = now.minus(3, ChronoUnit.DAYS).toEpochMilli(),
                    ),
                ),
            ),
            now = now,
            zoneId = ZoneOffset.UTC,
        )

        listOf(
            R.string.date_group_today,
            R.string.date_group_yesterday,
            R.string.date_weekday_saturday,
        ).forEach { label ->
            composeTestRule.onNode(hasHeading() and hasText(appString(label))).assertIsDisplayed()
        }
    }

    @Test
    fun dateGroupsUpdateWhenTheLocalDateChanges() {
        val initialNow = Instant.parse("2026-11-17T12:00:00Z")
        val now = mutableStateOf(initialNow)
        val state = ArticleListUiState(
            isLoading = false,
            hasFeeds = true,
            articles = listOf(article(id = 1, read = false, publishedAt = initialNow.toEpochMilli())),
        )
        composeTestRule.setContent {
            FeedbilTheme {
                ArticleListScreen(
                    state = state,
                    onRefresh = {},
                    onDismissFailure = {},
                    onRetryLoad = {},
                    onOpenFeeds = {},
                    onAddFeed = {},
                    onOpenArticle = {},
                    onSelectFeed = {},
                    onClearFilter = {},
                    now = now.value,
                    zoneId = ZoneOffset.UTC,
                )
            }
        }
        composeTestRule.onNode(
            hasHeading() and hasText(appString(R.string.date_group_today)),
        ).assertIsDisplayed()

        now.value = initialNow.plus(1, ChronoUnit.DAYS)
        composeTestRule.waitForIdle()

        composeTestRule.onNode(
            hasHeading() and hasText(appString(R.string.date_group_yesterday)),
        ).assertIsDisplayed()
        composeTestRule.onNode(
            hasHeading() and hasText(appString(R.string.date_group_today)),
        ).assertDoesNotExist()
    }

    @Test
    fun loadingStateIsLabelled() {
        render(ArticleListUiState(isLoading = true))

        composeTestRule.onNodeWithText(appString(R.string.articles_loading)).assertIsDisplayed()
    }

    @Test
    fun emptyStateIsLabelled() {
        render(ArticleListUiState(isLoading = false, hasFeeds = false))

        composeTestRule.onNodeWithText(appString(R.string.feed_list_empty_title))
            .assertIsDisplayed()
    }

    @Test
    fun errorStateIsLabelled() {
        render(ArticleListUiState(isLoading = false, loadFailed = true))

        composeTestRule.onNodeWithText(appString(R.string.articles_error_title)).assertIsDisplayed()
    }

    private fun render(
        state: ArticleListUiState,
        now: Instant = Instant.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        feeds: List<Feed> = emptyList(),
        tags: List<Tag> = emptyList(),
        tagsExpanded: Boolean = false,
        activeFilter: ArticleFilter = ArticleFilter.All,
        onRefresh: () -> Unit = {},
        onOpenArticle: (Long) -> Unit = {},
        onOpenFeeds: () -> Unit = {},
        onOpenTags: () -> Unit = {},
        onOpenSettings: () -> Unit = {},
        onSelectFeed: (Long) -> Unit = {},
        onClearFilter: () -> Unit = {},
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
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                ArticleListScreen(
                    state = state.copy(
                        feeds = feeds,
                        tags = tags,
                        tagsExpanded = tagsExpanded,
                        activeFilter = activeFilter,
                    ),
                    onRefresh = onRefresh,
                    onDismissFailure = {},
                    onRetryLoad = {},
                    onOpenFeeds = onOpenFeeds,
                    onOpenTags = onOpenTags,
                    onOpenSettings = onOpenSettings,
                    onAddFeed = {},
                    onOpenArticle = onOpenArticle,
                    onSelectFeed = onSelectFeed,
                    onClearFilter = onClearFilter,
                    onToggleTagsExpanded = onToggleTagsExpanded,
                    onToggleTag = onToggleTag,
                    onToggleUnread = onToggleUnread,
                    onOpenSearch = onOpenSearch,
                    onCloseSearch = onCloseSearch,
                    onSearchQueryChange = onSearchQueryChange,
                    embeddingState = embeddingState,
                    showSearchModelPrompt = showSearchModelPrompt,
                    onDownloadSearchModel = onDownloadSearchModel,
                    onCancelSearchModelDownload = onCancelSearchModelDownload,
                    onDismissSearchModelPrompt = onDismissSearchModelPrompt,
                    now = now,
                    zoneId = zoneId,
                )
            }
        }
    }

    private fun tag(id: Long = 1, name: String = "Tech") = Tag(
        id = id,
        name = name,
        colorHex = "#EF767A",
    )

    @Test
    fun collapsedTagFilterHasNoPanelAndTheButtonReportsClicks() {
        var toggles = 0
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            tags = listOf(tag()),
            onToggleTagsExpanded = { toggles++ },
        )

        val button = composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_filter_by_tags))
        button.assertIsDisplayed()
        button.assert(hasStateDescription(appString(R.string.tag_filter_collapsed)))
        composeTestRule.onNodeWithTag("tag_filter_panel").assertIsNotDisplayed()

        button.performClick()

        assertEquals(1, toggles)
    }

    @Test
    fun expandedTagFilterShowsThePanelAndItsState() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            tags = listOf(tag()),
            tagsExpanded = true,
        )

        composeTestRule.onNodeWithTag("tag_filter_panel").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tech").assertIsDisplayed()
        composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_filter_by_tags))
            .assert(hasStateDescription(appString(R.string.tag_filter_expanded)))
    }

    @Test
    fun tagChipsInTheAccordionReportTogglesAndSelection() {
        var toggled: Long? = null
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            tags = listOf(tag(), tag(2, "News")),
            tagsExpanded = true,
            activeFilter = ArticleFilter(tagIds = setOf(1L)),
            onToggleTag = { toggled = it },
        )

        composeTestRule.onNodeWithText("Tech").assertIsDisplayed()
        composeTestRule.onNodeWithText("News").assertIsDisplayed()
        composeTestRule.onNode(hasStateDescription(appString(R.string.tag_selected)))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("News").performClick()

        assertEquals(2L, toggled)
    }

    @Test
    fun tagFilterBannerAndEmptyStateAreShown() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            tags = listOf(tag()),
            activeFilter = ArticleFilter(tagIds = setOf(1L)),
        )

        composeTestRule.onNodeWithText(
            appPluralString(R.plurals.filter_active_tags, 1, 1),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.filter_tag_empty_title))
            .assertIsDisplayed()
    }

    @Test
    fun unreadChipIsFirstInThePanelAndReportsClicks() {
        var clicks = 0
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            tags = listOf(tag()),
            tagsExpanded = true,
            onToggleUnread = { clicks++ },
        )

        val unread = composeTestRule.onNodeWithText(appString(R.string.unread_filter_chip_label))
        unread.assertIsDisplayed()
        val tech = composeTestRule.onNodeWithText("Tech")
        assertTrue(unread.getBoundsInRoot().left < tech.getBoundsInRoot().left)
        composeTestRule.onNode(
            hasText(appString(R.string.unread_filter_chip_label)) and
                hasStateDescription(appString(R.string.tag_not_selected)),
        ).assertIsDisplayed()

        unread.performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun unreadChipIsShownEvenWhenThereAreNoTags() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            tagsExpanded = true,
            activeFilter = ArticleFilter(unreadOnly = true),
        )

        composeTestRule.onNode(
            hasText(appString(R.string.unread_filter_chip_label)) and
                hasStateDescription(appString(R.string.tag_selected)),
        ).assertIsDisplayed()
    }

    @Test
    fun unreadFilterBannerAndEmptyStateAreShown() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            activeFilter = ArticleFilter(unreadOnly = true),
        )

        composeTestRule.onNodeWithText(appString(R.string.filter_active_unread)).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.filter_unread_empty_title))
            .assertIsDisplayed()
    }

    @Test
    fun feedAndUnreadHaveTheirOwnBannerAndEmptyState() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            feeds = listOf(feed()),
            activeFilter = ArticleFilter(feedId = 1, unreadOnly = true),
        )

        composeTestRule.onNodeWithText(
            appString(R.string.filter_active_feed_unread, "Feed One"),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.filter_feed_unread_empty_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("feed_unread_filter_empty_show_all").assertIsDisplayed()
    }

    @Test
    fun unreadAndTagsHaveTheirOwnEmptyState() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            activeFilter = ArticleFilter(tagIds = setOf(1L), unreadOnly = true),
        )

        composeTestRule.onNodeWithText(appString(R.string.filter_unread_tags_empty_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("unread_tags_filter_empty_show_all").assertIsDisplayed()
    }

    @Test
    fun unreadAndTagsShareOneBannerLabel() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            activeFilter = ArticleFilter(tagIds = setOf(1L), unreadOnly = true),
        )

        composeTestRule.onNodeWithText(
            appPluralString(R.plurals.filter_active_unread_tags, 1, 1),
        ).assertIsDisplayed()
    }

    private fun feed(id: Long = 1, name: String = "Feed One") = Feed(
        id = id,
        name = name,
        url = "https://example.com/$id",
        addedAt = id,
    )

    private fun articleOfFeed(id: Long, feedId: Long, read: Boolean = false) = ArticleListItem(
        article = Article(
            id = id,
            feedId = feedId,
            guid = null,
            link = "https://example.com/$id",
            title = "Title $id",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = id,
            lastReadAt = if (read) id else null,
        ),
        feedName = "Feed $feedId",
    )

    @Test
    fun searchActionOpensSearchMode() {
        var opened = false
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            onOpenSearch = { opened = true },
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_search))
            .assertIsDisplayed()
            .performClick()

        assertTrue(opened)
    }

    @Test
    fun activeSearchShowsTheFieldAndACloseAction() {
        var closed = false
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                search = ArticleSearchUiState(isActive = true),
            ),
            onCloseSearch = { closed = true },
        )

        composeTestRule.onNodeWithTag("article_search_field")
            .assertIsDisplayed()
            .assert(hasContentDescription(appString(R.string.search_field_label)))
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_close_search))
            .performClick()

        assertTrue(closed)
    }

    @Test
    fun searchResultsOpenAnArticleAndExposeTheSemanticProgress() {
        var opened: Long? = null
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                search = ArticleSearchUiState(
                    isActive = true,
                    query = "juros",
                    results = listOf(article(id = 7, read = false)),
                    isSemanticLoading = true,
                ),
            ),
            onOpenArticle = { opened = it },
        )

        composeTestRule.onNodeWithTag("article_search_results").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.search_semantic_loading))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Title 7").performClick()

        assertEquals(7L, opened)
    }

    @Test
    fun searchOffersTheModelOnceAndCanBeDismissed() {
        var downloaded = false
        var dismissed = false
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                search = ArticleSearchUiState(isActive = true, query = "juros"),
            ),
            embeddingState = ModelState.NotDownloaded,
            onDownloadSearchModel = { downloaded = true },
            onDismissSearchModelPrompt = { dismissed = true },
        )

        composeTestRule.onNodeWithText(appString(R.string.search_model_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(appString(R.string.search_model_download))
            .performClick()
        assertTrue(downloaded)

        composeTestRule.onNodeWithText(appString(R.string.search_model_not_now))
            .performClick()
        assertTrue(dismissed)
    }

    @Test
    fun dismissedSearchPromptIsNotRendered() {
        render(
            ArticleListUiState(
                isLoading = false,
                hasFeeds = true,
                search = ArticleSearchUiState(isActive = true, query = "juros"),
            ),
            showSearchModelPrompt = false,
        )

        composeTestRule.onAllNodesWithText(appString(R.string.search_model_title))
            .assertCountEquals(0)
    }

    private fun article(
        id: Long,
        read: Boolean,
        publishedAt: Long = 1_800_000_000_000,
    ) = ArticleListItem(
        article = Article(
            id = id,
            feedId = 1,
            guid = null,
            link = "https://example.com/$id",
            title = "Title $id",
            description = null,
            contentHtml = null,
            author = null,
            publishedAt = publishedAt,
            lastReadAt = if (read) 1_800_000_000_000 else null,
        ),
        feedName = "Feed",
    )
}
