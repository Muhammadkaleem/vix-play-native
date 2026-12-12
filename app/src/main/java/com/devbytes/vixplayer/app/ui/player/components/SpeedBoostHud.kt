package com.devbytes.vixplayer.app.ui.player.components

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.player.gesture.BOOST_DEFAULT_SPEED
import com.devbytes.vixplayer.app.player.gesture.BOOST_MINIMIZE_AFTER_MS
import com.devbytes.vixplayer.app.player.gesture.BOOST_SPEEDS
import com.devbytes.vixplayer.app.player.gesture.BoostMove
import com.devbytes.vixplayer.app.player.gesture.SpeedBoostSelector
import com.devbytes.vixplayer.app.player.gesture.boostStartIndex
import com.devbytes.vixplayer.app.ui.theme.OnScrim
import com.devbytes.vixplayer.app.ui.theme.ScrimStrong
import com.devbytes.vixplayer.app.ui.theme.SpeedScale
import kotlinx.coroutines.delay

/**
 * State of a long-press speed boost: whether a hold is on, the speed it picked, and whether
 * the indicator is full or shrunk to its chip. PlayerScreen drives it from the gesture events
 * and applies the speeds to the player; [SpeedBoostHud] draws it.
 *
 * Every change that should expand the indicator sets [expanded] in the same call that reports
 * it, so the first frame of a hold or a swipe is already the right size (no flicker).
 */
@Stable
class SpeedBoostState internal constructor(val speeds: List<Float>) {
    /** True while the finger holds the video. */
    var active by mutableStateOf(false)
        private set

    /** The boosted speed. Kept after release, so the indicator fades out showing it. */
    var speed by mutableFloatStateOf(BOOST_DEFAULT_SPEED)
        private set

    /** The full indicator (with the speed scale) or the small chip. */
    var expanded by mutableStateOf(true)
        internal set

    /** Bumped by every swipe and change of speed; restarts the shrink countdown. */
    var interaction by mutableIntStateOf(0)
        private set

    /** Whether playback was paused when the hold began, so release can pause it again. */
    var wasPaused = false
        private set

    private var selector: SpeedBoostSelector? = null

    /** Starts a hold and returns the speed to play at. */
    fun start(normalSpeed: Float, paused: Boolean): Float {
        val s = SpeedBoostSelector(boostStartIndex(normalSpeed, speeds), speeds)
        selector = s
        speed = s.speed
        wasPaused = paused
        expanded = true
        interaction++
        active = true
        return s.speed
    }

    /** Applies horizontal travel; returns the new speed when it changed, else null. */
    fun move(deltaDp: Float): Float? {
        val s = selector ?: return null
        return when (s.move(deltaDp)) {
            BoostMove.NONE -> null
            BoostMove.MOVED -> {
                expanded = true
                interaction++
                null
            }
            BoostMove.CHANGED -> {
                speed = s.speed
                expanded = true
                interaction++
                s.speed
            }
        }
    }

    /** Ends the hold. Returns false when none was on, so callers can run it unconditionally. */
    fun end(): Boolean {
        if (!active) return false
        active = false
        selector = null
        return true
    }
}

@Composable
fun rememberSpeedBoostState(speeds: List<Float> = BOOST_SPEEDS): SpeedBoostState =
    remember { SpeedBoostState(speeds) }

/**
 * The long-press speed booster's indicator, top centre over the video: a fast-forward mark
 * and the speed, with the speed scale and "Slide to change speed" under it. After
 * [BOOST_MINIMIZE_AFTER_MS] without a swipe or a change of speed it shrinks to just the mark
 * and the speed; a swipe brings the scale back. It takes no touches — the finger stays on
 * the video, which owns the gesture.
 */
@Composable
fun SpeedBoostHud(state: SpeedBoostState, modifier: Modifier = Modifier) {
    LaunchedEffect(state.active, state.interaction) {
        if (state.active) {
            delay(BOOST_MINIMIZE_AFTER_MS)
            state.expanded = false
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val trackWidth = min(300.dp, maxWidth * 0.72f)
        AnimatedVisibility(
            visible = state.active,
            enter = fadeIn(tween(150)) +
                scaleIn(tween(220), initialScale = 0.9f, transformOrigin = TransformOrigin(0.5f, 0f)),
            exit = fadeOut(tween(180)) +
                scaleOut(tween(180), targetScale = 0.95f, transformOrigin = TransformOrigin(0.5f, 0f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                // Below a camera cut-out; the controls are hidden while boosting, so the
                // indicator can sit near the top edge.
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                .padding(top = 24.dp),
        ) {
            BoostIndicator(state, trackWidth)
        }
    }
}

@Composable
private fun BoostIndicator(state: SpeedBoostState, trackWidth: Dp) {
    val speed = state.speed
    val playingAt = stringResource(R.string.playing_at, formatSpeed(speed))
    val markColor by animateColorAsState(SpeedScale.colorFor(speed), tween(180), label = "boostMark")
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(26.dp))
            .background(ScrimStrong)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                contentDescription = playingAt
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_forward),
                contentDescription = null,
                tint = markColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            // The number rolls up when it gets faster and down when it gets slower.
            AnimatedContent(
                targetState = speed,
                transitionSpec = {
                    val faster = targetState > initialState
                    (slideInVertically(tween(180)) { if (faster) it / 2 else -it / 2 } + fadeIn(tween(180))) togetherWith
                        (slideOutVertically(tween(180)) { if (faster) -it / 2 else it / 2 } + fadeOut(tween(120))) using
                        SizeTransform(clip = false)
                },
                label = "boostSpeed",
            ) { value ->
                Text(
                    text = formatSpeed(value),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = OnScrim,
                )
            }
        }
        AnimatedVisibility(
            visible = state.expanded,
            enter = fadeIn(tween(200, delayMillis = 60)) +
                expandIn(tween(260), expandFrom = Alignment.TopCenter),
            exit = fadeOut(tween(120)) +
                shrinkOut(tween(260), shrinkTowards = Alignment.TopCenter),
        ) {
            Column(
                modifier = Modifier
                    .width(trackWidth)
                    .padding(top = 12.dp, bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SpeedDotTrack(
                    speeds = state.speeds,
                    selected = speed,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.slide_to_change_speed),
                    style = MaterialTheme.typography.labelSmall,
                    color = OnScrim.copy(alpha = 0.6f),
                )
            }
        }
    }
}
