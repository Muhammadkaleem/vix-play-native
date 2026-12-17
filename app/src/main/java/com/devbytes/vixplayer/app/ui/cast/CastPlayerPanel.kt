package com.devbytes.vixplayer.app.ui.cast

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.cast.CastController
import com.devbytes.vixplayer.app.ui.player.components.PlayerSeekBar
import com.devbytes.vixplayer.app.ui.theme.AmoledBackground
import com.devbytes.vixplayer.app.ui.theme.OnScrim
import com.devbytes.vixplayer.app.ui.theme.ScrimStrong
import kotlinx.coroutines.delay
import kotlin.math.abs

/** Seek step of the panel's rewind / forward buttons, like the player's own. */
private const val CAST_STEP_MS = 10_000L

/** How far the paused local player may drift from the TV before it is moved along. */
private const val LOCAL_SYNC_DRIFT_MS = 5_000L

/**
 * Whether the video player's file is the one playing on the TV.
 */
@Composable
fun isCastingHere(controller: CastController, uri: String): Boolean {
    val state by controller.state.collectAsState()
    val remote by controller.remote.collectAsState()
    return state is CastController.State.Connected && remote?.uri == uri
}

/**
 * Chromecast inside the video player. Draws nothing until the player's file plays on a TV,
 * then covers the screen with "Casting to …" and the TV's own controls.
 *
 * - When a session connects (or another file opens while connected), the file is sent to the
 *   TV from where the local player is, and the local player pauses.
 * - While casting, the paused local player follows the TV's position, so the place this file
 *   is saved at (resume, Continue watching) stays right.
 * - When the session ends, the local player carries on from the TV's position.
 */
@Composable
fun CastPlayerPanel(
    controller: CastController,
    localPlayer: ExoPlayer,
    uri: String,
    title: String,
    isPrivate: Boolean,
    ownsPlayer: () -> Boolean,
    onBack: () -> Unit,
    onOpenDevices: () -> Unit,
    onCastStarted: () -> Unit,
) {
    val context = LocalContext.current
    val state by controller.state.collectAsState()
    val remote by controller.remote.collectAsState()
    val currentUri by rememberUpdatedState(uri)
    val currentTitle by rememberUpdatedState(title)
    val owns by rememberUpdatedState(ownsPlayer)
    val connected = state is CastController.State.Connected
    val casting = connected && remote?.uri == uri

    // Send this file to the TV once connected.
    LaunchedEffect(connected, uri) {
        if (!connected || controller.isCasting(uri)) return@LaunchedEffect
        // Wait (briefly) for this file to be loaded, so its codecs are known for the check.
        var waited = 0
        while (waited < 3_000 && (!owns() || localPlayer.playbackState == Player.STATE_IDLE ||
                (localPlayer.videoFormat == null && localPlayer.audioFormat == null))
        ) {
            delay(100); waited += 100
        }
        if (!owns()) return@LaunchedEffect
        val result = controller.cast(
            CastController.Request(
                uri = uri,
                title = currentTitle,
                positionMs = localPlayer.currentPosition,
                play = localPlayer.playWhenReady,
                resolvedMime = resolvedMime(context, uri),
                isPrivate = isPrivate,
                videoMime = localPlayer.videoFormat?.sampleMimeType,
                audioMime = localPlayer.audioFormat?.sampleMimeType,
            ),
        )
        when (result) {
            is CastController.Result.Started -> {
                localPlayer.pause()
                onCastStarted()
                result.warning?.let { toast(context, it) }
            }
            is CastController.Result.Refused -> toast(context, result.message)
        }
    }

    // Keep the paused local player with the TV.
    LaunchedEffect(casting) {
        while (casting) {
            if (owns()) {
                if (localPlayer.isPlaying) localPlayer.pause()
                val tv = controller.remote.value
                if (tv != null && tv.uri == currentUri &&
                    abs(localPlayer.currentPosition - tv.positionMs) > LOCAL_SYNC_DRIFT_MS
                ) {
                    localPlayer.seekTo(tv.positionMs)
                }
            }
            delay(1_000)
        }
    }

    // Carry on here when the TV stops.
    LaunchedEffect(controller) {
        controller.stopped.collect { last ->
            if (last.uri == currentUri && owns()) {
                localPlayer.seekTo(last.positionMs)
                if (last.isPlaying && !last.ended) localPlayer.play()
            }
        }
    }
    LaunchedEffect(controller) {
        controller.errors.collect { toast(context, it) }
    }

    val tv = remote
    if (!casting || tv == null) return
    val device = (state as? CastController.State.Connected)?.device.orEmpty()
    val subtitlesOn = localPlayer.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBackground.copy(alpha = 0.92f))
            // Touches stay on the panel, away from the player's gestures underneath.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = OnScrim)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = OnScrim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenDevices) {
                Icon(
                    painterResource(R.drawable.ic_cast),
                    stringResource(R.string.cast),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(88.dp).background(ScrimStrong, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_cast),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.cast_casting_to, device),
                style = MaterialTheme.typography.titleMedium,
                color = OnScrim,
                textAlign = TextAlign.Center,
            )
            val note = when {
                tv.buffering -> stringResource(R.string.cast_loading_on_tv)
                tv.ended -> stringResource(R.string.cast_finished_on_tv)
                subtitlesOn -> stringResource(R.string.cast_subtitles_not_sent)
                else -> null
            }
            if (note != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnScrim.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PlayerSeekBar(
                positionMs = tv.positionMs,
                bufferedMs = tv.positionMs,
                durationMs = tv.durationMs,
                onSeek = { controller.player?.seekTo(it) },
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                IconButton(onClick = {
                    controller.player?.let { it.seekTo((tv.positionMs - CAST_STEP_MS).coerceAtLeast(0L)) }
                }) {
                    Icon(painterResource(R.drawable.ic_rewind), stringResource(R.string.rewind), tint = OnScrim)
                }
                Spacer(Modifier.width(24.dp))
                FilledIconButton(
                    onClick = {
                        controller.player?.let { p ->
                            when {
                                tv.ended -> { p.seekTo(0L); p.play() }
                                tv.isPlaying -> p.pause()
                                else -> p.play()
                            }
                        }
                    },
                    modifier = Modifier.size(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        painterResource(if (tv.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                        stringResource(if (tv.isPlaying) R.string.pause else R.string.play),
                        modifier = Modifier.size(32.dp),
                    )
                }
                Spacer(Modifier.width(24.dp))
                IconButton(onClick = {
                    controller.player?.let { p ->
                        val end = tv.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
                        p.seekTo((tv.positionMs + CAST_STEP_MS).coerceAtMost(end))
                    }
                }) {
                    Icon(painterResource(R.drawable.ic_forward), stringResource(R.string.forward), tint = OnScrim)
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { controller.disconnect() },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = OnScrim),
            ) {
                Text(stringResource(R.string.cast_stop))
            }
        }
    }
}

/** The type the system reports for a content:// URI; other schemes have none. */
private fun resolvedMime(context: Context, uri: String): String? =
    if (uri.startsWith("content:")) runCatching { context.contentResolver.getType(Uri.parse(uri)) }.getOrNull() else null

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}
