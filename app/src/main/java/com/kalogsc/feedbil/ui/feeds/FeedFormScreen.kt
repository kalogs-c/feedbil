package com.kalogsc.feedbil.ui.feeds

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.FeedInputError
import com.kalogsc.feedbil.domain.FeedInputValidator
import com.kalogsc.feedbil.domain.TagInputError
import com.kalogsc.feedbil.domain.TagInputValidator
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import com.kalogsc.feedbil.ui.theme.tagColorFromHex

@Composable
fun FeedFormRoute(
    viewModel: FeedFormViewModel,
    onSaved: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) {
            onSaved()
        }
    }

    // The name step is an internal page; system back returns to the URL step.
    BackHandler(enabled = !state.isEditing && state.step == FeedFormStep.NAME) {
        viewModel.onBack()
    }

    FeedFormScreen(
        state = state,
        onNameChange = viewModel::onNameChange,
        onUrlChange = viewModel::onUrlChange,
        onNext = viewModel::onNext,
        onSave = viewModel::save,
        onBack = { if (!viewModel.onBack()) onBack() },
        onTagSearchChange = viewModel::onTagSearchChange,
        onAddTag = viewModel::onAddTag,
        onToggleTag = viewModel::onToggleTag,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedFormScreen(
    state: FeedFormUiState,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onNext: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onTagSearchChange: (String) -> Unit = {},
    onAddTag: () -> Unit = {},
    onToggleTag: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    when {
                        state.isEditing -> Text(stringResource(R.string.feed_form_edit_title))
                        state.step == FeedFormStep.NAME ->
                            Text(stringResource(R.string.action_add_feed))
                    }
                },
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
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .imePadding()
        when {
            state.isLoadingFeed -> LoadingFeed(contentModifier)
            state.isEditing -> EditFeedFields(
                state = state,
                onNameChange = onNameChange,
                onUrlChange = onUrlChange,
                onSave = onSave,
                onTagSearchChange = onTagSearchChange,
                onAddTag = onAddTag,
                onToggleTag = onToggleTag,
                modifier = contentModifier,
            )
            state.step == FeedFormStep.URL -> UrlStep(
                state = state,
                onUrlChange = onUrlChange,
                onNext = onNext,
                modifier = contentModifier,
            )
            else -> NameStep(
                state = state,
                onNameChange = onNameChange,
                onSave = onSave,
                onTagSearchChange = onTagSearchChange,
                onAddTag = onAddTag,
                onToggleTag = onToggleTag,
                modifier = contentModifier,
            )
        }
    }
}

@Composable
private fun LoadingFeed(modifier: Modifier) {
    val loadingLabel = stringResource(R.string.feed_form_loading)
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            modifier = Modifier.semantics { contentDescription = loadingLabel },
        )
    }
}

/** First page of the add flow: a large prompt and the URL field below it. */
@Composable
private fun UrlStep(
    state: FeedFormUiState,
    onUrlChange: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.feed_form_url_prompt),
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(24.dp))

            val errorText = state.urlError?.let { inputErrorText(it) }
                ?: state.submitError?.let { submitErrorText(it) }
            FeedUrlField(
                value = state.url,
                errorText = errorText,
                enabled = !state.isVerifying,
                onValueChange = onUrlChange,
                onDone = onNext,
            )

            if (state.isVerifying) {
                ProgressRow(stringResource(R.string.feed_form_checking))
            }
        }

        val nextLabel = stringResource(R.string.action_next)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            // IconButton overrides caller sizing, so the whole 64 dp circle is clickable.
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(
                        enabled = !state.isVerifying,
                        role = Role.Button,
                        onClick = onNext,
                    )
                    .semantics { contentDescription = nextLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

/** Final page of the add flow: the feed-suggested name can be edited. */
@Composable
private fun NameStep(
    state: FeedFormUiState,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onTagSearchChange: (String) -> Unit,
    onAddTag: () -> Unit,
    onToggleTag: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        TagPicker(
            tags = state.availableTags,
            selectedIds = state.selectedTagIds,
            search = state.tagSearch,
            error = state.tagError,
            enabled = !state.isSaving,
            onSearchChange = onTagSearchChange,
            onAdd = onAddTag,
            onToggle = onToggleTag,
        )

        Spacer(Modifier.height(16.dp))

        FeedNameField(
            value = state.name,
            error = state.nameError,
            enabled = !state.isSaving,
            onValueChange = onNameChange,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = { onSave() }),
        )

        SaveFooter(state.isSaving, state.submitError, onSave)
    }
}

