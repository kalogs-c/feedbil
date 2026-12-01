package com.kalogsc.feedbil.ui.articles

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.ai.ModelState
import com.kalogsc.feedbil.ai.SummaryError
import com.kalogsc.feedbil.domain.HttpUrlValidator
import com.kalogsc.feedbil.domain.ShareContent
import com.kalogsc.feedbil.domain.ShareTextBuilder
import com.kalogsc.feedbil.domain.model.Article
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.domain.model.DownloadState
import com.kalogsc.feedbil.ui.common.DownloadProgress
import com.kalogsc.feedbil.ui.common.NotificationRationaleDialog
import com.kalogsc.feedbil.ui.common.formatDateTime
import com.kalogsc.feedbil.ui.theme.FeedbilTheme
import kotlinx.coroutines.flow.collect

@Composable
fun ArticleDetailRoute(
    viewModel: ArticleDetailViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val chooserTitle = stringResource(R.string.share_chooser_title)
    val untitled = stringResource(R.string.article_untitled)
    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onNotificationPermissionResult(granted) }
    LaunchedEffect(viewModel) {
        viewModel.requestNotificationPermission.collect {
            requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Share events are one-shot: the chooser is opened once per action and is
    // not reopened on recomposition or when returning from the share sheet.
    // Collection is limited to RESUMED so a slow inference finishing while the
    // app is backgrounded cannot start an activity from the background.
    LaunchedEffect(viewModel, lifecycleOwner, chooserTitle, untitled) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.shareContent.collect { content ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, ShareTextBuilder.build(content, untitled))
                }
                runCatching { context.startActivity(Intent.createChooser(intent, chooserTitle)) }
            }
        }
    }

    // Persist the offset when the screen stops, including on system back.
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                viewModel.savePositionOnExit()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ArticleDetailScreen(
        state = state,
        onBack = onBack,
        onPlayPause = viewModel::onPlayPause,
        onChapterClick = viewModel::onChapterClick,
        onTimestampClick = viewModel::onTimestampClick,
        onRetry = viewModel::retry,
        onSummaryAction = viewModel::onSummaryAction,
        onDownloadModel = viewModel::downloadModel,
        onCancelModelDownload = viewModel::cancelModelDownload,
        onDismissModelDownload = viewModel::dismissModelDownloadDialog,
        onKeepReadingModelDownload = viewModel::keepReadingDuringModelDownload,
        onShareNormal = viewModel::shareNormal,
        onShareAi = viewModel::shareWithAi,
        onConfirmShare = viewModel::confirmShare,
        onCancelSharePreview = viewModel::cancelSharePreview,
        onDismissAiShareFallback = viewModel::dismissAiShareFallback,
        onRequestEpisodeDownload = viewModel::requestEpisodeDownload,
        onCancelEpisodeDownload = viewModel::cancelEpisodeDownload,
        onRemoveEpisodeDownload = viewModel::removeEpisodeDownload,
        onDownloadRationaleAllowed = viewModel::onDownloadRationaleAllowed,
        onDismissDownloadRationale = viewModel::dismissDownloadRationale,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleDetailScreen(
    state: ArticleDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSummaryAction: () -> Unit,
    onDownloadModel: () -> Unit,
    onCancelModelDownload: () -> Unit,
    onDismissModelDownload: () -> Unit,
    onKeepReadingModelDownload: () -> Unit,
    onShareNormal: () -> Unit,
    onShareAi: () -> Unit,
    onConfirmShare: () -> Unit,
    onCancelSharePreview: () -> Unit,
    onDismissAiShareFallback: () -> Unit,
    onRequestEpisodeDownload: () -> Unit,
    onCancelEpisodeDownload: () -> Unit,
    onRemoveEpisodeDownload: () -> Unit,
    onDownloadRationaleAllowed: () -> Unit,
    onDismissDownloadRationale: () -> Unit,
    onPlayPause: () -> Unit,
    onChapterClick: (Chapter) -> Unit,
    onTimestampClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sourceUrl = remember(state.article) {
        state.article?.link?.let(HttpUrlValidator::sanitize)
    }
    // Removing a finished download is destructive and sits next to the AI icon;
    // require a confirmation before calling the ViewModel, like feed deletion.
    var confirmRemoveEpisode by remember { mutableStateOf(false) }
    val loadingLabel = stringResource(R.string.article_detail_loading)
    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (state.article?.audioUrl != null) {
                PodcastMiniPlayer(
                    state = state,
                    onPlayPause = onPlayPause,
                    onChapterClick = onChapterClick,
                    onSeek = onTimestampClick,
                )
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(state.feedName ?: stringResource(R.string.article_detail_title))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (sourceUrl != null) {
                        ShareMenu(
                            shareLoading = state.shareLoading,
                            // Keep the dropdown open while the trailing icon spins;
                            // the preview or fallback dialog replaces it.
                            closeMenuWhen = state.showSharePreview ||
                                    state.showAiShareFallback,
                            onShareNormal = onShareNormal,
                            onShareAi = onShareAi,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val defaultUriHandler = LocalUriHandler.current
        val safeUriHandler = remember(defaultUriHandler) {
            object : UriHandler {
                override fun openUri(uri: String) {
                    runCatching { defaultUriHandler.openUri(uri) }
                }
            }
        }
        CompositionLocalProvider(LocalUriHandler provides safeUriHandler) {
            Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                when {
                    state.isLoading -> CenteredState {
                        CircularProgressIndicator(
                            modifier = Modifier.semantics { contentDescription = loadingLabel },
                        )
                    }

                    state.notFound -> CenteredState {
                        Text(
                            text = stringResource(R.string.article_detail_not_found),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }

                    state.loadFailed -> CenteredState {
                        Text(
                            text = stringResource(R.string.article_detail_error_title),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.article_detail_error_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onRetry) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }

                    state.article != null -> ArticleContent(
                        article = state.article,
                        sourceUrl = sourceUrl,
                        state = state,
                        onSummaryAction = onSummaryAction,
                        onTimestampClick = onTimestampClick,
                        onRequestEpisodeDownload = onRequestEpisodeDownload,
                        onCancelEpisodeDownload = onCancelEpisodeDownload,
                        onRemoveEpisodeDownload = { confirmRemoveEpisode = true },
                    )
                }
            }
        }

        if (state.showDownloadRationale) {
            NotificationRationaleDialog(
                onAllow = onDownloadRationaleAllowed,
                onDismiss = onDismissDownloadRationale,
            )
        }

        if (state.showAiShareFallback) {
            AiShareFallbackDialog(
                modelState = state.modelState,
                onDismiss = onDismissAiShareFallback,
                onShareNormal = onShareNormal,
                onDownloadModel = onDownloadModel,
            )
        }

        if (state.showModelDownloadDialog && !state.showDownloadRationale) {
            ModelDownloadDialog(
                modelState = state.modelState,
                onDownloadModel = onDownloadModel,
                onCancel = onCancelModelDownload,
                onDismiss = onDismissModelDownload,
                onKeepReading = onKeepReadingModelDownload,
            )
        }

        if (confirmRemoveEpisode) {
            AlertDialog(
                onDismissRequest = { confirmRemoveEpisode = false },
                title = { Text(stringResource(R.string.download_episode_remove_title)) },
                text = { Text(stringResource(R.string.download_episode_remove_message)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onRemoveEpisodeDownload()
                            confirmRemoveEpisode = false
                        },
                    ) {
                        Text(stringResource(R.string.action_remove))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmRemoveEpisode = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }

        if (state.showSharePreview) {
            val previewText = state.shareSummary ?: state.shareDraft
            if (previewText != null && sourceUrl != null) {
                // The same builder supplies the preview and the text actually sent.
                SharePreviewDialog(
                    text = ShareTextBuilder.build(
                        ShareContent.Ai(previewText, sourceUrl),
                        stringResource(R.string.article_untitled),
                    ),
                    shareLoading = state.shareLoading,
                    onConfirm = onConfirmShare,
                    onDismiss = onCancelSharePreview,
                )
            }
        }
    }
}

@Composable
private fun ShareMenu(
    shareLoading: Boolean,
    closeMenuWhen: Boolean,
    onShareNormal: () -> Unit,
    onShareAi: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // The menu stays open while inference starts so the loading icon is seen;
    // it closes as soon as the preview (or fallback) takes over.
    LaunchedEffect(closeMenuWhen) {
        if (closeMenuWhen) expanded = false
    }
    val menuStateLabel = stringResource(
        if (expanded) R.string.share_menu_expanded else R.string.share_menu_collapsed,
    )
    val loadingLabel = stringResource(R.string.ai_summary_loading)
    IconButton(
        onClick = { expanded = true },
        modifier = Modifier.semantics { stateDescription = menuStateLabel },
    ) {
        Icon(
            imageVector = Icons.Filled.Share,
            contentDescription = stringResource(R.string.action_share),
        )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_share)) },
            onClick = {
                expanded = false
                onShareNormal()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.share_ai_action)) },
            trailingIcon = {
                if (shareLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp).semantics {
                            contentDescription = loadingLabel
                        },
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_summary_sparkles),
                        contentDescription = null,
                    )
                }
            },
            // Deliberately keep the menu open: the icon is the progress signal
            // until the first streamed token opens the preview.
            onClick = onShareAi,
        )
    }
}

