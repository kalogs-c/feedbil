package com.kalogsc.feedbil.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.kalogsc.feedbil.R

/** Sections planned for this page. They are visible but not interactive yet. */
private val plannedSections = listOf(
    R.string.settings_model,
    R.string.settings_retention,
    R.string.settings_background_sync,
    R.string.settings_theme,
)

/** Presentational settings page; the planned sections are non-interactive placeholders. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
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
