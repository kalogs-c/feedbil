package com.kalogsc.feedbil.ui.articles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.model.Chapter
import com.kalogsc.feedbil.ui.common.PlaybackTimeFormatter

/** Test tag for the interactive scrubber (the inner progress bar is decorative). */
internal const val PODCAST_SCRUBBER_TAG = "podcast_scrubber"

/**
 * Bottom bar for podcast articles: current chapter, progress and play/pause,
 * with a sheet listing every chapter. Position persistence is driven by the
 * ViewModel, never by this composable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PodcastMiniPlayer(
    state: ArticleDetailUiState,
    onPlayPause: () -> Unit,
    onChapterClick: (Chapter) -> Unit,
    onSeek: (Long) -> Unit,
) {
    var showChapters by remember { mutableStateOf(false) }
    var draggingPosition by remember { mutableStateOf<Long?>(null) }
    val player = state.player
    val duration = player.durationMs.coerceAtLeast(0L)
    val isScrubbing = draggingPosition != null
    // A drag belonging to a previous episode must not seek the current one.
    // Duration is deliberately not a key: a late correction must not cancel a
    // live drag; the value is clamped to the new duration on release instead.
    LaunchedEffect(player.mediaId) {
        draggingPosition = null
    }
    val isThisArticle = state.article?.let { player.mediaId == it.id.toString() } ?: false
    val isPlayingThis = player.isPlaying && isThisArticle
    val isLoading = player.isLoading && isThisArticle
    val playingLabel = stringResource(
        when {
            isLoading -> R.string.player_loading
            isPlayingThis -> R.string.player_pause
            else -> R.string.player_play
        },
    )
    val progressLabel = stringResource(
        R.string.player_progress,
        PlaybackTimeFormatter.format(player.positionMs),
        PlaybackTimeFormatter.format(player.durationMs),
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = state.currentChapter?.title
                        ?: stringResource(R.string.player_no_chapter),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { showChapters = true },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.player_chapters))
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                val shownPosition = draggingPosition ?: player.positionMs
                val sliderRange = 0f..duration.toFloat().coerceAtLeast(1f)
                val trackHeight = if (isScrubbing) 10.dp else 4.dp
                val seekEnabled = duration > 0L
                Text(
                    text = PlaybackTimeFormatter.format(shownPosition),
                    style = MaterialTheme.typography.labelSmall,
                )
                // One stable Slider keeps gestures and semantics intact; the
                // custom slots make it a thin line at rest that grows on press.
                Slider(
                    value = shownPosition.toFloat().coerceIn(sliderRange),
                    onValueChange = { draggingPosition = it.toLong() },
                    onValueChangeFinished = {
                        draggingPosition?.let { position -> onSeek(position.coerceIn(0L, duration)) }
                        draggingPosition = null
                    },
                    valueRange = sliderRange,
                    enabled = seekEnabled,
                    track = { sliderState ->
                        ScrubTrack(
                            fraction = sliderState.coercedValueAsFraction,
                            height = trackHeight,
                            enabled = seekEnabled,
                            scrubbing = isScrubbing,
                        )
                    },
                    thumb = { ScrubThumb(isScrubbing) },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .testTag(PODCAST_SCRUBBER_TAG)
                        .semantics { contentDescription = progressLabel },
                )
                Text(
                    text = PlaybackTimeFormatter.format(duration),
                    style = MaterialTheme.typography.labelSmall,
                )
                IconButton(
                    onClick = onPlayPause,
                    enabled = !isLoading,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = playingLabel },
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp).clearAndSetSemantics {},
                            strokeWidth = 2.dp,
                        )
                    } else if (isPlayingThis) {
                        Icon(
                            painter = painterResource(R.drawable.ic_pause),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    if (showChapters) {
        ModalBottomSheet(onDismissRequest = { showChapters = false }) {
            ChapterSheet(
                chapters = state.chapters,
                onChapterClick = { chapter ->
                    showChapters = false
                    onChapterClick(chapter)
                },
            )
        }
    }
}

/**
 * At rest this is the original progress bar: a primary indicator for the
 * played part over a surfaceVariant track. While scrubbing it becomes a thicker
 * rounded bar so the thumb has a visible handle.
 */
@Composable
private fun ScrubTrack(fraction: Float, height: Dp, enabled: Boolean, scrubbing: Boolean) {
    val drawnFraction = if (enabled) fraction else 0f
    if (!scrubbing && enabled) {
        // The inner bar is decorative: without a real duration the host Slider
        // is disabled and already exposes the accessible progress semantics.
        LinearProgressIndicator(
            progress = { drawnFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clearAndSetSemantics {},
        )
        return
    }
    val layoutDirection = LocalLayoutDirection.current
    val inactive = if (enabled) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    }
    val active = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val corner = CornerRadius(size.height / 2f)
        drawRoundRect(color = inactive, cornerRadius = corner, size = Size(size.width, size.height))
        if (drawnFraction > 0f) {
            val activeWidth = size.width * drawnFraction
            // Material3 mirrors the slider in RTL; the fill must follow the thumb.
            val topLeft = if (layoutDirection == LayoutDirection.Rtl) {
                Offset(size.width - activeWidth, 0f)
            } else {
                Offset.Zero
            }
            drawRoundRect(
                color = active,
                topLeft = topLeft,
                cornerRadius = corner,
                size = Size(activeWidth, size.height),
            )
        }
    }
}

/** Hidden until a drag starts, then a normal primary-coloured slider thumb. */
@Composable
private fun ScrubThumb(visible: Boolean) {
    if (visible) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    } else {
        Spacer(Modifier.size(1.dp))
    }
}

@Composable
private fun ChapterSheet(
    chapters: List<Chapter>,
    onChapterClick: (Chapter) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(
            text = stringResource(R.string.player_chapters),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(8.dp))
        if (chapters.isEmpty()) {
            Text(
                text = stringResource(R.string.player_no_chapters),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            chapters.forEach { chapter ->
                val label = stringResource(
                    R.string.player_chapter_row,
                    PlaybackTimeFormatter.format(chapter.startMs),
                    chapter.title,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clickable { onChapterClick(chapter) }
                        .clearAndSetSemantics { contentDescription = label }
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = PlaybackTimeFormatter.format(chapter.startMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(text = chapter.title, style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
