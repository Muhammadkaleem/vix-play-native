package com.devbytes.vixplayer.app.ui.audio

import com.devbytes.vixplayer.app.ui.common.AskForNotifications
import androidx.compose.foundation.layout.offset
import com.devbytes.vixplayer.app.ui.player.components.SleepTimerSheet
import com.devbytes.vixplayer.app.player.formatSleepRemaining
import com.devbytes.vixplayer.app.player.SleepTimerState
import com.devbytes.vixplayer.app.player.SleepTimerMode
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import com.devbytes.vixplayer.app.ui.common.joinMeta
import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.player.lyrics.Lyrics
import com.devbytes.vixplayer.app.player.lyrics.LyricsSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.player.components.PlayerSeekBar
import kotlinx.coroutines.delay
import com.devbytes.vixplayer.app.ui.common.screenInsets
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.devbytes.vixplayer.app.ui.common.LocalIsTv

/**
 * Full-screen audio player over the shared app-scoped player.
 *
 * Background playback, notification and lock-screen controls need nothing here:
 * `PlaybackService` is already hosting a `MediaSession` over this same player instance.
 *
 * Shuffle/repeat/next/prev are the engine's own playlist semantics rather than a queue
 * kept alongside it, so the UI can't drift out of sync with what is actually playing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    mediaStoreId: Long = -1L,
    onBack: () -> Unit = {},
    onEqualizerClick: () -> Unit = {},
    onLyricsSettings: () -> Unit = {},
    viewModel: AudioPlayerViewModel = hiltViewModel(),
) {
    val player = viewModel.player
    val context = LocalContext.current
    val lyricsSettings by viewModel.lyricsSettings.collectAsState()
    val lyricsState by viewModel.lyrics.collectAsState()
    // The lyrics view replaces the big artwork; it opens as it was last left while the app runs.
    var showLyrics by rememberSaveable { mutableStateOf(lyricsViewWasOpen) }
    LaunchedEffect(showLyrics) { lyricsViewWasOpen = showLyrics }
    var adjustingTiming by remember { mutableStateOf(false) }
    var lyricsMenu by remember { mutableStateOf(false) }
    // The song the view last opened by itself for, so closing it isn't undone.
    var autoOpenedFor by rememberSaveable { mutableStateOf<String?>(null) }

    // No-op when the library already queued; covers deep-link / notification entry.
    LaunchedEffect(mediaStoreId) { viewModel.ensureQueued(mediaStoreId) }

    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var shuffle by remember { mutableStateOf(player.shuffleModeEnabled) }
    var repeatMode by remember { mutableIntStateOf(player.repeatMode) }
    // Metadata rides on the MediaItem, so it survives transitions with no library lookup.
    var metadata by remember { mutableStateOf(player.mediaMetadata) }
    var positionMs by remember { mutableLongStateOf(player.currentPosition) }
    var durationMs by remember { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onMediaMetadataChanged(newMetadata: MediaMetadata) {
                metadata = newMetadata
            }

            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                durationMs = player.duration.coerceAtLeast(0L)
            }

            override fun onShuffleModeEnabledChanged(enabled: Boolean) {
                shuffle = enabled
            }

            override fun onRepeatModeChanged(mode: Int) {
                repeatMode = mode
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Position drives the seek bar; duration only resolves once the item is prepared.
    LaunchedEffect(Unit) {
        while (true) {
            positionMs = player.currentPosition
            durationMs = player.duration.coerceAtLeast(0L)
            // Lyrics change line on the beat, so they need a finer clock than the seek bar.
            delay(if (showLyrics) 100 else 500)
        }
    }

    // Lyrics off in Settings → the view closes with it.
    LaunchedEffect(lyricsSettings.enabled) { if (!lyricsSettings.enabled) showLyrics = false }

    // "Open lyrics automatically": once per song, when it has synced lyrics.
    LaunchedEffect(lyricsState, lyricsSettings.autoOpen) {
        val s = lyricsState as? LyricsState.Ready ?: return@LaunchedEffect
        if (lyricsSettings.autoOpen && s.found.lyrics is Lyrics.Synced && autoOpenedFor != s.songKey) {
            autoOpenedFor = s.songKey
            showLyrics = true
        }
    }

    // A new song closes the timing bar: its timing is that song's.
    val songKey = when (val s = lyricsState) {
        is LyricsState.Ready -> s.songKey
        is LyricsState.None -> s.songKey
        else -> null
    }
    LaunchedEffect(songKey) { adjustingTiming = false }

    // Counted once per song, when lyrics are actually on screen.
    var loggedFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showLyrics, lyricsState) {
        val s = lyricsState as? LyricsState.Ready ?: return@LaunchedEffect
        if (showLyrics && loggedFor != s.songKey) {
            loggedFor = s.songKey
            Analytics.log(
                context, Analytics.LYRICS_SHOWN,
                "type" to if (s.found.lyrics is Lyrics.Synced) "synced" else "plain",
                "source" to s.found.source.name.lowercase(),
            )
        }
    }

    // Reading along shouldn't let the screen go dark mid-song.
    val view = LocalView.current
    // Music keeps playing with the screen off; its controls live in the notification, which
    // Android 13+ only shows once notifications are allowed. Asked the first time music plays.
    AskForNotifications(enabled = isPlaying, from = "audio_player")

    val keepOn = showLyrics && isPlaying && lyricsSettings.keepScreenOn && lyricsState is LyricsState.Ready
    DisposableEffect(view, keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    // Sleep timer: the app-wide one, also set from the video player; it keeps running when
    // this screen closes.
    val sleep by viewModel.sleepTimer.state.collectAsState()
    var sleepSheet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        viewModel.sleepTimer.fired.collect {
            Toast.makeText(context, AppText.get(R.string.paused_by_sleep_timer), Toast.LENGTH_SHORT).show()
        }
    }
    fun setSleepTimer(mode: SleepTimerMode) {
        viewModel.sleepTimer.set(mode)
        val label = when (mode) {
            is SleepTimerMode.Minutes -> AppText.get(R.string.sleep_timer_min, mode.value)
            SleepTimerMode.EndOfItem -> AppText.get(R.string.sleep_timer_end_of_track)
            SleepTimerMode.Off -> AppText.get(R.string.sleep_timer_off)
        }
        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
    }

    val pickLyrics = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.chooseLyricsFile(uri) {
                Analytics.log(context, Analytics.LYRICS_ACTION, "action" to "chosen")
            }
        }
    }
    val chooseFile: (() -> Unit)? = if (viewModel.canChooseLyrics()) {
        {
            try {
                // .lrc has no MIME type every file manager agrees on, so any file is offered
                // and the contents decide.
                pickLyrics.launch(arrayOf("*/*"))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, AppText.get(R.string.this_device_has_no_file_picker), Toast.LENGTH_SHORT).show()
            }
        }
    } else {
        null
    }

    if (sleepSheet) {
        ModalBottomSheet(onDismissRequest = { sleepSheet = false }) {
            SleepTimerSheet(
                activeMode = sleep.mode,
                onSelect = { setSleepTimer(it); sleepSheet = false },
                endLabel = stringResource(R.string.end_of_track),
            )
        }
    }

    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { Text(if (showLyrics) AppText.get(R.string.lyrics) else AppText.get(R.string.now_playing)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    if (lyricsSettings.enabled) {
                        IconButton(onClick = { showLyrics = !showLyrics }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_lyrics),
                                contentDescription = if (showLyrics) AppText.get(R.string.hide_lyrics) else AppText.get(R.string.show_lyrics),
                                tint = if (showLyrics) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                    SleepTimerButton(sleep, onClick = { sleepSheet = true })
                    IconButton(onClick = onEqualizerClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_equalizer),
                            contentDescription = stringResource(R.string.equalizer),
                        )
                    }
                    if (showLyrics) {
                        Box {
                            IconButton(onClick = { lyricsMenu = true }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_more_vert),
                                    contentDescription = stringResource(R.string.lyrics_options),
                                )
                            }
                            val ready = lyricsState as? LyricsState.Ready
                            DropdownMenu(expanded = lyricsMenu, onDismissRequest = { lyricsMenu = false }) {
                                if (ready?.found?.lyrics is Lyrics.Synced) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.adjust_timing)) },
                                        onClick = { lyricsMenu = false; adjustingTiming = true },
                                    )
                                }
                                if (chooseFile != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (ready != null) AppText.get(R.string.choose_another_lyrics_file) else AppText.get(R.string.choose_a_lyrics_file))
                                        },
                                        onClick = { lyricsMenu = false; chooseFile() },
                                    )
                                }
                                if (ready?.found?.source == LyricsSource.CHOSEN) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.remove_chosen_lyrics)) },
                                        onClick = {
                                            lyricsMenu = false
                                            viewModel.removeChosenLyrics()
                                            Analytics.log(context, Analytics.LYRICS_ACTION, "action" to "removed")
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.lyrics_settings)) },
                                    onClick = { lyricsMenu = false; onLyricsSettings() },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        if (showLyrics) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 24.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AlbumArt(uri = metadata.artworkUri?.toString().orEmpty(), size = 56.dp)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = metadata.title?.toString() ?: AppText.get(R.string.not_playing),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val source = (lyricsState as? LyricsState.Ready)?.found?.source
                        Text(
                            text = listOfNotNull(
                                metadata.artist?.toString(),
                                source?.label?.let { AppText.get(R.string.lyrics_2, it) },
                            ).joinMeta(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LyricsPane(
                    state = lyricsState,
                    positionMs = positionMs,
                    textSize = lyricsSettings.textSize,
                    onSeek = { ms ->
                        player.seekTo(ms)
                        positionMs = ms
                        if (!player.isPlaying) player.play()
                    },
                    onChooseFile = chooseFile,
                    onOpenSettings = onLyricsSettings,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
                val ready = lyricsState as? LyricsState.Ready
                if (adjustingTiming && ready != null && ready.found.lyrics is Lyrics.Synced) {
                    Spacer(Modifier.height(8.dp))
                    LyricsTimingBar(
                        offsetMs = ready.offsetMs,
                        onStep = viewModel::stepLyricsOffset,
                        onReset = { viewModel.setLyricsOffset(0L) },
                        onDone = { adjustingTiming = false },
                    )
                }
                Spacer(Modifier.height(8.dp))
                PlayerControls(
                    player = player,
                    isPlaying = isPlaying,
                    shuffle = shuffle,
                    repeatMode = repeatMode,
                    positionMs = positionMs,
                    durationMs = durationMs,
                )
                Spacer(Modifier.height(8.dp))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AlbumArt(uri = metadata.artworkUri?.toString().orEmpty(), size = 260.dp)

                Spacer(Modifier.height(28.dp))

                Text(
                    text = metadata.title?.toString() ?: AppText.get(R.string.not_playing),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = listOfNotNull(
                        metadata.artist?.toString(),
                        metadata.albumTitle?.toString()?.takeIf { it.isNotBlank() },
                    ).joinMeta(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(24.dp))

                PlayerControls(
                    player = player,
                    isPlaying = isPlaying,
                    shuffle = shuffle,
                    repeatMode = repeatMode,
                    positionMs = positionMs,
                    durationMs = durationMs,
                )
            }
        }
    }
}

