package com.kalogsc.feedbil.ui.articles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.domain.model.ArticleListItem
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import java.time.ZoneId

/**
 * Top bar shown while search is active. It replaces the regular title/actions so
 * the field owns the full width and Back closes search instead of navigating.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArticleSearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val fieldLabel = stringResource(R.string.search_field_label)

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_close_search),
                )
            }
        },

        title = {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("article_search_field")
                    .semantics { contentDescription = fieldLabel },
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_clear_search),
                            )
                        }
                    }
                } else {
                    null
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        },
    )
}

/**
 * Search mode content: an optional model offer, the semantic progress line and
 * the ranked flat list. Text results are already present when progress starts.
 */
@Composable
internal fun ArticleSearchContent(
    state: ArticleSearchUiState,
    embeddingState: ModelState,
    showModelPrompt: Boolean,
    onDownloadModel: () -> Unit,
    onCancelModelDownload: () -> Unit,
    onDismissModelPrompt: () -> Unit,
    onOpenArticle: (Long) -> Unit,
    zoneId: ZoneId,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        when {
            embeddingState is ModelState.Downloading -> SearchDownloadBanner(
                state = embeddingState,
                onCancel = onCancelModelDownload,
            )

            state.query.isNotBlank() &&
                showModelPrompt &&
                embeddingState !is ModelState.Ready -> SearchModelPrompt(
                failed = embeddingState is ModelState.Failed,
                onDownload = onDownloadModel,
                onDismiss = onDismissModelPrompt,
            )
        }

        if (state.isSemanticLoading) {
            val loadingLabel = stringResource(R.string.search_semantic_loading)
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = loadingLabel
                        liveRegion = LiveRegionMode.Polite
                    }
                    .testTag("article_search_progress"),
            )
        }

        when {
            state.query.isBlank() -> SearchMessage(
                title = stringResource(R.string.search_start_title),
                description = stringResource(R.string.search_start_description),
            )

            state.results.isEmpty() && !state.isSemanticLoading -> SearchMessage(
                title = stringResource(R.string.search_empty_title),
                description = stringResource(R.string.search_empty_description),
            )

            state.results.isNotEmpty() -> SearchResults(
                query = state.query,
                results = state.results,
                onOpenArticle = onOpenArticle,
                zoneId = zoneId,
            )
        }
    }
}

@Composable
private fun SearchModelPrompt(
    failed: Boolean,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("article_search_model_prompt"),
    ) {
        Text(
            text = stringResource(R.string.search_model_title),
            style = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.search_model_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (failed) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.search_model_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(
            onClick = onDownload,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(
                    if (failed) R.string.search_model_retry else R.string.search_model_download,
                ),
            )
        }
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.End),
        ) {
            Text(stringResource(R.string.search_model_not_now))
        }
    }
}

@Composable
private fun SearchDownloadBanner(
    state: ModelState.Downloading,
    onCancel: () -> Unit,
) {
    val percent = if (state.total > 0) {
        (state.bytes * 100 / state.total).toInt()
    } else {
        0
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.download_progress, percent),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.download_action_cancel))
            }
        }
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SearchResults(
    query: String,
    results: List<ArticleListItem>,
    onOpenArticle: (Long) -> Unit,
    zoneId: ZoneId,
) {
    val listState = rememberLazyListState()
    // A new query is a new result set; keep the best match at the top.
    LaunchedEffect(query) {
        listState.scrollToItem(0)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("article_search_results"),
    ) {
        itemsIndexed(
            items = results,
            key = { _, item -> item.article.id },
            contentType = { _, _ -> "article" },
        ) { index, item ->
            ArticleGroupRow(
                item = item,
                isFirst = index == 0,
                isLast = index == results.lastIndex,
                onOpenArticle = onOpenArticle,
                zoneId = zoneId,
            )
        }
    }
}

@Composable
private fun SearchMessage(title: String, description: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(showBackground = true, widthDp = 393)
@Composable
private fun ArticleSearchTopBarPreview() {
    FeedbilTheme {
        ArticleSearchTopBar(
            query = "energia solar",
            onQueryChange = {},
            onClose = {},
        )
    }
}
