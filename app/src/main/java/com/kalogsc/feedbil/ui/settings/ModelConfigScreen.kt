package com.kalogsc.feedbil.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.domain.model.ModelSelection
import com.kalogsc.feedbil.ui.common.NotificationRationaleDialog

@Composable
fun modelName(selection: ModelSelection): String = when (selection) {
    ModelSelection.Gemma -> stringResource(R.string.model_name_gemma)
    is ModelSelection.Custom -> stringResource(R.string.model_name_custom)
}

@Composable
fun modelStatus(state: ModelState): String = when (state) {
    ModelState.NotDownloaded -> stringResource(R.string.model_status_not_downloaded)
    is ModelState.Downloading -> stringResource(R.string.model_status_downloading)
    ModelState.Ready -> stringResource(R.string.model_status_ready)
    ModelState.Failed -> stringResource(R.string.model_status_failed)
}

/** Current model shown in the settings entry, e.g. "Gemma 4 E2B · Disponível". */
@Composable
fun modelSummary(selection: ModelSelection, state: ModelState): String =
    stringResource(R.string.settings_model_summary, modelName(selection), modelStatus(state))

@Composable
fun ModelConfigRoute(
    viewModel: ModelConfigViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onNotificationPermissionResult(granted) }
    val pickFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.onImport(uri) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ModelConfigEvent.Message ->
                    snackbarHostState.showSnackbar(context.getString(event.textRes))
            }
        }
    }
    // Kept in state, not a one-shot event, so an Activity recreation cannot
    // lose the request while the file picker or rationale dialog is closing.
    LaunchedEffect(state.requestNotificationPermission) {
        if (state.requestNotificationPermission) {
            requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            viewModel.onNotificationPermissionRequested()
        }
    }

    ModelConfigScreen(
        state = state,
        onBack = onBack,
        onDownloadModel = viewModel::onDownloadModel,
        onCancelDownload = viewModel::onCancelDownload,
        onUseGemma = viewModel::onUseGemma,
        onUseCustom = viewModel::onUseCustom,
        onImport = { pickFile.launch(arrayOf("*/*")) },
        onConfirmSwitch = viewModel::onConfirmSwitch,
        onDismissSwitch = viewModel::onDismissSwitch,
        onDownloadRationaleAllowed = viewModel::onDownloadRationaleAllowed,
        onDismissDownloadRationale = viewModel::onDismissDownloadRationale,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/** Model page: the downloadable Gemma model and the local file slot. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelConfigScreen(
    state: ModelConfigUiState,
    onBack: () -> Unit,
    onDownloadModel: () -> Unit,
    onCancelDownload: () -> Unit,
    onUseGemma: () -> Unit,
    onUseCustom: (ModelSelection.Custom) -> Unit,
    onImport: () -> Unit,
    onConfirmSwitch: () -> Unit,
    onDismissSwitch: () -> Unit,
    onDownloadRationaleAllowed: () -> Unit,
    onDismissDownloadRationale: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.model_config_title)) },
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
            ListItem(
                headlineContent = { Text(stringResource(R.string.model_name_gemma)) },
                supportingContent = {
                    Text(stringResource(R.string.model_config_gemma_description))
                },
                modifier = Modifier.testTag("model_config_gemma"),
            )
            ModelActions(
                state = state,
                onDownloadModel = onDownloadModel,
                onCancelDownload = onCancelDownload,
                onUse = onUseGemma,
            )

            ListItem(
                headlineContent = { Text(stringResource(R.string.model_name_custom)) },
                supportingContent = {
                    Column {
                        Text(stringResource(R.string.model_config_custom_description))
                        state.customModel?.let { custom ->
                            Text(stringResource(R.string.model_config_custom_file, custom.name))
                        }
                    }
                },
                modifier = Modifier.testTag("model_config_custom"),
            )
            Row(modifier = Modifier.padding(horizontal = 16.dp)) {
                Button(onClick = onImport, modifier = Modifier.testTag("model_config_import")) {
                    Text(stringResource(R.string.model_config_action_import))
                }
                state.customModel?.takeIf { it != state.selection }?.let { custom ->
                    Button(
                        onClick = { onUseCustom(custom) },
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .testTag("model_config_use_custom"),
                    ) {
                        Text(stringResource(R.string.model_config_action_use))
                    }
                }
            }

            if (state.downloadPermissionDenied) {
                Text(
                    text = stringResource(R.string.download_notification_denied),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }

    if (state.showSwitchConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissSwitch,
            title = { Text(stringResource(R.string.model_config_switch_title)) },
            text = { Text(stringResource(R.string.model_config_switch_message)) },
            confirmButton = {
                TextButton(onClick = onConfirmSwitch) {
                    Text(stringResource(R.string.model_config_switch_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissSwitch) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            modifier = Modifier.testTag("model_config_switch_dialog"),
        )
    }

    if (state.showDownloadRationale) {
        NotificationRationaleDialog(
            onAllow = onDownloadRationaleAllowed,
            onDismiss = onDismissDownloadRationale,
        )
    }
}

@Composable
private fun ModelActions(
    state: ModelConfigUiState,
    onDownloadModel: () -> Unit,
    onCancelDownload: () -> Unit,
    onUse: () -> Unit,
) {
    val isGemmaActive = state.selection is ModelSelection.Gemma
    val status = modelStatus(state.gemmaState)
    Row(modifier = Modifier.padding(horizontal = 16.dp)) {
        when (val modelState = state.gemmaState) {
            is ModelState.Downloading -> {
                Text(
                    text = stringResource(
                        R.string.download_progress,
                        if (modelState.total > 0) {
                            (modelState.bytes * 100 / modelState.total).toInt()
                        } else {
                            0
                        },
                    ),
                    modifier = Modifier.testTag("model_config_progress"),
                )
                Button(
                    onClick = onCancelDownload,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .testTag("model_config_cancel"),
                ) {
                    Text(stringResource(R.string.download_action_cancel))
                }
            }
            ModelState.Ready -> {
                if (isGemmaActive) {
                    Text(
                        text = stringResource(R.string.model_config_active),
                        modifier = Modifier.testTag("model_config_active"),
                    )
                } else {
                    Button(
                        onClick = onUse,
                        modifier = Modifier.testTag("model_config_use_gemma"),
                    ) {
                        Text(stringResource(R.string.model_config_action_use))
                    }
                }
            }
            else -> {
                Button(
                    onClick = onDownloadModel,
                    modifier = Modifier.testTag("model_config_download"),
                ) {
                    Text(stringResource(R.string.ai_summary_download_button))
                }
            }
        }
    }
    when (state.gemmaState) {
        is ModelState.Downloading -> LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
        ModelState.Failed -> Text(
            text = stringResource(R.string.ai_summary_download_failed),
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        else -> Unit
    }
    Text(
        text = status,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}
