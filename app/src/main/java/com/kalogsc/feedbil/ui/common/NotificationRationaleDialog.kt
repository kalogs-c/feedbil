package com.kalogsc.feedbil.ui.common

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kalogsc.feedbil.R

/** Shown once before asking for POST_NOTIFICATIONS. */
@Composable
fun NotificationRationaleDialog(
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
    @StringRes titleRes: Int = R.string.download_notification_rationale_title,
    @StringRes bodyRes: Int = R.string.download_notification_rationale_body,
    @StringRes confirmRes: Int = R.string.download_notification_rationale_allow,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = { Text(stringResource(bodyRes)) },
        confirmButton = {
            TextButton(onClick = onAllow) {
                Text(stringResource(confirmRes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
