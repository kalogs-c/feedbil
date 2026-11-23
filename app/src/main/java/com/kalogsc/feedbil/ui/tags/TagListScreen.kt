package com.kalogsc.feedbil.ui.tags

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.SharedFlow
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.ui.common.TagColorDot
import com.kalogsc.feedbil.ui.common.TagSearchField
import com.kalogsc.feedbil.ui.theme.tagColorFromHex

@Composable
fun TagListRoute(
    viewModel: TagListViewModel,
    onOpenTag: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    TagListScreen(
        state = state,
        onBack = onBack,
        onOpenTag = onOpenTag,
        onSearchChange = viewModel::onSearchChange,
        onAddTag = viewModel::onAddTag,
        onDelete = viewModel::delete,
        onRetry = viewModel::retry,
        events = viewModel.events,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagListScreen(
    state: TagListUiState,
    onBack: () -> Unit,
    onOpenTag: (Long) -> Unit,
    onSearchChange: (String) -> Unit,
    onAddTag: () -> Unit,
    onDelete: (Long) -> Unit,
    onRetry: () -> Unit,
    events: SharedFlow<TagListEvent>,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val deleteFailedMessage = stringResource(R.string.tag_delete_failed)
    val addFailedMessage = stringResource(R.string.tag_add_failed)
    var tagPendingDeletion by remember { mutableStateOf<Tag?>(null) }

    LaunchedEffect(events) {
        events.collect { event ->
            snackbarHostState.showSnackbar(
                when (event) {
                    TagListEvent.AddFailed -> addFailedMessage
                    TagListEvent.DeleteFailed -> deleteFailedMessage
                },
            )
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tags_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(16.dp)
                .testTag("tag_list_content"),
        ) {
            TagSearchField(
                value = state.search,
                error = state.inputError,
                enabled = !state.isAdding,
                onValueChange = onSearchChange,
                onAdd = onAddTag,
            )

            Spacer(Modifier.height(16.dp))

            when {
                state.isLoading -> LoadingState()
                state.loadFailed -> ErrorState(onRetry = onRetry)
                state.visibleTags.isEmpty() -> EmptyState(hasTags = state.tags.isNotEmpty())
                else -> TagList(
                    tags = state.visibleTags,
                    onOpenTag = onOpenTag,
                    onDeleteRequest = { tagPendingDeletion = it },
                )
            }
        }
    }

    tagPendingDeletion?.let { tag ->
        AlertDialog(
            onDismissRequest = { tagPendingDeletion = null },
            title = { Text(stringResource(R.string.tag_delete_title, tag.name)) },
            text = { Text(stringResource(R.string.tag_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(tag.id)
                        tagPendingDeletion = null
                    },
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { tagPendingDeletion = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun TagList(
    tags: List<Tag>,
    onOpenTag: (Long) -> Unit,
    onDeleteRequest: (Tag) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        items(tags, key = { it.id }) { tag ->
            TagRow(
                tag = tag,
                onOpen = { onOpenTag(tag.id) },
                onDelete = { onDeleteRequest(tag) },
            )
            if (tag != tags.last()) HorizontalDivider()
        }
    }
}

@Composable
private fun TagRow(
    tag: Tag,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val editLabel = stringResource(R.string.action_edit_tag)
    val deleteLabel = stringResource(R.string.tag_delete_named, tag.name)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Only the content region opens the editor; the X is a sibling so a
        // delete tap cannot also navigate (Compose propagates child taps up).
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClickLabel = editLabel, role = Role.Button, onClick = onOpen)
                .testTag("tag_row_${tag.id}")
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TagColorDot(
                color = tagColorFromHex(tag.colorHex) ?: MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = tag.name,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("tag_delete_${tag.id}"),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = deleteLabel,
            )
        }
    }
}

@Composable
private fun LoadingState() {
    val label = stringResource(R.string.tag_loading)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = label })
    }
}

@Composable
private fun EmptyState(hasTags: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(
                if (hasTags) R.string.tag_search_no_results_title else R.string.tag_list_empty_title,
            ),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (hasTags) R.string.tag_search_no_results_description else R.string.tag_list_empty_description,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ErrorState(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.tag_list_error_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.tag_list_error_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) {
            Text(stringResource(R.string.action_retry))
        }
    }
}
