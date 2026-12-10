package com.devbytes.vixplayer.app.player.gesture

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private enum class DragAxis { HORIZONTAL, VERTICAL }

/** At least this much of the left/right edge is kept for the system back gesture: a
 *  horizontal drag that starts there is ignored. (Wider where the system reports more.) */
private val EDGE_EXCLUSION = 24.dp

/** At least this much of the top and bottom edge is kept for the system, for devices that
 *  report smaller (or no) bar and gesture areas there. */
private val SYSTEM_EDGE_MIN = 24.dp

/**
 * Strips along the window's edges, in px, where a swipe belongs to the system. With the bars
 * hidden (the player is immersive), a swipe in from the top or bottom brings them back, and
 * Android still delivers that swipe to the app; a horizontal swipe in from a side is the back
 * gesture. The player fills the window, so its coordinates are the window's.
 */
private data class SystemEdges(val top: Int, val bottom: Int, val left: Int, val right: Int)

/** The system's edge strips from the window insets — reported even while the bars are hidden. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun rememberSystemEdges(): SystemEdges {
    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val statusBars = WindowInsets.statusBarsIgnoringVisibility
    val navBars = WindowInsets.navigationBarsIgnoringVisibility
    val mandatory = WindowInsets.mandatorySystemGestures
    val gestures = WindowInsets.systemGestures
    val minEdge = with(density) { SYSTEM_EDGE_MIN.roundToPx() }
    val minSide = with(density) { EDGE_EXCLUSION.roundToPx() }
    return SystemEdges(
        top = maxOf(statusBars.getTop(density), mandatory.getTop(density), minEdge),
        bottom = maxOf(navBars.getBottom(density), mandatory.getBottom(density), minEdge),
        left = maxOf(gestures.getLeft(density, dir), navBars.getLeft(density, dir), minSide),
        right = maxOf(gestures.getRight(density, dir), navBars.getRight(density, dir), minSide),
    )
}

/** While zoomed, a vertical swipe starting within this fraction of the width from either
 *  edge still adjusts brightness (left) / volume (right); drags elsewhere pan the viewport. */
private const val EDGE_ZONE_FRACTION = 0.25f

/**
 * Single owner of all player-surface pointer input.
 *
 * Three detectors, one job each: the pinch (two or more fingers), taps and double-taps
 * ([detectTapGestures]), and the touch loop, which owns everything else one finger does —
 * drags, the long-press and the speed hold it starts. The long-press lives in the touch loop,
 * not in the tap detector, because that loop sees every finger: a press only becomes a
 * long-press while it is the one finger down, still within touch slop, when the system's
 * long-press time runs out. A second finger at any point makes the gesture a pinch for as long
 * as any finger stays down, so the boost can't start during a pinch.
 *
 * The touch loop then turns horizontal travel into [GestureEvent.SpeedHoldChange] and ends
 * the hold exactly once: lifting the finger or a cancelled gesture sends
 * [GestureEvent.SpeedHoldEnd] (its `finally`, so the speed can't stay boosted); a second
 * finger joining sends [GestureEvent.SpeedHoldCancel] — the press was the start of a pinch,
 * so the boost is undone rather than ended. A press that outlasts the long-press time is
 * never a tap (its release is consumed). A quick drag axis-locks to volume/brightness/seek
 * instead. The touch loop consumes moves, so a committed drag never double-fires a tap.
 *
 * A drag that starts in a system edge strip ([SystemEdges]) is left to the system: a swipe
 * in from the top or bottom never moves volume, brightness, the playhead or a zoomed view,
 * and a horizontal swipe in from a side never seeks. Taps and the long-press there work as
 * anywhere else.
 *
 * When [zoomed] is true (pinch-zoom active), a one-finger drag instead pans the
 * viewport as free 2D [GestureEvent.Pan] (a vertical swipe at the left/right edge still
 * adjusts brightness/volume); the seek scrub and speed-hold are suspended until a pinch
 * brings the zoom back to 1x, while double-tap still seeks. A one-finger drag that a second
 * finger turns into a pinch is undone ([GestureEvent.DragCancel]). [zoomed] is read live
 * via [rememberUpdatedState], so crossing 1x never restarts the detectors.
 */