@Composable
private fun AiShareFallbackDialog(
    modelState: ModelState,
    onDismiss: () -> Unit,
    onShareNormal: () -> Unit,
    onDownloadModel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_share_fallback_title)) },
        text = {
            Column {
                Text(stringResource(R.string.ai_share_fallback_message))
                if (modelState is ModelState.NotDownloaded || modelState is ModelState.Failed) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            onDismiss()
                            onDownloadModel()
                        },
                    ) {
                        Text(stringResource(R.string.ai_summary_download_button))
                    }
                }
            }
        },
        confirmButton = {
            // shareNormal() clears the fallback state, so the dialog closes itself.
            TextButton(onClick = onShareNormal) {
                Text(stringResource(R.string.share_without_summary))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

/**
 * Read-only preview of the exact text that will be sent. The share button stays
 * disabled until generation finishes so a partial stream can never be shared.
 */
@Composable
private fun SharePreviewDialog(
    text: String,
    shareLoading: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_preview_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.share_preview_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                SelectionContainer {
                    Text(text = text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !shareLoading) {
                Text(stringResource(R.string.action_share))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/** Download confirmation and progress. Cancel aborts an in-flight download. */
@Composable
private fun ModelDownloadDialog(
    modelState: ModelState,
    onDownloadModel: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onKeepReading: () -> Unit,
) {
    val downloading = modelState is ModelState.Downloading
    // Dismissing never aborts: the transfer belongs to the background worker.
    AlertDialog(
        onDismissRequest = { if (downloading) onKeepReading() else onDismiss() },
        title = { Text(stringResource(R.string.ai_summary_download_title)) },
        text = {
            Column {
                Text(stringResource(R.string.ai_summary_download_description))
                if (modelState is ModelState.Failed) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.ai_summary_download_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (modelState is ModelState.Downloading) {
                    Spacer(Modifier.height(8.dp))
                    DownloadProgress(
                        bytes = modelState.bytes,
                        total = modelState.total,
                    )
                }
            }
        },
        confirmButton = {
            if (downloading) {
                TextButton(onClick = onKeepReading) {
                    Text(stringResource(R.string.download_keep_reading))
                }
            } else {
                TextButton(onClick = onDownloadModel) {
                    Text(stringResource(R.string.ai_summary_download_button))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (downloading) onCancel() else onDismiss() }) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/**
 * Icon-only episode download control in the article metadata row. The icon
 * reflects the current state and a tap runs the matching action; progress is
 * exposed as the button's state description so TalkBack can read it. The ring's
 * own progress semantics are cleared on a wrapper so they do not duplicate that
 * state description.
 */
@Composable
private fun EpisodeDownloadButton(
    download: DownloadState,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
) {
    val downloading = download as? DownloadState.Downloading
    // A missing or zero total means the worker has not reported a size yet;
    // the ring is indeterminate then instead of frozen at zero.
    val fraction = downloading?.total
        ?.takeIf { it > 0L }
        ?.let { total -> (downloading.bytes.toFloat() / total).coerceIn(0f, 1f) }
    val label = stringResource(
        when (download) {
            DownloadState.NotDownloaded, is DownloadState.Failed -> R.string.download_episode_action
            DownloadState.Queued, is DownloadState.Downloading -> R.string.download_episode_cancel
            is DownloadState.Completed -> R.string.download_episode_remove
        },
    )
    val progressLabel = when {
        download == DownloadState.Queued -> stringResource(R.string.download_progress_unknown)
        fraction != null -> stringResource(
            R.string.download_progress,
            (fraction * 100).toInt().coerceIn(0, 100),
        )
        downloading != null -> stringResource(R.string.download_progress_unknown)
        else -> null
    }
    val onClick = when (download) {
        DownloadState.NotDownloaded, is DownloadState.Failed -> onDownload
        DownloadState.Queued, is DownloadState.Downloading -> onCancelDownload
        is DownloadState.Completed -> onRemoveDownload
    }
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics {
                contentDescription = label
                if (progressLabel != null) stateDescription = progressLabel
            },
    ) {
        when (download) {
            DownloadState.NotDownloaded, is DownloadState.Failed -> Icon(
                painter = painterResource(R.drawable.ic_download_notification),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            DownloadState.Queued, is DownloadState.Downloading -> Box(
                modifier = Modifier.clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                if (fraction != null) {
                    CircularProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }
            is DownloadState.Completed -> Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ArticleContent(
    article: Article,
    sourceUrl: String?,
    state: ArticleDetailUiState,
    onSummaryAction: () -> Unit,
    onTimestampClick: (Long) -> Unit,
    onRequestEpisodeDownload: () -> Unit,
    onCancelEpisodeDownload: () -> Unit,
    onRemoveEpisodeDownload: () -> Unit,
) {
    // Feed-provided URLs are untrusted: validate again at the point of use,
    // just like the source URL, before loading or comparing the hero image.
    val heroUrl = remember(article.imageUrl) { HttpUrlValidator.sanitize(article.imageUrl) }
    val blocks = remember(article, heroUrl) {
        ArticleContentFormatter.format(article, timestampsClickable = article.audioUrl != null)
            .withoutHeroDuplicate(heroUrl)
    }
    val uriHandler = LocalUriHandler.current
    val imageDescription = stringResource(R.string.article_detail_image)
    val timestampClick: ((Long) -> Unit)? =
        if (article.audioUrl != null) onTimestampClick else null

    CompositionLocalProvider(LocalTimestampClick provides timestampClick) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            // One selection scope for title, summary and feed text: "Select all"
            // copies the whole article. Foundation does not auto-scroll a
            // selection, so a single drag stays within the visible viewport.
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .widthIn(max = 600.dp),
                ) {
                    Text(
                        text = article.title ?: stringResource(R.string.article_untitled),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    R.string.article_detail_date,
                                    formatDateTime(article.publishedAt),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            article.author?.let { author ->
                                Text(
                                    text = stringResource(R.string.article_detail_author, author),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (article.audioUrl != null) {
                            EpisodeDownloadButton(
                                download = state.downloadState,
                                onDownload = onRequestEpisodeDownload,
                                onCancelDownload = onCancelEpisodeDownload,
                                onRemoveDownload = onRemoveEpisodeDownload,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val summaryActionDescription = stringResource(summaryActionLabel(state))
                        IconButton(
                            onClick = onSummaryAction,
                            enabled = !state.summaryLoading,
                            modifier = Modifier.semantics {
                                contentDescription = summaryActionDescription
                            },
                        ) {
                            if (state.summaryLoading) {
                                CircularProgressIndicator(
                                    // The button label describes loading; the spinner itself is decorative.
                                    modifier = Modifier.size(24.dp).clearAndSetSemantics {},
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_summary_sparkles),
                                    contentDescription = null,
                                )
                            }
                        }
                    }
                    if (state.downloadPermissionDenied && article.audioUrl != null) {
                        Text(
                            text = stringResource(R.string.download_notification_denied),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    heroUrl?.let { imageUrl ->
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = imageDescription,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 1.dp)
                                .clip(MaterialTheme.shapes.small),
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                    SummarySection(state = state)
                    HorizontalDivider()
                    Spacer(Modifier.height(6.dp))

                    if (blocks.isEmpty()) {
                        Text(
                            text = stringResource(R.string.article_detail_no_content),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                    }

                    blocks.forEach { block ->
                        ArticleBlockView(block = block, imageDescription = imageDescription)
                        Spacer(Modifier.height(16.dp))
                    }

                    if (sourceUrl != null) {
                        Button(
                            onClick = { uriHandler.openUri(sourceUrl) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.action_open_original))
                        }
                    }
                }
            }
        }
    }
}

/** The accessible name of the icon reflects the current summary state or action. */
private fun summaryActionLabel(state: ArticleDetailUiState): Int = when {
    state.summaryLoading -> R.string.ai_summary_loading
    state.summary == null -> R.string.ai_summary_action_generate
    state.summaryVisible -> R.string.ai_summary_action_hide
    else -> R.string.ai_summary_action_show
}

/** The summary text and error only; every action lives in the icon button. */
@Composable
private fun SummarySection(state: ArticleDetailUiState) {
    val visibleText = (state.summaryDraft ?: state.summary)
        .takeIf { state.summaryVisible }
    if (visibleText != null || state.summaryError != null) {
        Column(modifier = Modifier.padding(top = 12.dp, bottom = 16.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(16.dp),
            ) {
                if (visibleText != null) {
                    Text(
                        text = stringResource(R.string.ai_summary_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(text = visibleText, style = MaterialTheme.typography.bodyLarge)
                }
                state.summaryError?.let { error ->
                    Text(
                        text = stringResource(summaryErrorMessage(error)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

private fun summaryErrorMessage(error: SummaryError): Int = when (error) {
    SummaryError.EMPTY_CONTENT -> R.string.ai_summary_error_empty
    SummaryError.EMPTY_OUTPUT -> R.string.ai_summary_error_empty_output
    SummaryError.INPUT_TOO_LONG -> R.string.ai_summary_error_input
    SummaryError.MODEL_UNAVAILABLE -> R.string.ai_summary_error_model
    SummaryError.INFERENCE_FAILED -> R.string.ai_summary_error_inference
}

@Composable
private fun CenteredState(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        content = { content() },
    )
}

@Preview(showBackground = true)
@Composable
private fun ArticleDetailScreenPreview() {
    FeedbilTheme {
        ArticleDetailScreen(
            state = ArticleDetailUiState(
                isLoading = false,
                article = Article(
                    id = 1,
                    feedId = 1,
                    guid = null,
                    link = "https://example.com/one",
                    title = "Um título de exemplo",
                    description = "<p>Conteúdo <b>em negrito</b> do feed.</p>",
                    contentHtml = null,
                    author = "Ana",
                    publishedAt = 1_800_000_000_000,
                ),
                summary = "Um resumo curto gerado a partir do conteúdo fornecido pelo feed.",
                summaryVisible = true,
            ),
            onBack = {},
            onRetry = {},
            onSummaryAction = {},
            onDownloadModel = {},
            onCancelModelDownload = {},
            onDismissModelDownload = {},
            onKeepReadingModelDownload = {},
            onShareNormal = {},
            onShareAi = {},
            onConfirmShare = {},
            onCancelSharePreview = {},
            onDismissAiShareFallback = {},
            onRequestEpisodeDownload = {},
            onCancelEpisodeDownload = {},
            onRemoveEpisodeDownload = {},
            onDownloadRationaleAllowed = {},
            onDismissDownloadRationale = {},
            onPlayPause = {},
            onChapterClick = {},
            onTimestampClick = {},
        )
    }
}
