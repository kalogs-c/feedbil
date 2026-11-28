package com.kalogsc.feedbil.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.RetentionSettings

/** Sections that still have no behavior. */
private val plannedSections = listOf(
    R.string.settings_background_sync,
)

@Composable
fun SettingsRoute(
    viewModel: RetentionSettingsViewModel,
    modelSummary: String,
    onOpenRetention: () -> Unit,
    onOpenModel: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SettingsScreen(
        retention = state.retention,
        modelSummary = modelSummary,
        onOpenRetention = onOpenRetention,
        onOpenModel = onOpenModel,
        onBack = onBack,
        modifier = modifier,
    )
}

/** Settings page: entries for the model, retention and still-planned sections. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    retention: RetentionSettings,
    modelSummary: String,
    onOpenRetention: () -> Unit,
    onOpenModel: () -> Unit,
    onBack: () -> Unit,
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            val ageLabel = retentionValueLabel(retention.maxAgeDays, R.string.settings_retention_days)
            val countLabel = retentionValueLabel(
                retention.maxArticlesPerFeed,
                R.string.settings_retention_articles,
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_model)) },
                supportingContent = { Text(modelSummary) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_model")
                    .clickable(
                        onClickLabel = stringResource(R.string.settings_model_open),
                        onClick = onOpenModel,
                    ),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_retention)) },
                supportingContent = {
                    Text(stringResource(R.string.settings_retention_summary, ageLabel, countLabel))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_retention")
                    .clickable(
                        onClickLabel = stringResource(R.string.settings_retention_open),
                        onClick = onOpenRetention,
                    ),
            )
            plannedSections.forEach { labelRes ->
                PlannedSection(labelRes)
            }
        }
    }
}

@Composable
private fun PlannedSection(@StringRes labelRes: Int) {
    ListItem(
        headlineContent = { Text(stringResource(labelRes)) },
        supportingContent = { Text(stringResource(R.string.settings_coming_soon)) },
    )
}
