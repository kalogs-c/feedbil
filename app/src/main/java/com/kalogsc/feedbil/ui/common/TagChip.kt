package com.kalogsc.feedbil.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.ui.theme.tagColorFromHex

/**
 * Pill with a colour dot and a label. A selected pill is filled with the theme
 * primary colour; the border and dot stay visible in both states.
 */
@Composable
private fun PillChip(
    label: String,
    dotColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val stateLabel = stringResource(
        if (selected) R.string.tag_selected else R.string.tag_not_selected,
    )
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(CircleShape)
            .background(if (selected) colors.primary else colors.surfaceContainerLow)
            .border(1.dp, if (selected) colors.primary else colors.outline, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { stateDescription = stateLabel }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) colors.onPrimary else colors.onSurface,
        )
    }
}

/** Pill for a user tag, using the tag's colour for the dot. */
@Composable
fun TagChip(
    tag: Tag,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    PillChip(
        label = tag.name,
        dotColor = tagColorFromHex(tag.colorHex) ?: MaterialTheme.colorScheme.outline,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    )
}

/**
 * Fixed first chip of the tag filter: hides articles the user has already
 * opened. Its dot is white while inactive and switches to [onPrimary] on the
 * primary fill so it stays visible when selected.
 */
@Composable
fun UnreadChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    PillChip(
        label = stringResource(R.string.unread_filter_chip_label),
        dotColor = if (selected) colors.onPrimary else Color.White,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    )
}

/** Wraps filter chips in a row with consistent spacing. Order stays caller-controlled. */
@Composable
fun TagChipGrid(
    tags: List<Tag>,
    selectedIds: Set<Long>,
    onToggle: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingContent: @Composable (enabled: Boolean) -> Unit = {},
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        leadingContent(enabled)
        tags.forEach { tag ->
            TagChip(
                tag = tag,
                selected = tag.id in selectedIds,
                enabled = enabled,
                onClick = { onToggle(tag.id) },
            )
        }
    }
}
