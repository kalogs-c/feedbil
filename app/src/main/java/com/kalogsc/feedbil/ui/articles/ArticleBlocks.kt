package com.kalogsc.feedbil.ui.articles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kalogsc.feedbil.R

/** Set by the podcast article screen; null means timestamps stay plain text. */
internal val LocalTimestampClick = compositionLocalOf<((Long) -> Unit)?> { null }

/**
 * Text block that turns annotated timestamps into seeks. A gesture detector is
 * used instead of link annotations so formatting and selection keep working;
 * tapping anywhere else falls through to normal text interaction.
 */
@Composable
private fun ArticleText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val onTimestampClick = LocalTimestampClick.current
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val annotations = text.getStringAnnotations(TIMESTAMP_ANNOTATION_TAG, 0, text.length)
    val displayText = if (annotations.isEmpty()) {
        text
    } else {
        // Colour alone must not be the only signal that text is interactive.
        val linkStyle = SpanStyle(
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
        )
        AnnotatedString.Builder(text).apply {
            annotations.forEach { addStyle(linkStyle, it.start, it.end) }
        }.toAnnotatedString()
    }
    val tapModifier = if (annotations.isNotEmpty() && onTimestampClick != null) {
        Modifier.pointerInput(onTimestampClick) {
            detectTapGestures { offset ->
                val result = layoutResult ?: return@detectTapGestures
                val position = result.getOffsetForPosition(offset)
                // A zero-width query misses a tap on the first digit because
                // getOffsetForPosition returns that character's start index.
                val annotation = text
                    .getStringAnnotations(
                        TIMESTAMP_ANNOTATION_TAG,
                        (position - 1).coerceAtLeast(0),
                        (position + 1).coerceAtMost(text.length),
                    )
                    .firstOrNull() ?: return@detectTapGestures
                val startMs = annotation.item.toLongOrNull() ?: return@detectTapGestures
                onTimestampClick(startMs)
            }
        }
    } else {
        Modifier
    }
    Text(
        text = displayText,
        style = style,
        modifier = modifier.then(tapModifier),
        onTextLayout = { layoutResult = it },
    )
}

/** Renders one parsed feed block. */
@Composable
internal fun ArticleBlockView(block: ArticleBlock, imageDescription: String) {
    when (block) {
        is ArticleBlock.Paragraph -> ArticleText(
            text = block.text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth(),
        )

        is ArticleBlock.Image -> AsyncImage(
            model = block.url,
            contentDescription = block.alt ?: imageDescription,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 1.dp)
                .clip(RoundedCornerShape(8.dp)),
        )

        is ArticleBlock.Heading -> {
            val style = when (block.level) {
                1 -> MaterialTheme.typography.headlineMedium
                2 -> MaterialTheme.typography.headlineSmall
                3 -> MaterialTheme.typography.titleLarge
                4 -> MaterialTheme.typography.titleMedium
                5 -> MaterialTheme.typography.titleSmall
                else -> MaterialTheme.typography.bodyLarge
            }
            ArticleText(
                text = block.text,
                style = style.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        is ArticleBlock.ListItem -> Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (block.ordered) {
                    stringResource(R.string.article_list_number, block.index)
                } else {
                    stringResource(R.string.article_list_bullet)
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.width(8.dp))
            ArticleText(
                text = block.text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
        }

        is ArticleBlock.Quote -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
        ) {
            ArticleText(
                text = block.text,
                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
            )
        }

        is ArticleBlock.Table -> ArticleTable(block)
    }
}

private const val MIN_COLUMN_WIDTH_DP = 112
private const val MAX_COLUMN_WIDTH_DP = 240

/**
 * Renders a feed table as aligned rows and columns. Column widths fill the
 * available space when possible; dense tables get a minimum column width and
 * scroll horizontally so text stays legible. `colspan`/`rowspan` are not
 * supported by the parser, so every cell occupies exactly one column.
 */
@Composable
private fun ArticleTable(table: ArticleBlock.Table) {
    val columnCount = table.rows.maxOfOrNull { it.cells.size } ?: 0
    if (columnCount == 0) return
    val headerCellDescriptionRes = R.string.article_table_header_cell
    val bodyCellDescriptionRes = R.string.article_table_body_cell

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columnWidth = (maxWidth / columnCount)
            .coerceIn(MIN_COLUMN_WIDTH_DP.dp, MAX_COLUMN_WIDTH_DP.dp)
        val tableWidth = columnWidth * columnCount

        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Column(modifier = Modifier.width(tableWidth)) {
                table.caption?.let { caption ->
                    ArticleText(
                        text = caption,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                table.rows.forEachIndexed { rowIndex, row ->
                    // All cells in a row share the tallest cell's height.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                    ) {
                        row.cells.forEachIndexed { columnIndex, cell ->
                            val isHeader = row.isHeader || cell.isHeader
                            val description = if (isHeader) {
                                stringResource(headerCellDescriptionRes, cell.text.text)
                            } else {
                                stringResource(
                                    bodyCellDescriptionRes,
                                    rowIndex + 1,
                                    columnIndex + 1,
                                    cell.text.text,
                                )
                            }
                            // A cell that contains a link keeps its child
                            // semantics so TalkBack can reach the link action.
                            val hasLink = cell.text.getLinkAnnotations(0, cell.text.length).isNotEmpty()
                            Box(
                                modifier = Modifier
                                    .width(columnWidth)
                                    .fillMaxHeight()
                                    .background(
                                        if (isHeader) MaterialTheme.colorScheme.surfaceVariant
                                        else MaterialTheme.colorScheme.surface,
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    .padding(8.dp)
                                    .semantics(mergeDescendants = true) {
                                        if (!hasLink) contentDescription = description
                                    },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                ArticleText(
                                    text = cell.text,
                                    style = if (isHeader) {
                                        MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                    } else {
                                        MaterialTheme.typography.bodyMedium
                                    },
                                )
                            }
                        }
                        repeat(columnCount - row.cells.size) {
                            Spacer(
                                Modifier
                                    .width(columnWidth)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            )
                        }
                    }
                }
            }
        }
    }
}
