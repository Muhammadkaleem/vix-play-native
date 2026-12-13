package com.devbytes.vixplayer.app.ui.player.components

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.theme.OnScrim
import com.devbytes.vixplayer.app.ui.theme.ScrimStrong

/** Height of the Chapters pill; the touch target around it is Material's 48dp. */
private val ActionHeight = 40.dp

/** "Chapters" with its icon, on a dark glass pill. Opens the chapter list. */
@Composable
internal fun HudChaptersPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    HudActionSurface(onClick = onClick, shape = RoundedCornerShape(50), modifier = modifier) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_chapters),
                contentDescription = null,
                tint = OnScrim,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.chapters),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = OnScrim,
                maxLines = 1,
            )
        }
    }
}

/**
 * The pill's surface: the video-surface scrim with a hairline edge (the player stays dark in
 * every theme, so it reads the same in Light and Dark). A remote's focus shows as a white ring
 * with a light fill, like the HUD's other buttons.
 */
@Composable
private fun HudActionSurface(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .then(modifier)
            .height(ActionHeight)
            .clip(shape)
            .background(ScrimStrong)
            .then(if (focused) Modifier.background(OnScrim.copy(alpha = 0.18f)) else Modifier)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) OnScrim else OnScrim.copy(alpha = 0.22f),
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = OnScrim),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * The HUD's bottom controls. The seek bar runs the full width; under it the transport (rewind,
 * play/pause, forward) is centred, with [start] (Lock) at the left end of the same row and [end]
 * (the Chapters pill, then Picture in Picture) at the right end.
 *
 * When the screen is too narrow for them beside the centred transport (a phone held upright with
 * the Chapters pill showing), [start] and [end] get a row of their own between the seek bar and
 * the transport, so nothing overlaps and the transport stays centred. [onExtraRow] reports the
 * height that row adds (0 when there is none).
 */
@Composable
internal fun HudBottomControls(
    seekBar: @Composable () -> Unit,
    transport: @Composable () -> Unit,
    start: @Composable () -> Unit,
    end: @Composable () -> Unit,
    onExtraRow: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Playback controls aren't mirrored in right-to-left languages (Material's bidi rule):
    // the seek bar runs left to right like the timeline, so rewind stays on its left.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        HudBottomLayout(seekBar, transport, start, end, onExtraRow, modifier)
    }
}

@Composable
private fun HudBottomLayout(
    seekBar: @Composable () -> Unit,
    transport: @Composable () -> Unit,
    start: @Composable () -> Unit,
    end: @Composable () -> Unit,
    onExtraRow: (Int) -> Unit,
    modifier: Modifier,
) {
    Layout(
        contents = listOf(seekBar, transport, start, end),
        modifier = modifier,
    ) { (seekSlot, transportSlot, startSlot, endSlot), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val seek = seekSlot.firstOrNull()?.measure(loose.copy(minWidth = loose.maxWidth))
        val transport = transportSlot.firstOrNull()?.measure(loose)
        val start = startSlot.firstOrNull()?.measure(loose)
        val end = endSlot.firstOrNull()?.measure(loose)

        val width = if (constraints.hasBoundedWidth) constraints.maxWidth
        else maxOf(seek?.width ?: 0, (transport?.width ?: 0) + (start?.width ?: 0) + (end?.width ?: 0))
        val gap = 4.dp.roundToPx()
        val sideGap = 12.dp.roundToPx()
        val seekHeight = seek?.height ?: 0
        val transportWidth = transport?.width ?: 0
        val transportHeight = transport?.height ?: 0
        val startWidth = start?.width ?: 0
        val endWidth = end?.width ?: 0
        val startHeight = start?.height ?: 0
        val endHeight = end?.height ?: 0

        val widestSide = maxOf(startWidth, endWidth)
        val oneRow = widestSide == 0 || widestSide + sideGap <= (width - transportWidth) / 2
        if (oneRow) {
            val rowY = seekHeight + gap
            val rowHeight = maxOf(transportHeight, startHeight, endHeight)
            onExtraRow(0)
            layout(width, rowY + rowHeight) {
                seek?.placeRelative(0, 0)
                transport?.placeRelative((width - transportWidth) / 2, rowY + (rowHeight - transportHeight) / 2)
                start?.placeRelative(0, rowY + (rowHeight - startHeight) / 2)
                end?.placeRelative(width - endWidth, rowY + (rowHeight - endHeight) / 2)
            }
        } else {
            val actionsY = seekHeight + gap
            val actionsHeight = maxOf(startHeight, endHeight)
            val transportY = actionsY + actionsHeight + gap
            onExtraRow(actionsHeight + gap)
            layout(width, transportY + transportHeight) {
                seek?.placeRelative(0, 0)
                start?.placeRelative(0, actionsY + (actionsHeight - startHeight) / 2)
                end?.placeRelative(width - endWidth, actionsY + (actionsHeight - endHeight) / 2)
                transport?.placeRelative((width - transportWidth) / 2, transportY)
            }
        }
    }
}