/** Editing keeps the original single screen with both fields. */
@Composable
private fun EditFeedFields(
    state: FeedFormUiState,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onSave: () -> Unit,
    onTagSearchChange: (String) -> Unit,
    onAddTag: () -> Unit,
    onToggleTag: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        TagPicker(
            tags = state.availableTags,
            selectedIds = state.selectedTagIds,
            search = state.tagSearch,
            error = state.tagError,
            enabled = !state.isSaving,
            onSearchChange = onTagSearchChange,
            onAdd = onAddTag,
            onToggle = onToggleTag,
        )

        Spacer(Modifier.height(16.dp))

        FeedNameField(
            value = state.name,
            error = state.nameError,
            enabled = !state.isSaving,
            onValueChange = onNameChange,
        )

        Spacer(Modifier.height(16.dp))

        FeedUrlField(
            value = state.url,
            errorText = state.urlError?.let { inputErrorText(it) },
            enabled = !state.isSaving,
            onValueChange = onUrlChange,
            onDone = onSave,
        )

        SaveFooter(state.isSaving, state.submitError, onSave)
    }
}

/** Save button and the feedback shown below it, shared by both save screens. */
@Composable
private fun SaveFooter(
    isSaving: Boolean,
    submitError: FeedSubmitError?,
    onSave: () -> Unit,
) {
    Spacer(Modifier.height(24.dp))

    Button(
        onClick = onSave,
        modifier = Modifier.fillMaxWidth(),
        enabled = !isSaving,
    ) {
        Text(stringResource(R.string.action_save))
    }

    if (isSaving) {
        ProgressRow(stringResource(R.string.feed_form_saving))
    }

    submitError?.let { error ->
        Spacer(Modifier.height(16.dp))
        Text(
            text = submitErrorText(error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** Tag search/add row followed by the tags that match the current query. */
@Composable
private fun TagPicker(
    tags: List<Tag>,
    selectedIds: Set<Long>,
    search: String,
    error: TagInputError?,
    enabled: Boolean,
    onSearchChange: (String) -> Unit,
    onAdd: () -> Unit,
    onToggle: (Long) -> Unit,
) {
    Text(
        text = stringResource(R.string.tag_picker_label),
        style = MaterialTheme.typography.titleSmall,
    )
    Spacer(Modifier.height(8.dp))

    val errorText = when (error) {
        TagInputError.BLANK_NAME -> stringResource(R.string.tag_name_blank)
        TagInputError.NAME_TOO_LONG -> stringResource(
            R.string.tag_name_too_long,
            TagInputValidator.MAX_NAME_LENGTH,
        )
        null -> null
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = search,
            onValueChange = onSearchChange,
            modifier = Modifier.weight(1f),
            label = { Text(stringResource(R.string.tag_search_label)) },
            singleLine = true,
            enabled = enabled,
            isError = error != null,
            supportingText = errorText?.let { { Text(it) } },
        )
        Spacer(Modifier.width(8.dp))
        val addLabel = stringResource(R.string.tag_add)
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable(enabled = enabled, role = Role.Button, onClick = onAdd)
                .semantics { contentDescription = addLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }

    val query = search.trim()
    val visible = tags.filter { it.name.contains(query, ignoreCase = true) }
    if (visible.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            visible.sortedBy { it.name.lowercase() }.forEach { tag ->
                TagChip(
                    tag = tag,
                    selected = tag.id in selectedIds,
                    enabled = enabled,
                    onClick = { onToggle(tag.id) },
                )
            }
        }
    }
}

/** Pill with the tag's colour dot and name; primary-filled when selected. */
@Composable
private fun TagChip(
    tag: Tag,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val stateLabel = stringResource(
        if (selected) R.string.tag_selected else R.string.tag_not_selected,
    )
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(if (selected) colors.primary else colors.surfaceContainerLow)
            .border(1.dp, if (selected) colors.primary else colors.outline, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { stateDescription = stateLabel }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(tagColorFromHex(tag.colorHex) ?: colors.outline),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = tag.name,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) colors.onPrimary else colors.onSurface,
        )
    }
}

@Composable
private fun FeedNameField(
    value: String,
    error: FeedInputError?,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
    keyboardActions: KeyboardActions = KeyboardActions(),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.feed_form_name_label)) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(inputErrorText(it)) } },
        enabled = enabled,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        keyboardActions = keyboardActions,
    )
}

