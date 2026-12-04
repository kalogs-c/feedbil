package com.kalogsc.feedbil.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.recommendation.DailySchedulePolicy
import com.kalogsc.feedbil.ui.common.NotificationRationaleDialog
import java.time.LocalTime
import java.util.Locale

@Composable
fun DailyRecommendationSettingsRoute(
    viewModel: DailyRecommendationSettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val enabledMessage = stringResource(R.string.settings_daily_recommendation_turned_on)
    val deniedMessage = stringResource(R.string.settings_daily_recommendation_permission_denied)
    val downloadFailedMessage = stringResource(R.string.settings_daily_recommendation_download_failed)
    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onPermissionResult(granted) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                DailyRecommendationSettingsEvent.Enabled -> enabledMessage
                DailyRecommendationSettingsEvent.Disabled -> null
                DailyRecommendationSettingsEvent.PermissionDenied -> deniedMessage
                DailyRecommendationSettingsEvent.DownloadFailed -> downloadFailedMessage
            }
            if (message != null) snackbarHostState.showSnackbar(message)
        }
    }
    // State, not a one-shot event: an Activity recreation cannot lose the
    // permission request while the rationale dialog is closing.
    LaunchedEffect(state.requestNotificationPermission) {
        if (state.requestNotificationPermission) {
            requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            viewModel.onPermissionRequested()
        }
    }

    DailyRecommendationSettingsScreen(
        enabled = state.enabled,
        schedules = state.schedules,
        onEnabledChange = viewModel::setEnabled,
        onAddSchedule = viewModel::addSchedule,
        onRemoveSchedule = viewModel::removeSchedule,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )

    if (state.showNotificationRationale) {
        NotificationRationaleDialog(
            onAllow = viewModel::onRationaleAllowed,
            onDismiss = viewModel::onRationaleDismissed,
            titleRes = R.string.settings_daily_recommendation_rationale_title,
            bodyRes = R.string.settings_daily_recommendation_rationale_body,
            confirmRes = R.string.settings_daily_recommendation_rationale_allow,
        )
    }
}

/** Settings detail page with the on/off switch and the daily schedule list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyRecommendationSettingsScreen(
    enabled: Boolean,
    schedules: List<LocalTime>,
    onEnabledChange: (Boolean) -> Unit,
    onAddSchedule: (LocalTime) -> Boolean,
    onRemoveSchedule: (LocalTime) -> Boolean,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    initialTime: () -> LocalTime = LocalTime::now,
    modifier: Modifier = Modifier,
) {
    val toggleLabel = stringResource(R.string.settings_daily_recommendation_toggle)
    var showTimeDialog by rememberSaveable { mutableStateOf(false) }
    var initialHour by rememberSaveable { mutableIntStateOf(0) }
    var initialMinute by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_daily_recommendation)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    // Material3's switch is shorter than the 48dp target.
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Switch(
                            checked = enabled,
                            onCheckedChange = onEnabledChange,
                            modifier = Modifier
                                .testTag("settings_daily_recommendation_toggle")
                                .semantics { contentDescription = toggleLabel },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(stringResource(R.string.settings_daily_recommendation_description))
            Spacer(Modifier.height(16.dp))
            AddScheduleRow(
                onClick = {
                    val now = initialTime()
                    initialHour = now.hour
                    initialMinute = now.minute
                    showTimeDialog = true
                },
            )
            Spacer(Modifier.height(8.dp))
            schedules.forEach { time ->
                ScheduleRow(
                    time = time,
                    canRemove = schedules.size > 1,
                    onRemove = { onRemoveSchedule(time) },
                )
            }
            if (schedules.size <= 1) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.settings_daily_recommendation_last_schedule),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showTimeDialog) {
        AddScheduleDialog(
            initialHour = initialHour,
            initialMinute = initialMinute,
            schedules = schedules,
            onDismiss = { showTimeDialog = false },
            onSave = { time ->
                if (onAddSchedule(time)) showTimeDialog = false
            },
        )
    }
}

@Composable
private fun AddScheduleRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("settings_daily_recommendation_add_time"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.settings_daily_recommendation_add_time),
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
private fun ScheduleRow(
    time: LocalTime,
    canRemove: Boolean,
    onRemove: () -> Unit,
) {
    val label = formatTime(time)
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = {
            Text(stringResource(R.string.settings_daily_recommendation_every_day))
        },
        trailingContent = {
            if (canRemove) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag(
                        "settings_daily_recommendation_delete_${tagTime(time)}",
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(
                            R.string.settings_daily_recommendation_remove_time,
                            label,
                        ),
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_daily_recommendation_schedule_${tagTime(time)}"),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddScheduleDialog(
    initialHour: Int,
    initialMinute: Int,
    schedules: List<LocalTime>,
    onDismiss: () -> Unit,
    onSave: (LocalTime) -> Unit,
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true,
    )
    val selected = LocalTime.of(pickerState.hour, pickerState.minute)
    val error = DailySchedulePolicy.addError(schedules, selected)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.testTag("settings_daily_recommendation_time_dialog"),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.settings_daily_recommendation_time_dialog_title,
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    TimePicker(state = pickerState)
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(scheduleErrorText(error)),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag(
                            "settings_daily_recommendation_time_cancel",
                        ),
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = { onSave(selected) },
                        enabled = error == null,
                        modifier = Modifier.testTag("settings_daily_recommendation_time_save"),
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
        }
    }
}

@StringRes
private fun scheduleErrorText(error: DailySchedulePolicy.AddError): Int = when (error) {
    DailySchedulePolicy.AddError.DUPLICATE ->
        R.string.settings_daily_recommendation_time_duplicate
    DailySchedulePolicy.AddError.TOO_CLOSE ->
        R.string.settings_daily_recommendation_time_too_close
    DailySchedulePolicy.AddError.LIMIT_REACHED ->
        R.string.settings_daily_recommendation_time_limit
}

private fun formatTime(time: LocalTime): String =
    String.format(Locale.ROOT, "%02d:%02d", time.hour, time.minute)

private fun tagTime(time: LocalTime): String =
    String.format(Locale.ROOT, "%02d%02d", time.hour, time.minute)
