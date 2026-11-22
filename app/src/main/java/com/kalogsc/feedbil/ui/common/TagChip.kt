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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.model.Tag
import com.kalogsc.feedbil.ui.theme.tagColorFromHex

/**
 * Pill with the tag's colour dot and name. A selected tag is filled with the
 * theme primary colour; the border and dot stay visible in both states. The
 * clickable area is at least 48 dp tall to keep a comfortable touch target.
 */
@Composable
fun TagChip(
    tag: Tag,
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
                .background(tagColorFromHex(tag.colorHex) ?: colors.outline),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = tag.name,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) colors.onPrimary else colors.onSurface,
        )
    }
}

/** Wraps tag chips in a row with consistent spacing. Order stays caller-controlled. */
@Composable
fun TagChipGrid(
    tags: List<Tag>,
    selectedIds: Set<Long>,
    onToggle: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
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