/** Seek bar and transport, shared by the artwork and lyrics layouts. */
@Composable
private fun PlayerControls(
    player: Player,
    isPlaying: Boolean,
    shuffle: Boolean,
    repeatMode: Int,
    positionMs: Long,
    durationMs: Long,
) {
    PlayerSeekBar(
        positionMs = positionMs,
        bufferedMs = player.bufferedPosition,
        durationMs = durationMs,
        onSeek = { player.seekTo(it) },
        timecodeColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusRingColor = MaterialTheme.colorScheme.onSurface,
        // Remote / D-pad: the bar takes focus and ←/→ step it.
        onStep = { delta ->
            val max = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
            player.seekTo((player.currentPosition + delta).coerceIn(0L, max))
        },
        modifier = Modifier.fillMaxWidth(),
    )

    Spacer(Modifier.height(12.dp))

    // On TV the remote starts on Play/Pause rather than the top bar's Back.
    val isTv = LocalIsTv.current
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(isTv) { if (isTv) runCatching { playFocus.requestFocus() } }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportButton(
            iconRes = R.drawable.ic_shuffle,
            description = AppText.get(R.string.shuffle),
            active = shuffle,
            onClick = { player.shuffleModeEnabled = !player.shuffleModeEnabled },
        )
        TransportButton(
            iconRes = R.drawable.ic_previous,
            description = AppText.get(R.string.previous),
            onClick = { player.seekToPreviousMediaItem() },
        )
        TransportButton(
            iconRes = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
            description = if (isPlaying) AppText.get(R.string.pause) else AppText.get(R.string.play),
            size = 64,
            onClick = { if (player.isPlaying) player.pause() else player.play() },
            modifier = Modifier.focusRequester(playFocus),
        )
        TransportButton(
            iconRes = R.drawable.ic_next,
            description = AppText.get(R.string.next),
            onClick = { player.seekToNextMediaItem() },
        )
        TransportButton(
            iconRes = if (repeatMode == Player.REPEAT_MODE_ONE) {
                R.drawable.ic_repeat_one
            } else {
                R.drawable.ic_repeat
            },
            description = AppText.get(R.string.repeat),
            active = repeatMode != Player.REPEAT_MODE_OFF,
            onClick = { player.repeatMode = nextRepeatMode(player.repeatMode) },
        )
    }
}

