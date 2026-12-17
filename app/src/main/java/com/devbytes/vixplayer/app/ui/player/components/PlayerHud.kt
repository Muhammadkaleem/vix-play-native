package com.devbytes.vixplayer.app.ui.player.components

import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.media3.exoplayer.ExoPlayer
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.player.chapters.within
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import com.devbytes.vixplayer.app.ui.common.TvSafeHorizontal
import com.devbytes.vixplayer.app.ui.common.TvSafeVertical
import com.devbytes.vixplayer.app.ui.player.PlayerSkin
import com.devbytes.vixplayer.app.ui.theme.AmoledBackground
import com.devbytes.vixplayer.app.ui.theme.OnScrim
import kotlinx.coroutines.delay

@Composable
fun PlayerHud(
    player: ExoPlayer,
    visible: Boolean,
    title: String,
    skin: PlayerSkin,
    onBack: () -> Unit,
    aspectMode: AspectMode,
    orientationLabel: String,
    sleepTimerLabel: String,
    showAudioTrack: Boolean = false,
    showPip: Boolean = false,
    /** Shows the Cast button (a Cast device is nearby or connected). */
    showCast: Boolean = false,
    onCastClick: () -> Unit = {},
    onCycleAspect: () -> Unit = {},
    onCycleOrientation: () -> Unit = {},
    onSpeedClick: () -> Unit = {},
    /** Current speed shown in the HUD when it isn't 1× (null hides it, showing the icon). */
    speedLabel: String? = null,
    onSubtitlesClick: () -> Unit = {},
    onAudioClick: () -> Unit = {},
    onEnterPip: () -> Unit = {},
    onSleepTimerClick: () -> Unit = {},
    onScreenshotClick: () -> Unit = {},
    onFileInfoClick: () -> Unit = {},
    onLockClick: () -> Unit = {},
    onMenuOpenChange: (Boolean) -> Unit = {},
    /** Opens the slide-out options panel (replaces the old overflow dropdown). */
    onMoreClick: () -> Unit = {},
    onScrubbingChange: (Boolean) -> Unit = {},
    /** Supplies scrub-preview frames; null disables the seek-bar thumbnail. */
    frameLoader: (suspend (Long) -> android.graphics.Bitmap?)? = null,
    /** Lock is a touch control (it blocks gestures); a TV remote has none to block. */
    showLock: Boolean = true,
    /** Attached to Play/Pause, so a remote lands there when the controls appear. */
    playFocusRequester: FocusRequester? = null,
    /** The file's chapters, marked on the seek bar; empty when it has none. */
    chapters: List<com.devbytes.vixplayer.app.player.chapters.Chapter> = emptyList(),
    onChaptersClick: (() -> Unit)? = null,
    /** Where the bottom controls are, for what has to keep clear of them (subtitles, pills). */
    clearance: HudClearance? = null,
    modifier: Modifier = Modifier,
) {
    // TV overscan: controls keep clear of edges a TV may crop; the scrim still reaches them.
    val safeArea = if (LocalIsTv.current) {
        Modifier.padding(horizontal = TvSafeHorizontal, vertical = TvSafeVertical)
    } else {
        Modifier
    }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var positionMs by remember { mutableLongStateOf(player.currentPosition) }
    var durationMs by remember { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }
    var bufferedMs by remember { mutableLongStateOf(player.bufferedPosition) }

    LaunchedEffect(player) {
        while (true) {
            isPlaying = player.isPlaying
            positionMs = player.currentPosition
            durationMs = player.duration.coerceAtLeast(0L)
            bufferedMs = player.bufferedPosition
            delay(500)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Gradient scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to AmoledBackground.copy(alpha = 0.65f),
                            0.25f to AmoledBackground.copy(alpha = 0f),
                            0.72f to AmoledBackground.copy(alpha = 0f),
                            1f to AmoledBackground.copy(alpha = 0.85f),
                        )
                    ),
            )

            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // Clear the status bar + any display cutout (notch/punch-hole), so the
                    // top controls never sit under a cutout in immersive mode or landscape.
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .then(safeArea)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.back),
                        tint = OnScrim,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = OnScrim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // Priority top-bar controls (most-used first): Audio track, Subtitles, Speed.
                // Audio track sits first — the clip's audio switcher lives here. (Lock is at the
                // bottom left, beside the transport.)
                if (showCast) {
                    HudButton(onClick = onCastClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_cast),
                            contentDescription = stringResource(R.string.cast),
                            tint = OnScrim,
                        )
                    }
                }
                // Only shown when the media carries a real audio choice (>= 2 tracks).
                if (showAudioTrack) {
                    HudButton(onClick = onAudioClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_audio_track),
                            contentDescription = stringResource(R.string.audio_track),
                            tint = OnScrim,
                        )
                    }
                }
                HudButton(onClick = onSubtitlesClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_subtitles),
                        contentDescription = stringResource(R.string.subtitles),
                        tint = OnScrim,
                    )
                }
                HudButton(onClick = onSpeedClick) {
                    if (speedLabel != null) {
                        // Non-1× — surface the value loudly in the accent colour.
                        Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_speed),
                            contentDescription = stringResource(R.string.playback_speed),
                            tint = OnScrim,
                        )
                    }
                }
                HudButton(onClick = onMoreClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = stringResource(R.string.more_options),
                        tint = OnScrim,
                    )
                }
            }

            // Bottom controls: seek bar, then Lock · transport · Chapters + Picture in Picture.
            val sideInsets = WindowInsets.displayCutout.union(WindowInsets.navigationBars)
            val bottomInsets = sideInsets.only(WindowInsetsSides.Bottom)
            val density = LocalDensity.current
            val direction = LocalLayoutDirection.current
            val sideInset = with(density) {
                maxOf(sideInsets.getLeft(density, direction), sideInsets.getRight(density, direction)).toDp()
            }
            val hasChapters = onChaptersClick != null &&
                remember(chapters, durationMs) { chapters.within(durationMs).isNotEmpty() }
            HudBottomControls(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    // Clear the nav bar + any display cutout so the seek bar / transport
                    // controls aren't clipped by a cutout (esp. in landscape). The sides get the
                    // same inset — the larger one — so Lock and Picture in Picture sit as far
                    // from their edges as each other when the cut-out is on one side only.
                    .windowInsetsPadding(bottomInsets)
                    .padding(horizontal = sideInset)
                    .then(safeArea)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    // Subtitles and the pills above the seek bar keep clear of this.
                    .onGloballyPositioned { clearance?.controlsTop = it.boundsInRoot().top },
                onExtraRow = { clearance?.extraRow = it },
                seekBar = {
                    PlayerSeekBar(
                        positionMs = positionMs,
                        bufferedMs = bufferedMs,
                        durationMs = durationMs,
                        onSeek = { player.seekTo(it) },
                        onScrubbingChange = onScrubbingChange,
                        frameLoader = frameLoader,
                        chapters = chapters,
                        onChaptersClick = onChaptersClick,
                        onStep = { delta ->
                            val max = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                            player.seekTo((player.currentPosition + delta).coerceIn(0L, max))
                            positionMs = player.currentPosition
                        },
                    )
                },
                transport = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HudButton(onClick = { player.seekBack() }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                painter = painterResource(R.drawable.ic_rewind),
                                contentDescription = stringResource(R.string.rewind),
                                tint = OnScrim,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        HudButton(
                            onClick = { if (player.isPlaying) player.pause() else player.play() },
                            modifier = Modifier
                                .size(56.dp)
                                .then(playFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier),
                        ) {
                            Icon(
                                painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                                contentDescription = if (isPlaying) AppText.get(R.string.pause) else AppText.get(R.string.play),
                                tint = OnScrim,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        HudButton(onClick = { player.seekForward() }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                painter = painterResource(R.drawable.ic_forward),
                                contentDescription = stringResource(R.string.forward),
                                tint = OnScrim,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                },
                start = {
                    if (showLock) {
                        HudButton(onClick = onLockClick) {
                            Icon(
                                painter = painterResource(R.drawable.ic_lock),
                                contentDescription = stringResource(R.string.lock_controls),
                                tint = OnScrim,
                            )
                        }
                    }
                },
                end = {
                    // Chapters · Aspect ratio · Picture in Picture, at the bottom right.
                    run {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasChapters && onChaptersClick != null) HudChaptersPill(onClick = onChaptersClick)
                            HudButton(onClick = onCycleAspect) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_aspect),
                                    contentDescription = stringResource(R.string.aspect_ratio) + ": " + aspectMode.label,
                                    tint = OnScrim,
                                )
                            }
                            if (showPip) {
                                HudButton(onClick = onEnterPip) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_pip),
                                        contentDescription = stringResource(R.string.picture_in_picture),
                                        tint = OnScrim,
                                    )
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}

/**
 * An over-video control. Focus (TV remote, D-pad) shows as a white ring with a light fill:
 * Material's own focus layer is too faint against a dark frame to follow from across a room.
 */
@Composable
private fun HudButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    IconButton(
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier.then(
            if (focused) Modifier
                .background(OnScrim.copy(alpha = 0.18f), CircleShape)
                .border(2.dp, OnScrim, CircleShape)
            else Modifier,
        ),
        content = content,
    )
}