@Composable
private fun FeedUrlField(
    value: String,
    errorText: String?,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.feed_form_url_label)) },
        placeholder = { Text(stringResource(R.string.feed_form_url_placeholder)) },
        singleLine = true,
        isError = errorText != null,
        supportingText = errorText?.let { { Text(it) } },
        enabled = enabled,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

@Composable
private fun ProgressRow(label: String) {
    Row(
        modifier = Modifier.padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun inputErrorText(error: FeedInputError): String = when (error) {
    FeedInputError.BLANK_NAME -> stringResource(R.string.error_name_blank)
    FeedInputError.NAME_TOO_LONG ->
        stringResource(R.string.error_name_too_long, FeedInputValidator.MAX_NAME_LENGTH)
    FeedInputError.BLANK_URL -> stringResource(R.string.error_url_blank)
    FeedInputError.INVALID_URL -> stringResource(R.string.error_url_invalid)
}

@Composable
private fun submitErrorText(error: FeedSubmitError): String = when (error) {
    FeedSubmitError.DuplicateUrl -> stringResource(R.string.error_duplicate_url)
    FeedSubmitError.NotAFeed -> stringResource(R.string.error_not_a_feed)
    is FeedSubmitError.HttpError -> stringResource(R.string.error_http, error.code)
    FeedSubmitError.Network -> stringResource(R.string.error_network)
    FeedSubmitError.Timeout -> stringResource(R.string.error_timeout)
    FeedSubmitError.InvalidUrl -> stringResource(R.string.error_url_invalid)
    FeedSubmitError.Unknown -> stringResource(R.string.error_unknown)
    FeedSubmitError.FeedMissing -> stringResource(R.string.error_feed_missing)
    FeedSubmitError.Storage -> stringResource(R.string.error_storage)
}

@Preview(showBackground = true)
@Composable
private fun UrlStepPreview() {
    FeedbilTheme {
        FeedFormScreen(
            state = FeedFormUiState(url = "https://blog.example.com/rss"),
            onNameChange = {},
            onUrlChange = {},
            onNext = {},
            onSave = {},
            onBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NameStepPreview() {
    FeedbilTheme {
        FeedFormScreen(
            state = FeedFormUiState(
                name = "Kotlin Blog",
                url = "https://blog.example.com/rss",
                step = FeedFormStep.NAME,
            ),
            onNameChange = {},
            onUrlChange = {},
            onNext = {},
            onSave = {},
            onBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun UrlStepErrorPreview() {
    FeedbilTheme {
        FeedFormScreen(
            state = FeedFormUiState(
                url = "not a url",
                submitError = FeedSubmitError.Network,
            ),
            onNameChange = {},
            onUrlChange = {},
            onNext = {},
            onSave = {},
            onBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EditFeedScreenPreview() {
    FeedbilTheme {
        FeedFormScreen(
            state = FeedFormUiState(
                name = "Kotlin Blog",
                url = "https://blog.example.com/rss",
                isEditing = true,
            ),
            onNameChange = {},
            onUrlChange = {},
            onNext = {},
            onSave = {},
            onBack = {},
        )
    }
}
