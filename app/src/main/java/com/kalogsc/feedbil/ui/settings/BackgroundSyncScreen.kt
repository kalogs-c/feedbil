package com.kalogsc.feedbil.ui.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.BackgroundSyncSettings
import com.kalogsc.feedbil.ui.common.NotificationRationaleDialog

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR

/** Fixed choices, all above WorkManager's 15-minute periodic floor. */
private object BackgroundSyncIntervals {
    val OPTIONS: List<Long> = listOf(
        15 * MINUTE,
        30 * MINUTE,
        HOUR,
        3 * HOUR,
        6 * HOUR,
        12 * HOUR,
        DAY,
        3 * DAY,
        7 * DAY,
    )
}

@Composable
private fun backgroundSyncIntervalLabel(intervalMillis: Long): String {
    val resources = LocalContext.current.resources
    val minutes = intervalMillis / MINUTE
    return when {
        minutes < 60 -> resources.getQuantityString(
            R.plurals.settings_sync_interval_minutes,
            minutes.toInt(),
            minutes,
        )

        minutes < 24 * 60 -> {
            val hours = minutes / 60
            resources.getQuantityString(
                R.plurals.settings_sync_interval_hours,
                hours.toInt(),
                hours,
            )
        }

        else -> {
            val days = minutes / (24 * 60)
            resources.getQuantityString(
                R.plurals.settings_sync_interval_days,
                days.toInt(),
                days,
            )
        }
    }
}

@Composable
fun backgroundSyncSummary(settings: BackgroundSyncSettings): String = stringResource(
    R.string.settings_background_sync_summary,
    stringResource(
        if (settings.enabled) {
            R.string.settings_background_sync_enabled
        } else {
            R.string.settings_background_sync_disabled
        },
    ),
    backgroundSyncIntervalLabel(settings.intervalMillis),
)

@Composable
fun BackgroundSyncRoute(
    viewModel: BackgroundSyncViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.settings_background_sync_saved)
    val deniedMessage = stringResource(R.string.settings_background_sync_notification_denied)
    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onNotificationPermissionResult(granted) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                BackgroundSyncEvent.Saved -> savedMessage
                BackgroundSyncEvent.NotificationDenied -> deniedMessage
            }
            snackbarHostState.showSnackbar(message)
        }
    }
    // State, not a one-shot event: an Activity recreation cannot lose the
    // permission request while the rationale dialog is closing.
    LaunchedEffect(state.requestNotificationPermission) {
        if (state.requestNotificationPermission) {
            requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            viewModel.onNotificationPermissionRequested()
        }
    }

    BackgroundSyncScreen(
        settings = state.settings,
        onBack = onBack,
        onEnabledChange = viewModel::setEnabled,
        onIntervalChange = viewModel::setInterval,
        onNotifyChange = viewModel::setNotify,
        showBatteryWarning = state.showBatteryWarning,
        onBatteryWarningDismissed = viewModel::onBatteryWarningDismissed,
        onOpenBatterySettings = { openBatterySettings(context) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )

    if (state.showNotificationRationale) {
        NotificationRationaleDialog(
            onAllow = viewModel::onNotificationRationaleAllowed,
            onDismiss = viewModel::onDismissNotificationRationale,
            titleRes = R.string.sync_notification_rationale_title,
            bodyRes = R.string.sync_notification_rationale_body,
        )
    }
}

/** Settings detail page: the opt-in switch, interval and notification choice. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundSyncScreen(
    settings: BackgroundSyncSettings,
    onBack: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onIntervalChange: (Long) -> Unit,
    onNotifyChange: (Boolean) -> Unit,
    snackbarHostState: SnackbarHostState,
    showBatteryWarning: Boolean = false,
    onBatteryWarningDismissed: () -> Unit = {},
    onOpenBatterySettings: () -> Boolean = { true },
    modifier: Modifier = Modifier,
) {
    var showIntervalDialog by remember { mutableStateOf(false) }
    val toggleLabel = stringResource(R.string.settings_background_sync_toggle)
    val notifyLabel = stringResource(R.string.settings_background_sync_notify)

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_background_sync)) },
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
                            checked = settings.enabled,
                            onCheckedChange = onEnabledChange,
                            modifier = Modifier
                                .testTag("settings_background_sync_toggle")
                                .semantics { contentDescription = toggleLabel },
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        CompositionLocalProvider(
            LocalContentColor provides LocalContentColor.current.copy(
                alpha = if (settings.enabled) 1f else 0.38f,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState()),
            ) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_background_sync_period)) },
                    supportingContent = { Text(backgroundSyncIntervalLabel(settings.intervalMillis)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_background_sync_period")
                        .clickable(
                            enabled = settings.enabled,
                            onClickLabel = stringResource(R.string.settings_background_sync_change_period),
                            onClick = { showIntervalDialog = true },
                        ),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_background_sync_notify)) },
                    supportingContent = {
                        Text(stringResource(R.string.settings_background_sync_notify_summary))
                    },
                    trailingContent = {
                        Switch(
                            checked = settings.notify,
                            onCheckedChange = onNotifyChange,
                            enabled = settings.enabled,
                            modifier = Modifier
                                .testTag("settings_background_sync_notify_toggle")
                                .semantics { contentDescription = notifyLabel },
                        )
                    },
                )
            }
        }
    }

    if (showIntervalDialog) {
        IntervalChoiceDialog(
            current = settings.intervalMillis,
            onSelect = { interval ->
                onIntervalChange(interval)
                showIntervalDialog = false
            },
            onDismiss = { showIntervalDialog = false },
        )
    }

    if (showBatteryWarning) {
        AlertDialog(
            onDismissRequest = onBatteryWarningDismissed,
            title = { Text(stringResource(R.string.settings_background_sync_battery_title)) },
            text = {
                // Long pt-BR text can overflow at large font scales.
                Text(
                    stringResource(R.string.settings_background_sync_battery_body),
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = onBatteryWarningDismissed) {
                    Text(stringResource(R.string.action_understood))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        // Keep the warning retryable if no settings screen opens.
                        if (onOpenBatterySettings()) onBatteryWarningDismissed()
                    },
                ) {
                    Text(stringResource(R.string.settings_background_sync_battery_open))
                }
            },
        )
    }
}

/**
 * Opens the system allowlist; some OEMs omit it, so fall back to app details.
 * Returns false when neither screen can be opened, so the dialog stays visible.
 */
internal fun openBatterySettings(context: Context): Boolean {
    val allowlist = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (tryStartActivity(context, allowlist)) return true
    return tryStartActivity(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

private fun tryStartActivity(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

@Composable
private fun IntervalChoiceDialog(
    current: Long,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_background_sync_period)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                BackgroundSyncIntervals.OPTIONS.forEach { interval ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = interval == current,
                                role = Role.RadioButton,
                                onClick = { onSelect(interval) },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = interval == current,
                            onClick = { onSelect(interval) },
                            modifier = Modifier.testTag("settings_sync_interval_$interval"),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(backgroundSyncIntervalLabel(interval))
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
