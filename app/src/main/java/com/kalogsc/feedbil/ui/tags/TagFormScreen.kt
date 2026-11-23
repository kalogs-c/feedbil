package com.kalogsc.feedbil.ui.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.data.TagUpdateError
import com.kalogsc.feedbil.ui.common.tagErrorText
import com.kalogsc.feedbil.ui.theme.HsvColor
import com.kalogsc.feedbil.ui.theme.toTagColorHex
import kotlin.math.roundToInt

@Composable
fun TagFormRoute(
    viewModel: TagFormViewModel,
    onSaved: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }

    TagFormScreen(
        state = state,
        onNameChange = viewModel::onNameChange,
        onHueChange = viewModel::onHueChange,
        onSaturationChange = viewModel::onSaturationChange,
        onValueChange = viewModel::onValueChange,
        onSave = viewModel::save,
        onBack = onBack,
        onOpenFeedPicker = { viewModel.setFeedPickerOpen(true) },
        onDismissFeedPicker = {
            viewModel.setFeedPickerOpen(false)
            viewModel.feedErrorShown()
        },
        onToggleFeed = viewModel::toggleFeed,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagFormScreen(
    state: TagFormUiState,
    onNameChange: (String) -> Unit,
    onHueChange: (Float) -> Unit,
    onSaturationChange: (Float) -> Unit,
    onValueChange: (Float) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onOpenFeedPicker: () -> Unit,
    onDismissFeedPicker: () -> Unit,
    onToggleFeed: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val loadingLabel = stringResource(R.string.tag_loading)

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tag_edit_title)) },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(
                    modifier = Modifier.semantics { contentDescription = loadingLabel },
                )
                state.notFound -> Text(stringResource(R.string.tag_not_found))
                else -> TagFormFields(
                    state = state,
                    onNameChange = onNameChange,
                    onHueChange = onHueChange,
                    onSaturationChange = onSaturationChange,
                    onValueChange = onValueChange,
                    onSave = onSave,
                    onOpenFeedPicker = onOpenFeedPicker,
                )
            }
        }
    }

    if (state.feedPickerOpen && !state.notFound) {
        FeedPickerDialog(
            state = state,
            onDismiss = onDismissFeedPicker,
            onToggleFeed = onToggleFeed,
        )
    }
}

@Composable
private fun TagFormFields(
    state: TagFormUiState,
    onNameChange: (String) -> Unit,
    onHueChange: (Float) -> Unit,
    onSaturationChange: (Float) -> Unit,
    onValueChange: (Float) -> Unit,
    onSave: () -> Unit,
    onOpenFeedPicker: () -> Unit,
) {
    val nameError = tagErrorText(state.nameError)
    OutlinedTextField(
        value = state.name,
        onValueChange = onNameChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.tag_name_label)) },
        singleLine = true,
        enabled = !state.isSaving,
        isError = state.nameError != null,
        supportingText = nameError?.let { { Text(it) } },
    )

    Spacer(Modifier.height(24.dp))

    ColorEditor(
        hsv = state.hsv,
        color = state.color,
        enabled = !state.isSaving,
        onHueChange = onHueChange,
        onSaturationChange = onSaturationChange,
        onValueChange = onValueChange,
    )

    state.saveError?.let { error ->
        Spacer(Modifier.height(8.dp))
        Text(
            text = saveErrorText(error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }

    Spacer(Modifier.height(16.dp))

    Button(
        onClick = onSave,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isSaving,
    ) {
        Text(stringResource(R.string.action_save))
    }

    Spacer(Modifier.height(24.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onOpenFeedPicker)
            .testTag("tag_attach_feeds"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.action_attach_feeds),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.weight(1f))
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun ColorEditor(
    hsv: HsvColor,
    color: Color,
    enabled: Boolean,
    onHueChange: (Float) -> Unit,
    onSaturationChange: (Float) -> Unit,
    onValueChange: (Float) -> Unit,
) {
    val previewLabel = stringResource(R.string.tag_color_preview)
    val hueLabel = stringResource(R.string.tag_color_hue)
    val saturationLabel = stringResource(R.string.tag_color_saturation)
    val valueLabel = stringResource(R.string.tag_color_value)
    Text(
        text = stringResource(R.string.tag_color_label),
        style = MaterialTheme.typography.titleSmall,
    )
    Spacer(Modifier.height(8.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(color)
            .semantics { contentDescription = previewLabel },
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.tag_color_hex, color.toTagColorHex()),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(16.dp))
    Text(hueLabel)
    Slider(
        value = hsv.hue,
        onValueChange = onHueChange,
        valueRange = 0f..360f,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = hueLabel },
    )
    Text(
        text = stringResource(R.string.tag_color_degrees, hsv.hue.roundToInt()),
        style = MaterialTheme.typography.bodySmall,
    )

    Spacer(Modifier.height(8.dp))
    Text(saturationLabel)
    Slider(
        value = hsv.saturation,
        onValueChange = onSaturationChange,
        valueRange = 0f..1f,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = saturationLabel },
    )
    Text(
        text = stringResource(R.string.tag_color_percent, (hsv.saturation * 100).roundToInt()),
        style = MaterialTheme.typography.bodySmall,
    )

    Spacer(Modifier.height(8.dp))
    Text(valueLabel)
    Slider(
        value = hsv.value,
        onValueChange = onValueChange,
        valueRange = 0f..1f,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = valueLabel },
    )
    Text(
        text = stringResource(R.string.tag_color_percent, (hsv.value * 100).roundToInt()),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun FeedPickerDialog(
    state: TagFormUiState,
    onDismiss: () -> Unit,
    onToggleFeed: (Long) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tag_feeds_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (state.feeds.isEmpty()) {
                    Text(stringResource(R.string.tag_feeds_empty))
                }
                state.feeds.forEach { feed ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = feed.id in state.attachedFeedIds,
                            onCheckedChange = { onToggleFeed(feed.id) },
                            modifier = Modifier.testTag("tag_feed_checkbox_${feed.id}"),
                        )
                        Text(
                            text = feed.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (state.feedError) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.tag_feed_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun saveErrorText(error: TagUpdateError): String = when (error) {
    TagUpdateError.DUPLICATE_NAME -> stringResource(R.string.tag_duplicate_name)
    TagUpdateError.NOT_FOUND -> stringResource(R.string.tag_not_found)
    else -> stringResource(R.string.tag_save_failed)
}
