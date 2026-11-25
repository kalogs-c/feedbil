package com.kalogsc.feedbil.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kalogsc.feedbil.R
import androidx.compose.ui.res.stringResource

/** Shared progress UI for episode and model downloads. */
@Composable
fun DownloadProgress(
    bytes: Long,
    total: Long?,
    modifier: Modifier = Modifier,
) {
    val percent = total?.takeIf { it > 0L }?.let { (bytes * 100 / it).toInt().coerceIn(0, 100) }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = if (percent == null) {
                stringResource(R.string.download_progress_unknown)
            } else {
                stringResource(R.string.download_progress, percent)
            },
            style = MaterialTheme.typography.bodySmall,
        )
        if (percent == null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(
                progress = { percent / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