/** Whether the lyrics view was open when the player was last left; process-wide, not saved. */
private var lyricsViewWasOpen = false

/** OFF → ALL → ONE → OFF, the conventional cycle. */
private fun nextRepeatMode(current: Int): Int = when (current) {
    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
    else -> Player.REPEAT_MODE_OFF
}

@Composable
private fun TransportButton(
    iconRes: Int,
    description: String,
    onClick: () -> Unit,
    active: Boolean = false,
    size: Int = 44,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onClick, modifier = modifier.size(size.dp)) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = description,
            tint = if (active) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.size((size * 0.6f).dp),
        )
    }
}

/**
 * The timer button: the clock icon, with the minutes left (or a dot for "end of track") while
 * set. The badge sits outside the button so its round clip doesn't cut the number off.
 */
@Composable
private fun SleepTimerButton(sleep: SleepTimerState, onClick: () -> Unit) {
    val active = sleep.mode != SleepTimerMode.Off
    val description = when (sleep.mode) {
        SleepTimerMode.Off -> stringResource(R.string.sleep_timer)
        is SleepTimerMode.Minutes -> AppText.get(R.string.sleep_timer_2, formatSleepRemaining(sleep.remainingMs))
        SleepTimerMode.EndOfItem -> stringResource(R.string.sleep_timer_end_of_track)
    }
    BadgedBox(
        badge = {
            when (sleep.mode) {
                // Whole minutes left, rounded up (the button's description says it in full).
                is SleepTimerMode.Minutes -> Badge(
                    modifier = Modifier.offset(x = (-10).dp, y = 10.dp),
                ) { Text(((sleep.remainingMs + 59_999) / 60_000).coerceAtLeast(1).toString()) }
                SleepTimerMode.EndOfItem -> Badge(modifier = Modifier.offset(x = (-12).dp, y = 12.dp))
                SleepTimerMode.Off -> Unit
            }
        },
    ) {
        IconButton(onClick = onClick) {
            Icon(
                painter = painterResource(R.drawable.ic_timer),
                contentDescription = description,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
