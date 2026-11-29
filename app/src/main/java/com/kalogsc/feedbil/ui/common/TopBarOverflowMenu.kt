package com.kalogsc.feedbil.ui.common

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kalogsc.feedbil.R

/** One entry in a [TopBarOverflowMenu]. Labels come from string resources. */
data class TopBarMenuItem(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)

/** Keeps the menu wider than its text content. */
private val MENU_MIN_WIDTH = 220.dp
private val MENU_MAX_WIDTH = 280.dp

/**
 * Distance between the menu anchor's trailing edge and the window edge, in pixels. Material 3
 * aligns a dropdown's trailing edge with its anchor, so this gap is used as the menu offset to
 * make the menu end at the screen edge instead. Material 3 adds a positive offset in LTR and
 * subtracts it in RTL, so returning the left-side gap as well keeps both directions aligned.
 */
internal fun topBarMenuEdgeGap(
    anchorLeft: Float,
    anchorWidth: Float,
    windowWidth: Int,
    layoutDirection: LayoutDirection,
): Float =
    if (layoutDirection == LayoutDirection.Ltr) {
        windowWidth - anchorLeft - anchorWidth
    } else {
        anchorLeft
    }

/**
 * Shared three-dot top-bar menu. The button exposes its expanded/collapsed state to TalkBack;
 * item icons are decorative so only the labels are announced.
 */
@Composable
fun TopBarOverflowMenu(items: List<TopBarMenuItem>) {
    var expanded by remember { mutableStateOf(false) }
    // Zero until the anchor is laid out; a click can only happen after that.
    var edgeGap by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val menuStateLabel = stringResource(
        if (expanded) R.string.overflow_menu_expanded else R.string.overflow_menu_collapsed,
    )
    // The popup anchors to the nearest layout node, so measure this Box, not the button.
    Box(
        modifier = Modifier.onGloballyPositioned { coordinates ->
            val gap = topBarMenuEdgeGap(
                anchorLeft = coordinates.positionInWindow().x,
                anchorWidth = coordinates.size.width.toFloat(),
                windowWidth = windowWidth,
                layoutDirection = layoutDirection,
            )
            edgeGap = with(density) { gap.toDp() }
        },
    ) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.semantics { stateDescription = menuStateLabel },
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.action_open_menu),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.requiredWidthIn(min = MENU_MIN_WIDTH, max = MENU_MAX_WIDTH),
            offset = DpOffset(x = edgeGap, y = 0.dp),
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(stringResource(item.labelRes)) },
                    enabled = item.enabled,
                    leadingIcon = {
                        Icon(
                            painter = painterResource(item.iconRes),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        expanded = false
                        item.onClick()
                    },
                )
            }
        }
    }
}
