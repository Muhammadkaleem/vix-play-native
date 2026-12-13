package com.devbytes.vixplayer.app.ui.player.components

import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.theme.AmoledBackground
import com.devbytes.vixplayer.app.ui.theme.OnScrim
import com.devbytes.vixplayer.app.ui.theme.ScrimStrong

/**
 * Full-bleed graceful error state. Swallows touches so nothing reaches the video
 * surface underneath.
 *
 * [onRetry] is supplied only for recoverable failures (network unreachable / timeout /
 * HTTP status) — the expected case for streamed URLs — and renders a Retry action above
 * Back. Codec-type failures pass it null, since re-preparing won't help.
 */
@Composable
fun ErrorOverlay(
    message: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = AppText.get(R.string.can_t_play_this_video),
    onRetry: (() -> Unit)? = null,
    /** Hands the file to another player — offered when this device can't decode it. */
    onOpenElsewhere: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AmoledBackground.copy(alpha = 0.85f))
            .pointerInput(Unit) { detectTapGestures {} },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_info),
                contentDescription = null,
                tint = OnScrim,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = OnScrim,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = OnScrim.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            if (onRetry != null) {
                Surface(
                    onClick = onRetry,
                    shape = RoundedCornerShape(8.dp),
                    color = ScrimStrong,
                ) {
                    Text(
                        text = stringResource(R.string.retry),
                        style = MaterialTheme.typography.labelLarge,
                        color = OnScrim,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            if (onOpenElsewhere != null) {
                Surface(
                    onClick = onOpenElsewhere,
                    shape = RoundedCornerShape(8.dp),
                    color = ScrimStrong,
                ) {
                    Text(
                        text = stringResource(R.string.open_with_another_app),
                        style = MaterialTheme.typography.labelLarge,
                        color = OnScrim,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            Surface(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                color = ScrimStrong,
            ) {
                Text(
                    text = stringResource(R.string.back),
                    style = MaterialTheme.typography.labelLarge,
                    color = OnScrim,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/**
 * Terminal "finished" state (STATE_ENDED). Swallows touches so the ended frame
 * underneath is inert. Replay is always offered; Play next only when a folder-next
 * exists (else the overlay degrades to Replay + Back). No silent auto-advance.
 */
@Composable
fun EndedOverlay(
    hasNext: Boolean,
    onReplay: () -> Unit,
    onPlayNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AmoledBackground.copy(alpha = 0.85f))
            .pointerInput(Unit) { detectTapGestures {} },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_play),
                contentDescription = null,
                tint = OnScrim,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.finished),
                style = MaterialTheme.typography.titleMedium,
                color = OnScrim,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            EndedAction(iconRes = R.drawable.ic_play, label = stringResource(R.string.replay), onClick = onReplay)
            if (hasNext) {
                Spacer(Modifier.height(12.dp))
                EndedAction(iconRes = R.drawable.ic_next, label = stringResource(R.string.play_next), onClick = onPlayNext)
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                onClick = onBack,
                shape = RoundedCornerShape(8.dp),
                color = ScrimStrong,
            ) {
                Text(
                    text = stringResource(R.string.back),
                    style = MaterialTheme.typography.labelLarge,
                    color = OnScrim,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun EndedAction(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = ScrimStrong,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = OnScrim,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = OnScrim,
            )
        }
    }
}

/** With no touch for this long, the lock prompt fades away (the player stays locked). */
private const val LOCK_PROMPT_HIDE_AFTER_MS = 2_500L

/**
 * The locked player's surface. Locking itself is PlayerScreen's `locked`; this only decides
 * whether the "Swipe up to unlock" prompt (with its lock badge) is on screen:
 *  - shown when the screen locks, and again whenever a finger touches it;
 *  - kept while a finger is down, then faded out after [LOCK_PROMPT_HIDE_AFTER_MS], leaving
 *    a clean video — nothing stays on screen while locked.
 * Hiding the prompt never unlocks. A decisive swipe up unlocks, whether or not the prompt is
 * showing. The overlay takes every touch, so nothing reaches the video or controls beneath it
 * (player gestures are off while locked too).
 */
@Composable
fun LockOverlay(
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val lockedDescription = stringResource(R.string.screen_locked_swipe_up_to_unlock)
    val unlockAction = stringResource(R.string.unlock)
    var showPrompt by remember { mutableStateOf(true) }
    // Bumped by each touch; restarting the effect cancels the previous countdown, so there is
    // only ever one timer.
    var revealKey by remember { mutableIntStateOf(0) }
    var touching by remember { mutableStateOf(false) }
    LaunchedEffect(revealKey, touching) {
        showPrompt = true
        if (!touching) {
            delay(LOCK_PROMPT_HIDE_AFTER_MS)
            showPrompt = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics {
                contentDescription = lockedDescription
                customActions = listOf(CustomAccessibilityAction(unlockAction) { onUnlock(); true })
            }
            // Any touch brings the prompt back and holds it while the finger is down. Watched in
            // the Final pass and never consumed, so the unlock swipe below sees everything; a
            // cancelled gesture arrives as the pointer going up, which ends the hold too.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                    touching = true
                    revealKey++
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        touching = false
                    }
                }
            }
            // A decisive swipe up unlocks.
            .pointerInput(Unit) {
                var total = 0f
                val threshold = 90.dp.toPx()
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total <= -threshold) onUnlock() },
                ) { _, dy -> total += dy }
            },
    ) {
        AnimatedVisibility(
            visible = showPrompt,
            enter = fadeIn(tween(200)) + scaleIn(tween(240), initialScale = 0.85f),
            exit = fadeOut(tween(320)) + scaleOut(tween(320), targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 36.dp),
        ) {
            UnlockPrompt(accent)
        }
    }
}

@Composable
private fun UnlockPrompt(accent: Color) {
    // Compact pill: a bouncing up-chevron, a small accent lock badge, and the label — in one
    // short row anchored at the bottom.
    val bounce = rememberInfiniteTransition(label = "chevron")
    val dy by bounce.animateFloat(
        initialValue = 0f, targetValue = -5f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "bounce",
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(ScrimStrong)
            .padding(start = 12.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_lock), null, tint = OnScrim, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            AppText.get(R.string.swipe_up_to_unlock),
            style = MaterialTheme.typography.labelLarge,
            color = OnScrim,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            painterResource(R.drawable.ic_chevron_down),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp).rotate(180f).offset(y = dy.dp),
        )
    }
}
