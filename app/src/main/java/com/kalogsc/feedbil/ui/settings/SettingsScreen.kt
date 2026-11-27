package com.kalogsc.feedbil.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.RetentionSettings

/** Sections that still have no behavior. */
private val plannedSections = listOf(
    R.string.settings_model,
    R.string.settings_background_sync,
    R.string.settings_theme,
)

enum class RetentionField(
    @StringRes val titleRes: Int,
    @StringRes val unitRes: Int,
) {
    AGE_DAYS(R.string.settings_retention_age, R.string.settings_retention_days),
    ARTICLE_COUNT(R.string.settings_retention_count, R.string.settings_retention_articles),
}

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.settings_retention_saved)
    var openDialog by remember { mutableStateOf<RetentionField?>(null) }

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect {
            snackbarHostState.showSnackbar(savedMessage)
        }
    }

    SettingsScreen(
        retention = state.retention,
        openDialog = openDialog,
        onBack = onBack,
        onOpenAgeDays = { openDialog = RetentionField.AGE_DAYS },
        onOpenArticleCount = { openDialog = RetentionField.ARTICLE_COUNT },
        onSelect = { field, value ->
            when (field) {
                RetentionField.AGE_DAYS -> viewModel.setMaxAgeDays(value)
                RetentionField.ARTICLE_COUNT -> viewModel.setMaxArticlesPerFeed(value)
            }
            openDialog = null
        },
        onDismissDialog = { openDialog = null },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/** Settings page: interactive retention rows plus still-planned sections. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    retention: RetentionSettings,
    openDialog: RetentionField?,
    onBack: () -> Unit,
    onOpenAgeDays: () -> Unit,
    onOpenArticleCount: () -> Unit,
    onSelect: (RetentionField, Int?) -> Unit,
    onDismissDialog: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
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
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = stringResource(R.string.settings_retention),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            RetentionRow(
                title = stringResource(R.string.settings_retention_age),
                value = retention.maxAgeDays,
                unitRes = R.string.settings_retention_days,
                testTag = "settings_retention_age",
                onClick = onOpenAgeDays,
            )
            RetentionRow(
                title = stringResource(R.string.settings_retention_count),
                value = retention.maxArticlesPerFeed,
                unitRes = R.string.settings_retention_articles,
                testTag = "settings_retention_count",
                onClick = onOpenArticleCount,
            )
            plannedSections.forEach { labelRes ->
                PlannedSection(labelRes)
            }
        }
    }

    if (openDialog != null) {
        val current = when (openDialog) {
            RetentionField.AGE_DAYS -> retention.maxAgeDays
            RetentionField.ARTICLE_COUNT -> retention.maxArticlesPerFeed
        }
        RetentionChoiceDialog(
            field = openDialog,
            current = current,
            onSelect = { onSelect(openDialog, it) },
            onDismiss = onDismissDialog,
        )
    }
}

@Composable
private fun RetentionRow(
    title: String,
    value: Int?,
    @StringRes unitRes: Int,
    testTag: String,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(retentionValueLabel(value, unitRes)) },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(
                onClickLabel = stringResource(R.string.settings_retention_change),
                onClick = onClick,
            ),
    )
}

@Composable
private fun RetentionChoiceDialog(
    field: RetentionField,
    current: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = when (field) {
        RetentionField.AGE_DAYS -> RetentionPresets.AGE_DAYS
        RetentionField.ARTICLE_COUNT -> RetentionPresets.ARTICLE_COUNTS
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(field.titleRes)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                options.forEach { value ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = value == current,
                                role = Role.RadioButton,
                                onClick = { onSelect(value) },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // The row owns selection semantics, but the radio still
                        // needs its own click handler for taps on the circle.
                        RadioButton(
                            selected = value == current,
                            onClick = { onSelect(value) },
                            modifier = Modifier.clearAndSetSemantics {
                                set(
                                    SemanticsProperties.TestTag,
                                    "settings_retention_option_${field.name}_${value ?: "off"}",
                                )
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(retentionValueLabel(value, field.unitRes))
                    }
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
private fun retentionValueLabel(value: Int?, @StringRes unitRes: Int): String = when {
    value == null -> stringResource(R.string.settings_retention_disabled)
    else -> stringResource(unitRes, value)
}

@Composable
private fun PlannedSection(@StringRes labelRes: Int) {
    ListItem(
        headlineContent = { Text(stringResource(labelRes)) },
        supportingContent = { Text(stringResource(R.string.settings_coming_soon)) },
    )
}