@Composable
fun Modifier.playerGestures(
    enabled: Boolean,
    zoomed: Boolean,
    onEvent: (GestureEvent) -> Unit,
): Modifier {
    val zoomedState = rememberUpdatedState(zoomed)
    val systemEdges = rememberUpdatedState(rememberSystemEdges())
    return this
        // Pinch-zoom. Placed first, and only acts while two or more fingers are down —
        // it consumes nothing at one finger, so the verified single-finger loop below is
        // never starved and the two gestures can't contend.
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var prevDistance = 0f
                while (true) {
                    val event = awaitPointerEvent()
                    val pts = event.changes.filter { it.pressed }
                    if (pts.size < 2) {
                        prevDistance = 0f
                        if (pts.isEmpty()) break else continue
                    }
                    val (a, b) = pts
                    val dist = (a.position - b.position).getDistance()
                    if (prevDistance > 0f && dist > 0f) {
                        onEvent(GestureEvent.Zoom(dist / prevDistance))
                    }
                    prevDistance = dist
                    // Consume so the single-finger loop doesn't also interpret these.
                    pts.forEach { it.consume() }
                }
            }
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            // Taps only: the long-press is the touch loop's (below), which sees every finger.
            // A press the touch loop has claimed (a drag, a long-press, a pinch) consumes its
            // events, which cancels the tap.
            detectTapGestures(
                onTap = { onEvent(GestureEvent.ToggleControls) },
                onDoubleTap = { offset ->
                    val side = if (offset.x < size.width / 2f) SeekSide.LEFT else SeekSide.RIGHT
                    onEvent(GestureEvent.DoubleTapSeek(side))
                },
            )
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            val slop = viewConfiguration.touchSlop
            val longPressMs = viewConfiguration.longPressTimeoutMillis
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // A drag that starts on a control belongs to that control. The seek bar consumes
                // its touch, but this loop used to run anyway: dragging the bar also started the
                // surface scrub, which hid the controls and, on release, moved the video to its
                // own relative target instead of where the finger let go. (Children see the
                // down before this node does; the tap detector above consumes it only later.)
                if (down.isConsumed) return@awaitEachGesture
                // Whatever ends this gesture — the finger lifting, or the pointer input being
                // cancelled (gestures turned off mid-hold, the window losing touch) — a speed
                // hold ends with it.
                val edges = systemEdges.value
                val inSystemEdge =
                    down.position.y < edges.top || down.position.y > size.height - edges.bottom
                val inSideGutter =
                    down.position.x < edges.left || down.position.x > size.width - edges.right
                // The one-finger drag this gesture committed to, until it is committed or cancelled.
                var openAxis: DragAxis? = null
                // A speed hold this gesture started and hasn't ended yet.
                var holding = false
                try {
                    // Zoomed: carve out the brightness/volume edge zones so vertical edge swipes
                    // keep working; everything else pans the viewport (free 2D). The zones are in
                    // container (untransformed) space, so the zoom scale/pan offset never shifts
                    // them. Which branch a drag takes is decided once, at axis-lock, and held for
                    // the rest of the gesture.
                    if (zoomedState.value) {
                        val zonePx = size.width * EDGE_ZONE_FRACTION
                        val inLeftEdge = down.position.x < zonePx
                        val inRightEdge = down.position.x > size.width - zonePx
                        var panning: Boolean? = null // null until the drag declares its direction
                        var ignored = false // started in a system edge strip: the system's swipe
                        var last = down.position
                        var acted = false
                        var pinched = false
                        while (true) {
                            val event = awaitPointerEvent()
                            // A second finger means a pinch — let the pinch detector own it.
                            if (event.changes.count { it.pressed } >= 2) {
                                pinched = true
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                // Held past the long-press time: not a tap (the speed hold is
                                // off while zoomed, so the long-press itself does nothing).
                                if (change.uptimeMillis - down.uptimeMillis >= longPressMs) {
                                    change.consume()
                                }
                                break
                            }
                            if (ignored) {
                                change.consume()
                                continue
                            }
                            if (panning == null) {
                                val dx = change.position.x - down.position.x
                                val dy = change.position.y - down.position.y
                                if (abs(dx) > slop || abs(dy) > slop) {
                                    if (inSystemEdge) {
                                        ignored = true
                                        change.consume()
                                        continue
                                    }
                                    val vertical = abs(dy) > abs(dx)
                                    // Vertical + started in an edge zone → brightness/volume;
                                    // otherwise pan.
                                    panning = !(vertical && (inLeftEdge || inRightEdge))
                                    last = change.position
                                }
                            } else {
                                val delta = change.position - last
                                last = change.position
                                if (panning == true) {
                                    if (delta != Offset.Zero) {
                                        onEvent(GestureEvent.Pan(delta.x, delta.y))
                                        acted = true
                                        change.consume()
                                    }
                                } else {
                                    val frac = -delta.y / size.height
                                    val side = if (inLeftEdge) SeekSide.LEFT else SeekSide.RIGHT
                                    onEvent(GestureEvent.VerticalDrag(side, frac))
                                    acted = true
                                    change.consume()
                                }
                            }
                        }
                        // A pan and a pinch move the same view, so a pan just ends; an edge-zone
                        // volume/brightness drag that became a pinch is undone.
                        if (acted) {
                            onEvent(
                                if (pinched && panning == false) GestureEvent.DragCancel
                                else GestureEvent.DragEnd,
                            )
                        }
                        return@awaitEachGesture
                    }

                    var axis: DragAxis? = null
                    // A drag the system owns (from a top/bottom edge strip, or horizontal from a
                    // side gutter), or a pinch: watched until the finger lifts but never acted on.
                    // Its moves are consumed, which also stops a long-press from firing halfway
                    // through it.
                    var ignored = false
                    var last = down.position
                    var scrubTotal = 0f
                    var dragged = false
                    // The press outlasted the long-press time — alone and still — so it isn't a
                    // tap, whatever it does next.
                    var longPressed = false
                    var lastUptime = down.uptimeMillis
                    while (true) {
                        // While the press is still undecided (no drag, no second finger, no
                        // long-press yet), wait for the next event only until the long-press
                        // time runs out. Running out with the finger still the only one down,
                        // and still within touch slop, is the long-press: it starts the hold.
                        val undecided = axis == null && !ignored && !longPressed
                        val event = if (undecided) {
                            val left = longPressMs - (lastUptime - down.uptimeMillis)
                            withTimeoutOrNull(left.coerceAtLeast(0L)) { awaitPointerEvent() }
                        } else {
                            awaitPointerEvent()
                        }
                        if (event == null) {
                            longPressed = true
                            val pressed = currentEvent.changes.filter { it.pressed }
                            if (pressed.size == 1 && pressed[0].id == down.id) {
                                holding = true
                                last = pressed[0].position
                                onEvent(GestureEvent.SpeedHoldStart)
                            }
                            continue
                        }
                        lastUptime = event.changes.maxOf { it.uptimeMillis }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            // A long-press's release is not a tap.
                            if (longPressed) change.consume()
                            break
                        }

                        // A second finger means a pinch is starting — hand the gesture to the
                        // pinch detector and abandon any single-finger interpretation, so the
                        // leading finger's motion isn't read as volume/brightness/seek while
                        // zooming. A speed hold ends at once. (The zoomed one-finger pan path has
                        // the same guard.)
                        if (!ignored && event.changes.count { it.pressed } >= 2) {
                            // A hold the first finger had started was the start of this pinch,
                            // not a boost: undo it.
                            if (holding) {
                                holding = false
                                onEvent(GestureEvent.SpeedHoldCancel)
                            }
                            // A drag the first finger had already started (a pinch often starts
                            // with one finger moving) is undone, not committed: otherwise its seek
                            // preview stayed on screen, or its volume/brightness change stuck.
                            if (axis != null) onEvent(GestureEvent.DragCancel)
                            axis = null
                            openAxis = null
                            ignored = true
                        }
                        if (ignored) {
                            change.consume()
                            continue
                        }

                        // Speed hold: once the long-press has fired, horizontal travel picks the
                        // speed (right = faster). Measured from where the finger was when the hold
                        // began, in dp, so a stop is the same distance on every screen.
                        if (holding) {
                            val dx = change.position.x - last.x
                            last = change.position
                            if (dx != 0f) onEvent(GestureEvent.SpeedHoldChange(dx.toDp().value))
                            change.consume()
                            continue
                        }

                        if (axis == null) {
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (abs(dx) > slop || abs(dy) > slop) {
                                val horizontal = abs(dx) > abs(dy)
                                // A swipe in from the top or bottom brings back the system bars
                                // (or goes home), and a horizontal one from a side is the back
                                // gesture: those are the system's, not volume/brightness/seek.
                                if (inSystemEdge || (horizontal && inSideGutter)) {
                                    ignored = true
                                    change.consume()
                                    continue
                                }
                                axis = if (horizontal) DragAxis.HORIZONTAL else DragAxis.VERTICAL
                                openAxis = axis
                                last = change.position
                                if (axis == DragAxis.HORIZONTAL) onEvent(GestureEvent.SeekScrubStart)
                            }
                        } else {
                            val delta = change.position - last
                            last = change.position
                            when (axis) {
                                DragAxis.VERTICAL -> {
                                    val frac = -delta.y / size.height
                                    // Report which side; PlayerScreen resolves it to an action
                                    // via the user's bindings. The detection stays binding-blind.
                                    val side = if (down.position.x < size.width / 2f) {
                                        SeekSide.LEFT
                                    } else {
                                        SeekSide.RIGHT
                                    }
                                    onEvent(GestureEvent.VerticalDrag(side, frac))
                                }
                                DragAxis.HORIZONTAL -> {
                                    scrubTotal += delta.x / size.width
                                    // Vertical stray from the drag origin picks the precision tier.
                                    val vertical =
                                        abs(change.position.y - down.position.y) / size.height
                                    onEvent(GestureEvent.SeekScrub(scrubTotal, vertical))
                                }
                            }
                            dragged = true
                            change.consume()
                        }
                    }
                    // Close the drag even when the finger lifted right after it locked (no move
                    // since): a scrub that started always commits, so its preview never lingers.
                    when (axis) {
                        DragAxis.HORIZONTAL -> onEvent(GestureEvent.SeekCommit)
                        DragAxis.VERTICAL -> if (dragged) onEvent(GestureEvent.DragEnd)
                        null -> Unit
                    }
                    openAxis = null
                } finally {
                    if (holding) onEvent(GestureEvent.SpeedHoldEnd)
                    // Cut off mid-drag (gestures turned off, the pointer input cancelled): undo it.
                    if (openAxis != null) onEvent(GestureEvent.DragCancel)
                }
            }
        }
}
