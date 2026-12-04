package com.kalogsc.feedbil.ui.settings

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
import com.kalogsc.feedbil.domain.RetentionSettings
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import java.time.LocalTime

@Composable
fun SettingsRoute(
    viewModel: RetentionSettingsViewModel,
    modelSummary: String,
    backgroundSync: BackgroundSyncSettings,
    dailyRecommendationEnabled: Boolean = false,
    dailyRecommendationSchedules: List<LocalTime> = DailySchedulePolicy.DEFAULT_SCHEDULES,
    onOpenRetention: () -> Unit,
    onOpenModel: () -> Unit,
    onOpenBackgroundSync: () -> Unit,
    onOpenDailyRecommendation: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SettingsScreen(
        retention = state.retention,
        modelSummary = modelSummary,
        backgroundSync = backgroundSync,
        dailyRecommendationEnabled = dailyRecommendationEnabled,
        dailyRecommendationSchedules = dailyRecommendationSchedules,
        onOpenRetention = onOpenRetention,
        onOpenModel = onOpenModel,
        onOpenBackgroundSync = onOpenBackgroundSync,
        onOpenDailyRecommendation = onOpenDailyRecommendation,
        onBack = onBack,
        modifier = modifier,
    )
}

/** Settings page: entries for the model, retention and background work. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    retention: RetentionSettings,
    modelSummary: String,
    backgroundSync: BackgroundSyncSettings,
    dailyRecommendationEnabled: Boolean = false,
    dailyRecommendationSchedules: List<LocalTime> = DailySchedulePolicy.DEFAULT_SCHEDULES,
    onOpenRetention: () -> Unit,
    onOpenModel: () -> Unit,
    onOpenBackgroundSync: () -> Unit,
    onOpenDailyRecommendation: () -> Unit = {},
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
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_background_sync)) },
                supportingContent = { Text(backgroundSyncSummary(backgroundSync)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_background_sync")
                    .clickable(
                        onClickLabel = stringResource(R.string.settings_background_sync_open),
                        onClick = onOpenBackgroundSync,
                    ),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_daily_recommendation)) },
                supportingContent = {
                    val scheduleCount = pluralStringResource(
                        R.plurals.settings_daily_recommendation_schedule_count,
                        dailyRecommendationSchedules.size,
                        dailyRecommendationSchedules.size,
                    )
                    Text(
                        stringResource(
                            if (dailyRecommendationEnabled) {
                                R.string.settings_daily_recommendation_summary_enabled
                            } else {
                                R.string.settings_daily_recommendation_summary_disabled
                            },
                            scheduleCount,
                        ),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_daily_recommendation")
                    .clickable(
                        onClickLabel = stringResource(R.string.settings_daily_recommendation_open),
                        onClick = onOpenDailyRecommendation,
                    ),
            )
        }
    }
}
