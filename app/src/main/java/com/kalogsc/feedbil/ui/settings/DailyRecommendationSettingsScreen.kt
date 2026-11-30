package com.kalogsc.feedbil.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ui.common.NotificationRationaleDialog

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
        onEnabledChange = viewModel::setEnabled,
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

/** Settings detail page with the single on/off switch (D3); hours come later. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyRecommendationSettingsScreen(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val toggleLabel = stringResource(R.string.settings_daily_recommendation_toggle)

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
        Text(
            text = stringResource(R.string.settings_daily_recommendation_description),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
        )
    }
}
