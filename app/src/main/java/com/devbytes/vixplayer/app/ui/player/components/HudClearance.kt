package com.devbytes.vixplayer.app.ui.player.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.devbytes.vixplayer.app.player.subtitle.LiftedSubtitles
import kotlin.math.roundToInt

/**
 * The room the player's bottom controls take, shared between the HUD (which measures it) and
 * what has to keep clear of it: the subtitles, and the pills that sit just above the seek bar.
 *
 * Written from layout and read only in layout, drawing and effects, so the player screen doesn't
 * recompose on every frame while the controls fade in or out.
 */
@Stable
class HudClearance {
    /** Top of the bottom controls (seek bar and the rows under it), in root pixels; null until laid out. */
    var controlsTop by mutableStateOf<Float?>(null)

    /** Height the button row adds when it can't share the transport row (narrow screens), in pixels. */
    var extraRow by mutableIntStateOf(0)

    /** The player surface's top and height, in root pixels. */
    var surfaceTop by mutableFloatStateOf(0f)
    var surfaceHeight by mutableFloatStateOf(0f)

    /** 0 while the controls are hidden, 1 while they show, eased in between. */
    internal val shown = Animatable(0f)

    /**
     * How far the pills above the seek bar (Skip intro, Next episode, the resume chip) rise
     * right now, in pixels: by the button row's height while it has a row of its own, so they
     * keep their place against the seek bar. 0 whenever the controls are hidden.
     */
    fun pillRaise(): Int = (shown.value * extraRow).roundToInt()
}

/** Matches the controls' own fade, so subtitles and pills move as the controls appear. */
private const val CLEARANCE_MS = 280

/**
 * Keeps [subtitles] clear of the controls: eases [clearance] between hidden and shown with
 * [controlsShown], and hands the subtitles the line they mustn't cross. The pinch zoom is undone
 * on the way, since the subtitles are drawn inside the zoomed picture.
 */
@Composable
fun HudClearanceEffect(
    clearance: HudClearance,
    controlsShown: Boolean,
    subtitles: LiftedSubtitles?,
    zoomScale: () -> Float,
    zoomOffsetY: () -> Float,
) {
    LaunchedEffect(clearance, controlsShown) {
        clearance.shown.animateTo(
            targetValue = if (controlsShown) 1f else 0f,
            animationSpec = tween(CLEARANCE_MS, easing = FastOutSlowInEasing),
        )
    }
    // A little air between the last subtitle line and the seek bar.
    val gap = with(LocalDensity.current) { 12.dp.toPx() }
    LaunchedEffect(clearance, subtitles, gap) {
        val subs = subtitles ?: return@LaunchedEffect
        snapshotFlow {
            val limit = clearance.controlsTop?.let { top ->
                val height = clearance.surfaceHeight
                val scale = zoomScale().takeIf { it > 0f } ?: 1f
                // Root → surface pixels, then undo the zoom (scaled about the centre, then moved).
                val y = top - clearance.surfaceTop - gap
                (y - zoomOffsetY() - height / 2f) / scale + height / 2f
            }
            limit to clearance.shown.value
        }.collect { (limit, progress) -> subs.setLift(limit, progress) }
    }
}
