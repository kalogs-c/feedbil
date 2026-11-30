package com.kalogsc.feedbil.ui.articles

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The hamburger remains responsive during a destination transition. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ArticleListScreenLifecycleTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `hamburger tap opens drawer before the destination is resumed`() {
        val lifecycleOwner = TestLifecycleOwner()
        lifecycleOwner.lifecycle.currentState = Lifecycle.State.STARTED

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                FeedbilTheme {
                    ArticleListScreen(
                        state = ArticleListUiState(isLoading = false, hasFeeds = true),
                        onRefresh = {},
                        onDismissFailure = {},
                        onRetryLoad = {},
                        onOpenFeeds = {},
                        onOpenTags = {},
                        onOpenSettings = {},
                        onAddFeed = {},
                        onOpenArticle = {},
                        onSelectFeed = {},
                        onClearFilter = {},
                    )
                }
            }
        }

        val hamburger = composeTestRule.onNodeWithContentDescription(
            appString(R.string.action_filter_by_feed),
        )
        hamburger.performClick()
        composeTestRule.onNodeWithText(appString(R.string.filter_all_articles))
            .assertIsDisplayed()
    }

    private class TestLifecycleOwner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }
}
