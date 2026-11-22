package com.kalogsc.feedbil.ui.articles

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.ArticleFilter
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.domain.model.Feed
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.hasHeading
import com.kalogsc.feedbil.ui.hasRole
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

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_refresh))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(appString(R.string.action_open_menu))
            .assertIsDisplayed()
        composeTestRule.onNode(
            hasStateDescription(appString(R.string.navigation_menu_collapsed)),
        ).assertIsDisplayed()
    }

    @Test
    fun navigationMenuOpensFeedsPage() {
        var feedsOpened = false
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            onOpenFeeds = { feedsOpened = true },
        )

        val menuButton = composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_open_menu))
        menuButton.performClick()

        menuButton.assert(hasStateDescription(appString(R.string.navigation_menu_expanded)))
        composeTestRule.onNodeWithText(appString(R.string.action_open_feeds))
            .assertIsDisplayed()
            .performClick()

        assertTrue(feedsOpened)
        menuButton.assert(hasStateDescription(appString(R.string.navigation_menu_collapsed)))
        composeTestRule.onNodeWithText(appString(R.string.action_open_feeds)).assertIsNotDisplayed()
    }

    @Test
    fun filterMenuListsFeedsAndSelectsOne() {
        var selectedFeedId: Long? = null
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            feeds = listOf(feed(), feed(id = 2, name = "Feed Two")),
            onSelectFeed = { selectedFeedId = it },
        )

        val filterButton = composeTestRule
            .onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
        filterButton.assertIsDisplayed()
        filterButton.performClick()

        filterButton.assert(hasStateDescription(appString(R.string.filter_menu_expanded)))
        composeTestRule.onNodeWithText("Feed One").assertIsDisplayed()
        composeTestRule.onNodeWithText("Feed Two").assertIsDisplayed().performClick()

        assertEquals(2L, selectedFeedId)
        filterButton.assert(hasStateDescription(appString(R.string.filter_menu_collapsed)))
    }

    @Test
    fun selectedFeedIsMarkedInTheMenu() {
        render(
            ArticleListUiState(isLoading = false, hasFeeds = true),
            feeds = listOf(feed(), feed(id = 2, name = "Feed Two")),
            activeFilter = ArticleFilter.ByFeed(2),
        )

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()
        composeTestRule.onNodeWithText("Feed Two")
            .assert(hasStateDescription(appString(R.string.filter_feed_selected)))
    }

    @Test
    fun filterMenuShowsAllFeedsWhenThereAreMany() {
        val feeds = (1..12).map { feed(id = it.toLong(), name = "Feed $it") }
        render(ArticleListUiState(isLoading = false, hasFeeds = true), feeds = feeds)

        composeTestRule.onNodeWithContentDescription(appString(R.string.action_filter_by_feed))
            .performClick()
        feeds.forEach { composeTestRule.onNodeWithText(it.name).assertExists() }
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
            activeFilter = ArticleFilter.ByFeed(1),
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
            activeFilter = ArticleFilter.ByFeed(99),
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
            activeFilter = ArticleFilter.ByFeed(1),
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
            activeFilter = ArticleFilter.ByFeed(1),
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
            activeFilter = ArticleFilter.ByFeed(1),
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

        // The top-bar spinner and the linear bar both announce the same state.
        composeTestRule.onAllNodesWithContentDescription(appString(R.string.articles_refreshing))
            .assertCountEquals(2)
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
    fun loadingStateIsLabelled() {
        render(ArticleListUiState(isLoading = true))

        composeTestRule.onNodeWithText(appString(R.string.articles_loading)).assertIsDisplayed()
    }

    @Test
    fun emptyStateIsLabelled() {
        render(ArticleListUiState(isLoading = false, hasFeeds = false))

        composeTestRule.onNodeWithText(appString(R.string.feed_list_empty_title)).assertIsDisplayed()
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
        activeFilter: ArticleFilter = ArticleFilter.All,
        onOpenFeeds: () -> Unit = {},
        onSelectFeed: (Long) -> Unit = {},
        onClearFilter: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            FeedbilTheme {
                ArticleListScreen(
                    state = state.copy(feeds = feeds, activeFilter = activeFilter),
                    onRefresh = {},
                    onDismissFailure = {},
                    onRetryLoad = {},
                    onOpenFeeds = onOpenFeeds,
                    onAddFeed = {},
                    onOpenArticle = {},
                    onSelectFeed = onSelectFeed,
                    onClearFilter = onClearFilter,
                    now = now,
                    zoneId = zoneId,
                )
            }
        }
    }

    private fun feed(id: Long = 1, name: String = "Feed One") = Feed(
        id = id,
        name = name,
        url = "https://example.com/$id",
        addedAt = id,
    )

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
