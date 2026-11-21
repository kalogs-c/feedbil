package com.kalogsc.feedbil.ui.articles

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ui.appString
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SDK 28 is required by Compose's Espresso idle strategy under Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ArticleBlocksTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tableCellsHaveAccessibleDescriptions() {
        val table = ArticleContentFormatter.parse(
            """<table><caption>Results</caption>""" +
                """<tr><th>Header</th></tr><tr><td>Cell</td></tr></table>""",
        ).single() as ArticleBlock.Table
        composeTestRule.setContent {
            FeedbilTheme { ArticleBlockView(table, imageDescription = "image") }
        }

        composeTestRule.onNodeWithText("Results").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            appString(R.string.article_table_header_cell, "Header"),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            appString(R.string.article_table_body_cell, 2, 1, "Cell"),
        ).assertIsDisplayed()
    }

    @Test
    fun raggedTableRendersAllColumns() {
        val table = ArticleContentFormatter.parse(
            """<table><tr><th>A</th><th>B</th></tr><tr><td>Only</td></tr></table>""",
        ).single() as ArticleBlock.Table
        composeTestRule.setContent {
            FeedbilTheme { ArticleBlockView(table, imageDescription = "image") }
        }

        composeTestRule.onNodeWithText("A").assertIsDisplayed()
        composeTestRule.onNodeWithText("B").assertIsDisplayed()
        composeTestRule.onNodeWithText("Only").assertIsDisplayed()
    }

    @Test
    fun cellsInARowShareTheSameHeight() {
        val shortText = "Short"
        val longText = "This is a long sentence that wraps over several lines in the narrow column. "
            .repeat(3).trim()
        val table = ArticleContentFormatter.parse(
            "<table><tr><td>$shortText</td><td>$longText</td></tr></table>",
        ).single() as ArticleBlock.Table
        composeTestRule.setContent {
            Box(modifier = Modifier.width(320.dp)) {
                FeedbilTheme { ArticleBlockView(table, imageDescription = "image") }
            }
        }

        val shortCell = composeTestRule.onNodeWithContentDescription(
            appString(R.string.article_table_body_cell, 1, 1, shortText),
        ).getBoundsInRoot()
        val longCell = composeTestRule.onNodeWithContentDescription(
            appString(R.string.article_table_body_cell, 1, 2, longText),
        ).getBoundsInRoot()

        val shortHeight = (shortCell.bottom - shortCell.top).value
        val longHeight = (longCell.bottom - longCell.top).value
        assertTrue(shortHeight > 0f)
        assertEquals("cells in a row must match the tallest cell", longHeight, shortHeight, 0.5f)
        // Without a bounded row height, fillMaxHeight makes cells fill the
        // whole scrolling area (~454.dp under Robolectric) instead of the
        // tallest text's natural height (~150.dp); 300.dp separates the two.
        assertTrue("cells should match the tallest text, not the screen", shortHeight < 300f)
    }

    @Test
    fun headingsListsAndQuotesAreRendered() {
        val blocks = ArticleContentFormatter.parse(
            "<h2>Heading</h2><ul><li>Item</li></ul><blockquote>Quote</blockquote>",
        )
        composeTestRule.setContent {
            FeedbilTheme { blocks.forEach { ArticleBlockView(it, imageDescription = "image") } }
        }

        composeTestRule.onNodeWithText("Heading").assertIsDisplayed()
        composeTestRule.onNodeWithText("Item").assertIsDisplayed()
        composeTestRule.onNodeWithText("Quote").assertIsDisplayed()
    }
}
