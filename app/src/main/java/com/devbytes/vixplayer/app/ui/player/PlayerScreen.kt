package com.devbytes.vixplayer.app.ui.player

import com.devbytes.vixplayer.app.data.repository.isPrivateUri
import com.devbytes.vixplayer.app.ui.common.SecureWindow
import com.devbytes.vixplayer.app.cast.CastController
import com.devbytes.vixplayer.app.ui.cast.CastPlayerPanel
import com.devbytes.vixplayer.app.ui.cast.CastSheet
import com.devbytes.vixplayer.app.ui.cast.isCastingHere
import com.devbytes.vixplayer.app.ui.common.AppText
import android.content.ComponentName
import androidx.compose.ui.res.stringResource
import android.app.Activity
import android.app.ActivityManager
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ContentValues
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Rational
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.WindowManager
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import com.devbytes.vixplayer.app.ui.player.components.KEY_STEP_MS
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.analytics.PlaybackAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.devbytes.vixplayer.app.MainActivity
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.data.repository.UpNext
import com.devbytes.vixplayer.app.data.repository.VideoFile
import com.devbytes.vixplayer.app.player.AbRepeat
import com.devbytes.vixplayer.app.player.PlaybackService
import com.devbytes.vixplayer.app.player.PlayerOwner
import com.devbytes.vixplayer.app.player.label
import com.devbytes.vixplayer.app.player.introMarkError
import com.devbytes.vixplayer.app.player.CREDITS_COUNTDOWN_S
import com.devbytes.vixplayer.app.player.CreditsSource
import com.devbytes.vixplayer.app.player.CreditsWindow
import com.devbytes.vixplayer.app.player.creditsMarkError
import com.devbytes.vixplayer.app.player.offersNextEpisode
import com.devbytes.vixplayer.app.player.IntroWindow
import com.devbytes.vixplayer.app.player.IntroSettings
import com.devbytes.vixplayer.app.player.candidates
import com.devbytes.vixplayer.app.player.languageOf
import com.devbytes.vixplayer.app.player.planTracks
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import com.devbytes.vixplayer.app.ui.player.components.HudClearanceEffect
import com.devbytes.vixplayer.app.ui.player.components.HudClearance
import com.devbytes.vixplayer.app.player.subtitle.LiftedSubtitles
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import com.devbytes.vixplayer.app.player.gesture.DragAction
import com.devbytes.vixplayer.app.player.gesture.GestureEvent
import com.devbytes.vixplayer.app.player.gesture.SeekPrecision
import com.devbytes.vixplayer.app.player.gesture.SeekSide
import com.devbytes.vixplayer.app.player.gesture.playerGestures
import com.devbytes.vixplayer.app.player.thumbnail.ThumbnailProvider
import com.devbytes.vixplayer.app.ui.player.components.AspectHud
import com.devbytes.vixplayer.app.ui.player.components.AspectMode
import com.devbytes.vixplayer.app.ui.player.components.AudioTrackSheet
import com.devbytes.vixplayer.app.ui.player.components.AudioTrackUi
import com.devbytes.vixplayer.app.ui.player.components.PlayerOptionsPanel
import com.devbytes.vixplayer.app.ui.player.components.PlayerOptionsValues
import com.devbytes.vixplayer.app.ui.player.components.DoubleTapSeekOverlay
import com.devbytes.vixplayer.app.ui.player.components.UpNextOverlay
import com.devbytes.vixplayer.app.ui.player.components.ErrorOverlay
import com.devbytes.vixplayer.app.ui.player.components.FileInfo
import com.devbytes.vixplayer.app.ui.player.components.FileInfoSheet
import com.devbytes.vixplayer.app.ui.player.components.GestureHud
import com.devbytes.vixplayer.app.ui.player.components.GestureHudKind
import com.devbytes.vixplayer.app.ui.player.components.LockOverlay
import com.devbytes.vixplayer.app.ui.player.components.OrientationHud
import com.devbytes.vixplayer.app.ui.player.components.OrientationMode
import com.devbytes.vixplayer.app.ui.player.components.PlayerHud
import com.devbytes.vixplayer.app.ui.player.components.ScreenshotHud
import com.devbytes.vixplayer.app.ui.player.components.ScrubPreview
import com.devbytes.vixplayer.app.ui.player.components.ChapterSheet
import com.devbytes.vixplayer.app.ui.player.components.rememberChapters
import com.devbytes.vixplayer.app.player.chapters.indexAt
import com.devbytes.vixplayer.app.player.chapters.titleAt
import com.devbytes.vixplayer.app.player.chapters.within
import com.devbytes.vixplayer.app.ui.player.components.SleepTimerHud
import com.devbytes.vixplayer.app.ui.player.components.UnsupportedCodecHud
import com.devbytes.vixplayer.app.ui.player.components.prettyCodec
import com.devbytes.vixplayer.app.player.UnsupportedCodecException
import com.devbytes.vixplayer.app.player.unsupportedMime
import com.devbytes.vixplayer.app.player.SleepTimerMode
import com.devbytes.vixplayer.app.player.formatSleepRemaining
import com.devbytes.vixplayer.app.ui.player.components.SleepTimerSheet
import com.devbytes.vixplayer.app.ui.player.components.rememberSpeedBoostState
import com.devbytes.vixplayer.app.ui.player.components.SpeedBoostHud
import com.devbytes.vixplayer.app.ui.player.components.SpeedControlPill
import com.devbytes.vixplayer.app.ui.player.components.formatSpeed
import com.devbytes.vixplayer.app.ui.player.components.ResumeChip
import com.devbytes.vixplayer.app.ui.player.components.SubtitleSheet
import com.devbytes.vixplayer.app.ui.player.components.SubtitleStyleEditor
import com.devbytes.vixplayer.app.ui.player.components.IntroMarkHud
import com.devbytes.vixplayer.app.ui.player.components.NextEpisodePill
import com.devbytes.vixplayer.app.ui.player.components.CreditsMarkHud
import com.devbytes.vixplayer.app.ui.player.components.SkipIntroPill
import com.devbytes.vixplayer.app.ui.player.components.SubtitleSyncHud
import com.devbytes.vixplayer.app.ui.player.components.SubtitleTrackUi
import com.devbytes.vixplayer.app.ui.theme.AmoledBackground
import com.devbytes.vixplayer.app.ui.theme.OnScrim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.roundToInt
import com.devbytes.vixplayer.app.BuildConfig
import com.devbytes.vixplayer.app.data.subtitles.OpenSubtitles
import com.devbytes.vixplayer.app.data.subtitles.SubtitleQuery
import com.devbytes.vixplayer.app.ui.player.components.SubtitleSearchSheet
import android.widget.Toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    uri: String,
    onBack: () -> Unit,
    skin: PlayerSkin = PlayerSkin.Classic,
    /** Another screen loaded a different file into the shared player — leave quietly. */
    onTakenOver: () -> Unit = onBack,
    onOpenEqualizer: () -> Unit = {},
    /** False takes the video picture off the screen (its surface hidden); the player plays on. */
    showVideo: Boolean = true,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    // Synchronous MMKV read — safe on main thread. First, because it records the file's
    // MediaStore id, which the subtitle offset below is read for.
    val resumePos = remember { viewModel.initMedia(uri) }
    // The screen's state (see PlayerScreenState for why it's one object, not locals).
    val ui = remember { PlayerScreenState(viewModel.player, uri, viewModel.getSubtitleOffsetMs()) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isTv = LocalIsTv.current

    // System hooks for vertical-drag gestures.
    val activity = remember { context.findActivity() }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeLevel by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat())
    }
    // The brightness a swipe set for this player; null until the first one, when the screen
    // follows the system setting. Saveable, so a trip to the equalizer and back keeps it. It is
    // only on the window while the player is (see the brightness DisposableEffect below).
    var playerBrightness by rememberSaveable { mutableStateOf<Float?>(null) }
    var brightness by remember { mutableFloatStateOf(playerBrightness ?: systemBrightness(context)) }
    fun applyBrightness(value: Float) {
        brightness = value
        playerBrightness = value
        activity?.window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = value } }
    }
    // Volume and brightness when the current vertical drag began, so a drag that turns into a
    // pinch (GestureEvent.DragCancel) can be undone. Null between drags; never drawn.
    var dragOrigin by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    // Long-press speed booster (MX Player style): hold the video to play faster, slide to pick
    // the speed, let go to return to the normal speed. Never saved — the Speed menu
    // (speedPillOpen below) is where the persisted speed is chosen.
    val speedBoost = rememberSpeedBoostState()
    LaunchedEffect(ui.hudDismissKey) {
        if (ui.hudDismissKey > 0) {
            delay(600)
            ui.hudKind = null
        }
    }

    // Per-file subtitle timing offset. Read synchronously (like resumePos) so prepareFor
    // seeds the holder before prepare() — a remembered offset costs no extra re-prepare.
    val subtitleOffsetHolder = viewModel.subtitleOffset

    // Remappable gesture assignments; PlayerScreen resolves side -> action.
    val bindings by viewModel.gestureBindings.collectAsState()

    // App-scoped player (owned by PlayerController so playback can outlive this Activity).
    // Never released here — only prepared, and paused on exit when appropriate.
    val player = viewModel.player

    // The player is shared by every player screen, and an "open with" from another app stacks a
    // second one over the first. Only the screen whose file is loaded may save its position,
    // pause it or stop it — otherwise a screen left behind writes another file's position under
    // its own episode, or pauses the video that just opened.
    fun ownsPlayer() = player.currentMediaItem?.localConfiguration?.uri?.toString() == ui.currentUri
    // A private file keeps the window out of screenshots and the recent-apps preview.
    SecureWindow(enabled = isPrivateUri(context, ui.currentUri))
    val playerOwner = remember { PlayerOwner(activity?.taskId ?: -1) }
    // Chromecast: while this file plays on a TV, the cast panel covers the player.
    val cast = viewModel.cast
    val castState by cast.state.collectAsState()
    val casting = isCastingHere(cast, ui.currentUri)
    val backgroundPlayback by viewModel.backgroundPlayback.collectAsState()
    val subtitleStyle by viewModel.subtitleStyle.collectAsState()
    val isFavorite by viewModel.isFavorite.collectAsState()
    val canFavorite by viewModel.canFavorite.collectAsState()

    // For a foreign content:// URI (external open) MediaStore has no row to name it, so
    // resolve the display name via OpenableColumns once and hand it to prepareFor as the
    // immediate title. MediaStore URIs still get their canonical name from the async lookup.
    val externalName = remember(uri) {
        queryDisplayName(context, Uri.parse(uri))?.substringBeforeLast('.')
    }

    // Opening a video is one call so per-file state can't leak from the previous one.
    // Externally side-loaded subtitle configs (survive the MediaItem rebuild).
    val externalSubs = remember { mutableStateListOf<MediaItem.SubtitleConfiguration>() }
    // Online subtitle search (OpenSubtitles): offered when this build has an API key.
    val subtitleSearchAvailable = remember { BuildConfig.OPENSUBTITLES_API_KEY.isNotBlank() }

    LaunchedEffect(Unit) {
        // Subtitles added to this file before (from a file or OpenSubtitles) come back with it.
        val remembered = viewModel.rememberedSubtitles()
        externalSubs.addAll(remembered)
        viewModel.prepareFor(uri, ui.subtitleOffsetMs, externalName, playerOwner, remembered)
    }

    // Where the bottom controls sit, for the subtitles and the pills that keep clear of them.
    val hudClearance = remember { HudClearance() }
    val scope = rememberCoroutineScope()

    // Scrub-preview frames. One retriever kept open per file; released on dispose and
    // rebuilt when playNext swaps currentUri.
    val thumbnails = remember(ui.currentUri) { ThumbnailProvider(context, Uri.parse(ui.currentUri)) }
    DisposableEffect(thumbnails) { onDispose { thumbnails.release() } }
    // Keyed on the 5s bucket, so a drag only decodes when it crosses a boundary; the
    // effect's cancellation gives latest-wins for free on a fast drag.
    LaunchedEffect(ui.scrubbing, ui.scrubTargetMs / 5_000L) {
        ui.scrubFrame = if (ui.scrubbing) thumbnails.frameAt(ui.scrubTargetMs) else null
    }
    // Chapters from the file itself (MKV / MP4); re-read when playNext swaps the file.
    val chapters = rememberChapters(ui.currentUri)

    // Rebuild the item with the current external subs, preserving position + play state.
    fun reloadWithSubtitles() {
        val pos = player.currentPosition
        val wasPlaying = player.playWhenReady
        // From the loaded item, so its title (notification, lock screen) survives the rebuild.
        val item = (player.currentMediaItem?.buildUpon() ?: MediaItem.Builder().setUri(ui.currentUri))
            .setSubtitleConfigurations(externalSubs.toList())
            .build()
        player.setMediaItem(item)
        player.prepare()
        player.seekTo(pos)
        player.playWhenReady = wasPlaying
    }

    // Sync-adjust debounced commit. Stepping updates the readout instantly, but the
    // re-prepare (Media3 stamps cue timings at parse time, so a new offset only reaches
    // already-buffered cues via a re-parse) waits for the user to settle.
    LaunchedEffect(ui.pendingOffsetKey) {
        if (ui.pendingOffsetKey > 0) {
            delay(350)
            subtitleOffsetHolder.offsetUs = ui.subtitleOffsetMs * 1_000L
            viewModel.saveSubtitleOffsetMs(ui.subtitleOffsetMs)
            reloadWithSubtitles()
        }
    }
    fun stepSubtitleOffset(deltaMs: Long) {
        ui.subtitleOffsetMs = (ui.subtitleOffsetMs + deltaMs).coerceIn(-60_000L, 60_000L)
        ui.pendingOffsetKey++
    }

    // Styled SSA in MKV goes through libass unless the user overrides embedded styles; that's
    // decided as the file is read, so a change re-reads a file that has SSA subtitles.
    LaunchedEffect(subtitleStyle.overrideEmbedded) {
        if (viewModel.setAssOverride(subtitleStyle.overrideEmbedded) && ui.tracks.hasSsaSubtitles()) {
            reloadWithSubtitles()
        }
    }

    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { picked ->
        if (picked != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    picked,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val name = queryDisplayName(context, picked) ?: picked.lastPathSegment ?: AppText.get(R.string.external)
            externalSubs.add(
                MediaItem.SubtitleConfiguration.Builder(picked)
                    .setMimeType(subtitleMimeFor(name))
                    .setLabel(name)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            )
            reloadWithSubtitles()
            viewModel.rememberSubtitle(picked, name, subtitleMimeFor(name))
        }
    }

    // Resume decision, made once duration is known:
    //  - trivial (<=5s in) → start from 0, no chip;
    //  - finished (>=95%) → start over silently;
    //  - otherwise → seek to saved position and offer a transient Restart chip.
    LaunchedEffect(resumePos) {
        if (resumePos <= 5_000L) return@LaunchedEffect
        // Wait for the length, but not forever: a live stream never reports one and a file that
        // fails to load never will (slow network streams get a generous wait).
        val duration = withTimeoutOrNull(RESUME_WAIT_MS) {
            while (player.duration <= 0L) delay(50)
            player.duration
        } ?: return@LaunchedEffect
        // A live stream has no fixed place to go back to.
        if (player.isCurrentMediaItemLive) return@LaunchedEffect
        if (resumePos >= (duration * 0.95f).toLong()) {
            player.seekTo(0L)
        } else {
            player.seekTo(resumePos)
            ui.showResumeChip = true
        }
    }
    // Auto-dismiss the resume chip — later on TV, where reaching Restart takes a couple of presses.
    LaunchedEffect(ui.showResumeChip) {
        if (ui.showResumeChip) {
            delay(if (isTv) 8_000 else 5_000)
            ui.showResumeChip = false
        }
    }

    // Save position to MMKV every 5 s while playing.
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            if (ownsPlayer()) viewModel.savePositionFast(player.currentPosition)
        }
    }

    LaunchedEffect(ui.currentUri, ui.ended) {
        ui.upNext = viewModel.resolveUpNext(8)
        ui.upNextUri = ui.currentUri
    }
    val nextVideo = ui.upNext.next

    // ── Skip intro ───────────────────────────────────────────────────────────────────────
    // Only episodes of a show (Up Next resolved a show key for this very file) have one —
    // and end credits, found by the same scan, load alongside.
    suspend fun reloadIntro() {
        val key = ui.upNext.showKey.takeIf { ui.upNextUri == ui.currentUri }
        ui.intro = if (key == null) IntroSettings.NONE else viewModel.loadIntro(key, player.duration)
        val found = key?.let { viewModel.loadCredits(it, player.duration) }
        ui.credits = found?.first
        ui.creditsSource = found?.second
        ui.alwaysWatchCredits = key?.let { viewModel.alwaysWatchCredits(it) } == true
    }
    fun saveIntroMarks(episodeOnly: Boolean) {
        val key = ui.upNext.showKey ?: return
        val start = ui.markStartMs ?: return
        val end = ui.markEndMs ?: return
        if (introMarkError(start, end, player.duration) != null) return
        scope.launch {
            viewModel.saveIntro(key, IntroWindow(start, end), episodeOnly)
            Analytics.log(context, Analytics.INTRO_MARKED, "scope" to if (episodeOnly) "episode" else "show")
            reloadIntro()
            ui.showIntroHud = false
            // Just marked while watching it — don't immediately auto-skip what was marked.
            ui.autoSkippedUri = ui.currentUri
        }
    }
    // Load once Up Next knows the show and the duration is known (the window must fit in it).
    LaunchedEffect(ui.currentUri, ui.upNextUri) {
        if (ui.upNextUri != ui.currentUri) return@LaunchedEffect
        withTimeoutOrNull(5_000) { while (player.duration <= 0) delay(200) }
        reloadIntro()
        ui.upNext.showKey?.let { viewModel.startIntroDetection(it) }
    }
    // As soon as this episode's result is in (before the rest of the season), pick it up.
    LaunchedEffect(ui.upNext.showKey, ui.upNextUri == ui.currentUri) {
        val key = ui.upNext.showKey.takeIf { ui.upNextUri == ui.currentUri } ?: return@LaunchedEffect
        viewModel.introEpisodeReady(key).drop(1).collect { reloadIntro() }
    }
    // When a scan finishes, pick up what it found for this episode.
    LaunchedEffect(ui.upNext.showKey, ui.upNextUri == ui.currentUri) {
        val key = ui.upNext.showKey.takeIf { ui.upNextUri == ui.currentUri } ?: return@LaunchedEffect
        viewModel.introDetecting(key).collect { running ->
            if (ui.introDetecting && !running) reloadIntro()
            ui.introDetecting = running
        }
    }
    // The playhead, while there's an intro or credits to judge it against, or the marking panel is open.
    LaunchedEffect(ui.intro.window, ui.showIntroHud, ui.credits, ui.showCreditsHud) {
        while (ui.intro.window != null || ui.showIntroHud || ui.credits != null || ui.showCreditsHud) {
            if (ownsPlayer()) ui.introPositionMs = player.currentPosition
            delay(250)
        }
    }
    // Auto-skip: once per opened file, when the playhead first lands inside the intro.
    LaunchedEffect(ui.introPositionMs) {
        val window = ui.intro.window ?: return@LaunchedEffect
        if (ui.intro.autoSkip && !ui.showIntroHud && ui.autoSkippedUri != ui.currentUri && window.offersSkipAt(ui.introPositionMs)) {
            ui.autoSkippedUri = ui.currentUri
            player.seekTo(window.endMs)
            Analytics.log(context, Analytics.INTRO_SKIP, "source" to "auto")
            ui.showIntroSkipped = true
        }
    }
    LaunchedEffect(ui.showIntroSkipped) {
        if (ui.showIntroSkipped) {
            delay(4_000)
            ui.showIntroSkipped = false
        }
    }

    // Autoplay preferences (single source of truth, shared with Settings).
    val autoplayNext by viewModel.autoplayNext.collectAsState()
    val askBeforePlayingNext by viewModel.askBeforePlayingNext.collectAsState()
    // confirmMode = ask before playing next, but don't autoplay.
    val confirmMode = !autoplayNext && askBeforePlayingNext && nextVideo != null

    // The Play review prompt is asked for when the player is left (review/ReviewPrompter).
    LaunchedEffect(ui.ended) {
        if (ui.ended && !ui.hadPlaybackError && ownsPlayer()) {
            PlaybackAnalytics.videoCompleted(context, ui.currentUri, via = "end")
        }
    }

    // Persisted global playback speed — the stored value drives the player on load
    // and on every pick. A long-press boost returns to this when it ends.
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()
    LaunchedEffect(playbackSpeed) { player.setPlaybackSpeed(playbackSpeed) }

    /** Ends a long-press boost: back to the normal speed, and paused again if it was. */
    fun endSpeedBoost() {
        if (!speedBoost.end()) return
        player.setPlaybackSpeed(playbackSpeed)
        if (speedBoost.wasPaused) player.pause()
    }
    // The gesture layer always ends a hold, but if the screen goes away first (the player is
    // shared app-wide), don't leave the next thing playing fast.
    DisposableEffect(Unit) {
        onDispose { if (speedBoost.end()) player.setPlaybackSpeed(playbackSpeed) }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                ui.isPlaying = playing
                // First time this file actually plays → record it as the most-recent play.
                if (playing && !ui.playedStamped && ownsPlayer()) {
                    ui.playedStamped = true
                    viewModel.markPlayed()
                    PlaybackAnalytics.videoStarted(context, ui.currentUri, upNext = ui.currentUri != uri)
                }
                // Pausing flushes the resume point immediately (steady-state 5s tick
                // is too coarse for a pause-then-exit).
                if (!playing && ownsPlayer()) flushPositionFast(player, viewModel)
            }

            override fun onPlaybackStateChanged(state: Int) {
                ui.isBuffering = state == Player.STATE_BUFFERING
                ui.ended = state == Player.STATE_ENDED
            }

            override fun onPlayerError(error: PlaybackException) {
                ui.playbackError = error
                // A failed playback must never lead into a review prompt.
                ui.hadPlaybackError = true
                // The one curated non-fatal: quantifies the real "plays everything" gap
                // (the FFmpeg go/no-go signal) — a swallowed error the UI shows but no one
                // would otherwise see aggregated. Keyed by code so Crashlytics groups them.
                FirebaseCrashlytics.getInstance().apply {
                    setCustomKey("codec_error", error.errorCodeName)
                    recordException(error)
                }
            }

            override fun onTracksChanged(newTracks: Tracks) {
                ui.tracks = newTracks
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                ui.videoWidth = videoSize.width
                ui.videoHeight = videoSize.height
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                // A user seek lands the resume point somewhere new — flush at once.
                if (reason == Player.DISCONTINUITY_REASON_SEEK && ownsPlayer()) {
                    flushPositionFast(player, viewModel)
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Backgrounding may precede an OS kill — flush the fast (resume) path on ON_STOP.
    // MMKV alone is enough here: resume reads MMKV and it survives process death;
    // the durable Room persist stays on onDispose (deterministic teardown).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, backgroundPlayback, ui.pipMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && ownsPlayer()) {
                flushPositionFast(player, viewModel)
                // Default is to pause on background — this is a video player, and silent
                // continued playback reads as a battery bug. PiP is its own case: the
                // video is still on screen, so it must keep playing.
                if (!backgroundPlayback && !ui.pipMode) player.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Persist to Room on navigation away. The player is app-scoped now, so it is NOT
    // released here — it is stopped, which frees decoders while keeping it usable.
    DisposableEffect(Unit) {
        onDispose {
            if (ownsPlayer()) {
                viewModel.persistPosition(player.currentPosition)
                player.stop()
            }
        }
    }

    // Immersive full-screen — hide the system bars on the player surface (sticky:
    // an edge swipe peeks them, then they auto-hide). Restore on exit, and reset
    // orientation to the device default so the library isn't left rotated.
    DisposableEffect(activity) {
        val controller = activity?.window?.let {
            WindowInsetsControllerCompat(it, it.decorView)
        }
        controller?.apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Swipe brightness belongs to the player: put back on the window when the player shows again
    // (back from the equalizer, say) and taken off when it leaves, so the rest of the app is at
    // the system brightness. Only this player's own value is removed — if another player is
    // already showing with its own brightness, that one stays.
    DisposableEffect(activity) {
        val window = activity?.window
        playerBrightness?.let { b -> window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = b } } }
        onDispose {
            val mine = playerBrightness
            if (window != null && mine != null && window.attributes.screenBrightness == mine) {
                window.attributes = window.attributes.also {
                    it.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }

    LaunchedEffect(ui.orientationHudKey) {
        if (ui.orientationHudKey > 0) {
            ui.showOrientationHud = true
            delay(800)
            ui.showOrientationHud = false
        }
    }

    // Single writer of requestedOrientation (rules in OrientationMode.requestFor). AUTO follows
    // the video's shape and holds the current orientation while the size is unknown (between
    // episodes); a manual override hard-pins the device, even after a Play-next swap.
    LaunchedEffect(ui.videoWidth, ui.videoHeight, ui.orientationMode) {
        if (isTv) return@LaunchedEffect // a TV screen doesn't rotate
        ui.orientationMode.requestFor(ui.videoWidth, ui.videoHeight)?.let { activity?.requestedOrientation = it }
    }

    LaunchedEffect(ui.aspectHudKey) {
        if (ui.aspectHudKey > 0) {
            ui.showAspectHud = true
            delay(800)
            ui.showAspectHud = false
        }
    }

    // Controls visibility state machine:
    //  - auto-hide (3s) only while playing, unlocked, and not "held open";
    //  - pause forces controls shown;
    //  - locked hides the HUD entirely (LockOverlay owns the surface);
    //  - "held open" = an open sheet, the overflow menu, or an active seek-bar
    //    scrub — any user engagement that must not vanish mid-interaction.
    val sheetOpen = ui.currentSheet != null
    val controlsHeldOpen = sheetOpen || ui.optionsPanelOpen || ui.speedPillOpen || ui.seekBarDragging || ui.showIntroHud || ui.showCreditsHud

    // Centralized overlay coordination: the user only sees the control they're using. Any of
    // these "exclusive" surfaces suppresses the standard HUD controls and the resume chip, so
    // overlays never stack. Priority runs modal (panel/sheet) > speed pill > gesture slider
    // (volume/brightness) > surface seek-scrub. (Player gestures are already disabled while the
    // panel is open, so a slider can't fire over it; dragging the seek bar itself is NOT
    // exclusive — its scrub preview is part of the HUD.)
    val gestureSliderActive = ui.hudKind != null
    val exclusiveOverlayActive =
        ui.optionsPanelOpen || ui.speedPillOpen || speedBoost.active || sheetOpen || gestureSliderActive || ui.scrubbing
    LaunchedEffect(ui.controlsVisible, ui.isPlaying, controlsHeldOpen, ui.locked, ui.remoteActivity) {
        if (ui.controlsVisible && ui.isPlaying && !controlsHeldOpen && !ui.locked) {
            delay(3_000)
            ui.controlsVisible = false
        }
    }
    // Pausing always reveals the controls.
    LaunchedEffect(ui.isPlaying) {
        if (!ui.isPlaying) ui.controlsVisible = true
    }

    LaunchedEffect(ui.doubleTapKey) {
        if (ui.doubleTapKey > 0) {
            delay(800)
            ui.doubleTapSide = null
        }
    }

    // Resolved from MediaStore by the ViewModel; slicing the URI yields the numeric id
    // for content:// sources, which is what used to be displayed here.
    val resolvedTitle by viewModel.displayTitle.collectAsState()
    val title = resolvedTitle.ifBlank { AppText.get(R.string.now_playing_2) }

    // In-place swap to the next folder video (reuses the MediaItem-rebuild pattern):
    // re-seed the resume id, clear external subs, start fresh at 0, dismiss the overlay.
    fun playNext(video: VideoFile) {
        val newUri = video.uri.toString()
        ui.currentUri = newUri
        externalSubs.clear()
        viewModel.initMedia(newUri)
        // Offsets are per file — pick up the incoming file's stored value before
        // prepare() so its cues parse at the right offset, not the previous file's.
        ui.subtitleOffsetMs = viewModel.getSubtitleOffsetMs()
        ui.showSyncHud = false
        ui.intro = IntroSettings.NONE
        ui.showIntroHud = false
        ui.showIntroSkipped = false
        ui.credits = null
        ui.creditsSource = null
        ui.showCreditsHud = false
        ui.creditsCountdown = null
        ui.abRepeat = AbRepeat.OFF
        val remembered = viewModel.rememberedSubtitles()
        externalSubs.addAll(remembered)
        viewModel.prepareFor(newUri, ui.subtitleOffsetMs, owner = playerOwner, subtitles = remembered)
        ui.showResumeChip = false
        ui.ended = false
        ui.playedStamped = false
        ui.upNext = UpNext.NONE
        ui.autoplaySuppressed = false
        // Fresh file → fresh error-tracking for the review signal (a prior file's error
        // shouldn't suppress a prompt after this one plays cleanly to the end).
        ui.hadPlaybackError = false
        // A zoom is a "look closer at this shot" intent tied to the current file; a new
        // video (likely a different resolution) starts un-zoomed and centred.
        ui.zoomScale = 1f
        ui.zoomOffset = Offset.Zero
    }

    // How the end-of-video screen was answered — Up Next acceptance, split by episodes.
    fun logUpNext(result: String) = Analytics.log(
        context, Analytics.UP_NEXT_RESULT, "result" to result, "episodic" to (ui.upNext.showTitle != null),
    )

    // Autoplay auto-advance: when the video ends with autoplay on and a next video exists,
    // count down (giving a Cancel/Not Now window) then advance. Suppressed per-transition by
    // Not Now/Cancel. Repeat-one never reaches here (the player loops instead of ending).
    LaunchedEffect(ui.ended, autoplayNext, nextVideo, ui.autoplaySuppressed) {
        if (ui.ended && autoplayNext && nextVideo != null && !ui.autoplaySuppressed) {
            var n = 5
            ui.autoCountdown = n
            while (n > 0) {
                delay(1000)
                n--
                ui.autoCountdown = n
            }
            ui.autoCountdown = null
            nextVideo?.let {
                logUpNext("autoplay")
                playNext(it)
            }
        } else {
            ui.autoCountdown = null
        }
    }

    LaunchedEffect(ui.currentSheet) {
        if (ui.currentSheet is PlayerSheet.FileInfo && ui.fileInfo == null) {
            val vf = viewModel.loadFileInfo()
            val videoFormat = player.videoFormat
            val size = player.videoSize
            ui.fileInfo = FileInfo(
                name = vf?.name ?: title,
                path = vf?.path,
                sizeBytes = vf?.sizeBytes?.takeIf { it > 0 },
                durationMs = (vf?.durationMs?.takeIf { it > 0 }) ?: player.duration.takeIf { it > 0 },
                width = size.width.takeIf { it > 0 },
                height = size.height.takeIf { it > 0 },
                videoCodecMime = videoFormat?.sampleMimeType,
                audioCodecMime = player.audioFormat?.sampleMimeType,
                frameRate = videoFormat?.frameRate?.takeIf { it > 0f },
                videoDecoder = viewModel.videoDecoder.value,
                audioDecoder = viewModel.audioDecoder.value,
                unsupportedVideoMime = ui.unsupportedVideoMime,
                unsupportedAudioMime = ui.unsupportedAudioMime,
            )
        }
    }

    LaunchedEffect(ui.codecHudKey) {
        if (ui.codecHudKey > 0) {
            ui.showCodecHud = true
            delay(4_000)
            ui.showCodecHud = false
        }
    }
    // Unsupported codec = a track no renderer can decode. ExoPlayer raises no error for it
    // (it just leaves the track unselected), so detect it from the track list: audio →
    // one transient pill per file (the video still plays), video → terminal overlay (there
    // is nothing to watch). Both record a non-fatal so Crashlytics counts how often the
    // excluded AC-3/DTS decoders bite — the data the "revisit at 1.0" decision needs.
    LaunchedEffect(ui.tracks, ui.currentUri) {
        ui.unsupportedVideoMime = ui.tracks.unsupportedMime(C.TRACK_TYPE_VIDEO)
        ui.unsupportedAudioMime = ui.tracks.unsupportedMime(C.TRACK_TYPE_AUDIO)
        val audioMime = ui.unsupportedAudioMime ?: return@LaunchedEffect
        val key = "${ui.currentUri}|$audioMime"
        if (ui.notifiedUnsupportedFor == key) return@LaunchedEffect
        ui.notifiedUnsupportedFor = key
        ui.codecHudLabel = AppText.get(R.string.no_audio_this_device_can_t_play, prettyCodec(audioMime))
        ui.codecHudKey++
        Log.w("PlayerScreen", "Unsupported audio codec: $audioMime")
        FirebaseCrashlytics.getInstance().apply {
            setCustomKey("unsupported_codec", audioMime)
            recordException(UnsupportedCodecException(audioMime, "audio"))
        }
    }
    LaunchedEffect(ui.unsupportedVideoMime, ui.currentUri) {
        val mime = ui.unsupportedVideoMime ?: return@LaunchedEffect
        // Without this the audio keeps playing under the overlay and runs into Up Next.
        player.pause()
        FirebaseCrashlytics.getInstance().apply {
            setCustomKey("unsupported_codec", mime)
            recordException(UnsupportedCodecException(mime, "video"))
        }
    }

    // Presentational subtitle track list, derived from the live tracks snapshot.
    val subtitleTracks = remember(ui.tracks) {
        buildList {
            ui.tracks.groups.forEachIndexed { groupIndex, group ->
                if (group.type == C.TRACK_TYPE_TEXT) {
                    for (trackIndex in 0 until group.length) {
                        val format = group.getTrackFormat(trackIndex)
                        val label = format.label
                            ?: format.language?.let { Locale.forLanguageTag(it).displayName.ifBlank { null } }
                            ?: AppText.get(R.string.track, groupIndex + 1, trackIndex + 1)
                        add(
                            SubtitleTrackUi(
                                id = "$groupIndex:$trackIndex",
                                label = label,
                                selected = group.isTrackSelected(trackIndex),
                            )
                        )
                    }
                }
            }
        }
    }
    val subtitlesDisabled = subtitleTracks.none { it.selected }

    fun selectSubtitle(id: String) {
        val (groupIndex, trackIndex) = id.split(":").map { it.toInt() }
        val group = ui.tracks.groups[groupIndex]
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
    }

    fun disableSubtitles() {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    // Presentational audio track list, derived from the live tracks snapshot. Unlike
    // subtitles there's no "Off" (a video always plays one audio track); the picker
    // only surfaces when there's a real choice (>= 2 tracks).
    val audioTracks = remember(ui.tracks) {
        buildList {
            ui.tracks.groups.forEachIndexed { groupIndex, group ->
                if (group.type == C.TRACK_TYPE_AUDIO) {
                    for (trackIndex in 0 until group.length) {
                        val format = group.getTrackFormat(trackIndex)
                        val label = format.label
                            ?: format.language?.let { Locale.forLanguageTag(it).displayName.ifBlank { null } }
                            ?: AppText.get(R.string.track, groupIndex + 1, trackIndex + 1)
                        add(
                            AudioTrackUi(
                                id = "$groupIndex:$trackIndex",
                                label = label,
                                selected = group.isTrackSelected(trackIndex),
                            )
                        )
                    }
                }
            }
        }
    }

    fun selectAudioTrack(id: String) {
        val (groupIndex, trackIndex) = id.split(":").map { it.toInt() }
        val group = ui.tracks.groups[groupIndex]
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
            .build()
    }

    // Once per file, when its tracks are listed: the show's remembered audio/subtitle choice,
    // else "Turn on subtitles automatically" (see planTracks). Waits until Up Next knows this
    // file's show, and checks the tracks are this file's, not the episode just left. Once only,
    // so a pick in the sheet holds for the rest of the file.
    val autoSubtitles by viewModel.autoSubtitles.collectAsState()
    var tracksPlanned by remember(ui.currentUri) { mutableStateOf(false) }
    LaunchedEffect(ui.currentUri, ui.tracks, ui.upNextUri, autoSubtitles) {
        val ready = ui.upNextUri == ui.currentUri && ui.tracks.groups.isNotEmpty() && ui.tracks == player.currentTracks &&
            player.currentMediaItem?.localConfiguration?.uri?.toString() == ui.currentUri
        if (tracksPlanned || !ready) return@LaunchedEffect
        tracksPlanned = true
        val remembered = ui.upNext.showKey?.let { viewModel.rememberedTracks(it) }
        val plan = planTracks(
            ui.tracks.candidates(C.TRACK_TYPE_AUDIO), ui.tracks.candidates(C.TRACK_TYPE_TEXT),
            remembered, autoSubtitles, Locale.getDefault(),
        )
        plan.audioId?.let(::selectAudioTrack)
        if (plan.subtitlesOff) disableSubtitles() else plan.subtitleId?.let(::selectSubtitle)
    }

    // Picture-in-Picture — only on API 26+ devices that advertise the feature.
    val supportsPip = remember {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    // The one in-PiP control (touch doesn't reach the surface there): a play/pause
    // RemoteAction routes through this receiver to toggle the player.
    DisposableEffect(supportsPip) {
        if (!supportsPip) return@DisposableEffect onDispose { }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                if (player.isPlaying) player.pause() else player.play()
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(ACTION_PIP_TOGGLE),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    fun enterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            activity.enterPictureInPictureMode(
                buildPipParams(context, ui.videoWidth, ui.videoHeight, player.isPlaying)
            )
        }
    }

    // Register the leave-hint contract with the Activity while on screen; clear on exit.
    val pipController = remember(activity) { (activity as? MainActivity)?.pipController }
    DisposableEffect(pipController) {
        pipController?.onModeChanged = { ui.pipMode = it }
        onDispose {
            pipController?.canEnterPip = { false }
            pipController?.buildParams = { null }
            pipController?.onModeChanged = {}
        }
    }
    // Taken over (see PlayerOwner): the player still holds this file's position, so save it
    // in both stores first, then leave the player screen. A PiP window would go on showing
    // the other file: when the new screen opened inside this PiP task (an "open with" that
    // asks for a new task joins ours), the task stays in PiP, so re-launch the task's own
    // root intent — like a launcher tap, that brings it back full screen with the new screen
    // on top (moveTaskToFront doesn't leave PiP); when it opened elsewhere, close this activity.
    val currentOnTakenOver by rememberUpdatedState(onTakenOver)
    SideEffect {
        playerOwner.onTakenOver = { byTaskId ->
            val position = player.currentPosition
            scope.launch {
                if (position > 0) viewModel.persistPositionNow(position)
                val host = activity
                when {
                    host == null || !ui.pipMode -> currentOnTakenOver()
                    byTaskId == host.taskId -> {
                        host.taskBaseIntent()?.let { base ->
                            runCatching {
                                host.startActivity(
                                    Intent(base).addFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                                    )
                                )
                            }
                        }
                        currentOnTakenOver()
                    }
                    else -> host.finish()
                }
            }
        }
    }
    DisposableEffect(Unit) { onDispose { viewModel.releaseOwner(playerOwner) } }

    // Keep the auto-enter predicate + params fresh with current playback state.
    LaunchedEffect(pipController, supportsPip, ui.isPlaying, ui.playbackError, ui.ended, ui.videoWidth, ui.videoHeight) {
        pipController?.canEnterPip = { supportsPip && ui.isPlaying && ui.playbackError == null && !ui.ended && ownsPlayer() }
        pipController?.buildParams = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                buildPipParams(context, ui.videoWidth, ui.videoHeight, ui.isPlaying)
            else null
        }
    }
    // While in PiP, refresh the params so the action icon flips play↔pause.
    LaunchedEffect(ui.pipMode, ui.isPlaying) {
        if (ui.pipMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity?.setPictureInPictureParams(
                buildPipParams(context, ui.videoWidth, ui.videoHeight, ui.isPlaying)
            )
        }
    }

    // Sleep timer: the app-wide SleepTimer counts down and pauses (it outlives this screen and
    // is shared with the music player); this screen shows it and flashes a pill on changes.
    val sleep by viewModel.sleepTimer.state.collectAsState()
    LaunchedEffect(ui.sleepHudKey) {
        if (ui.sleepHudKey > 0) {
            ui.showSleepHud = true
            delay(1_200)
            ui.showSleepHud = false
        }
    }

    fun setSleepTimer(mode: SleepTimerMode) {
        ui.sleepPausedByTimer = false
        viewModel.sleepTimer.set(mode)
        ui.sleepHudLabel = when (mode) {
            is SleepTimerMode.Minutes -> AppText.get(R.string.sleep_timer_min, mode.value)
            SleepTimerMode.EndOfItem -> AppText.get(R.string.sleep_timer_end_of_video)
            SleepTimerMode.Off -> AppText.get(R.string.sleep_timer_off)
        }
        ui.sleepHudKey++
    }

    // The timer paused playback: say so, and don't offer Replay / Up Next over it.
    LaunchedEffect(Unit) {
        viewModel.sleepTimer.fired.collect {
            ui.sleepPausedByTimer = true
            ui.sleepHudLabel = AppText.get(R.string.paused_by_sleep_timer)
            ui.sleepHudKey++
        }
    }

    // ── End credits → next episode (phase 4) ──────────────────────────────────────────────
    // From the credits' start: "Watch credits" / "Next episode". With autoplay on, Next episode
    // counts down — only while the video plays, and not when the sleep timer is set to stop
    // at the end of this one. Moving on saves this episode as watched to the end.
    val offerNextEpisode = offersNextEpisode(
        credits = ui.credits,
        positionMs = ui.introPositionMs,
        durationMs = player.duration,
        hasNext = nextVideo != null && ui.upNext.showKey != null,
        watchingCredits = ui.alwaysWatchCredits || ui.watchingCreditsUri == ui.currentUri,
    ) && !ui.showIntroHud && !ui.showCreditsHud && !ui.locked && !ui.pipMode && ui.playbackError == null && !ui.ended
    fun nextFromCredits(result: String) {
        val next = nextVideo ?: return
        // Hide the pill and stop the countdown now, so a second tap during the save can't start it twice.
        ui.credits = null
        PlaybackAnalytics.videoCompleted(context, ui.currentUri, via = "credits")
        scope.launch {
            viewModel.finishEpisode(player.duration)
            logUpNext(result)
            playNext(next)
        }
    }
    LaunchedEffect(offerNextEpisode, autoplayNext, sleep.mode) {
        if (!offerNextEpisode || !autoplayNext || sleep.mode is SleepTimerMode.EndOfItem) {
            ui.creditsCountdown = null
            return@LaunchedEffect
        }
        var left = CREDITS_COUNTDOWN_S
        ui.creditsCountdown = left
        while (left > 0) {
            delay(1_000)
            if (player.isPlaying) left--
            ui.creditsCountdown = left
        }
        nextFromCredits("credits_autoplay")
    }

    // Self-describing overflow label: idle name, or the live remaining / mode when armed.
    val sleepTimerLabel = when (sleep.mode) {
        SleepTimerMode.Off -> AppText.get(R.string.sleep_timer)
        is SleepTimerMode.Minutes -> AppText.get(R.string.sleep_timer_2, formatSleepRemaining(sleep.remainingMs))
        SleepTimerMode.EndOfItem -> AppText.get(R.string.sleep_timer_end_of_video)
    }

    // ── Options panel: repeat mode, share, and the tiles' live value labels ──
    // A–B repeat: while both ends are set, jump back to A on reaching B. Polled only while a
    // loop is on, like the intro checks.
    LaunchedEffect(ui.abRepeat) {
        if (!ui.abRepeat.looping) return@LaunchedEffect
        while (true) {
            ui.abRepeat.jumpFrom(player.currentPosition)?.let { player.seekTo(it) }
            delay(100)
        }
    }

    fun cycleRepeat() {
        val next = when (ui.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        player.repeatMode = next
        ui.repeatMode = next
    }
    val repeatLabel = when (ui.repeatMode) {
        Player.REPEAT_MODE_ONE -> AppText.get(R.string.one)
        Player.REPEAT_MODE_ALL -> AppText.get(R.string.all)
        else -> AppText.get(R.string.off)
    }

    fun shareVideo() {
        runCatching {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "video/*"
                putExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri.parse(ui.currentUri))
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(android.content.Intent.createChooser(send, null))
        }
    }

    val panelValues = PlayerOptionsValues(
        speedLabel = run {
            val s = playbackSpeed
            (if (s == s.toLong().toFloat()) "%.1f".format(s) else s.toString()) + "×"
        },
        audioLabel = if (audioTracks.size >= 2)
            audioTracks.firstOrNull { it.selected }?.label ?: AppText.get(R.string.audio) else null,
        subtitlesLabel = if (ui.tracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }) AppText.get(R.string.on) else AppText.get(R.string.off),
        repeatLabel = repeatLabel,
        sleepLabel = when (sleep.mode) {
            SleepTimerMode.Off -> AppText.get(R.string.off)
            is SleepTimerMode.Minutes -> formatSleepRemaining(sleep.remainingMs)
            SleepTimerMode.EndOfItem -> AppText.get(R.string.end)
        },
        orientationLabel = ui.orientationMode.label,
        touchControls = !isTv,
        backgroundOn = backgroundPlayback,
        isFavorite = isFavorite,
        canFavorite = canFavorite,
        hasNext = nextVideo != null,
        supportsPip = supportsPip,
        introLabel = if (ui.upNext.showKey != null) {
            ui.intro.window?.label() ?: if (ui.introDetecting) AppText.get(R.string.finding) else AppText.get(R.string.not_set)
        } else null,
        creditsLabel = if (ui.upNext.showKey != null) {
            if (ui.alwaysWatchCredits) AppText.get(R.string.always_watched) else ui.credits?.label() ?: if (ui.introDetecting) AppText.get(R.string.finding) else AppText.get(R.string.not_set)
        } else null,
        abRepeatLabel = ui.abRepeat.label(),
        chaptersLabel = chapters.within(player.duration.coerceAtLeast(0L)).takeIf { it.isNotEmpty() }?.let { list ->
            val index = list.indexAt(player.currentPosition)
            if (index >= 0) AppText.get(R.string.of, index + 1, list.size) else "${list.size} chapters"
        },
    )

    // Screenshot — clean-frame PixelCopy off the video SurfaceView (no chrome/subs),
    // saved to Pictures/VixPlay via MediaStore. Confirmed by a transient pill.
    LaunchedEffect(ui.screenshotHudKey) {
        if (ui.screenshotHudKey > 0) {
            ui.showScreenshotHud = true
            // A pill you're meant to tap needs long enough to notice and reach;
            // a plain failure message keeps the original quick flash.
            delay(if (ui.lastScreenshotUri != null) 4_000 else 1_200)
            ui.showScreenshotHud = false
        }
    }
    fun flashScreenshotHud(label: String, savedUri: Uri? = null) {
        ui.screenshotHudLabel = label
        ui.lastScreenshotUri = savedUri
        ui.screenshotHudKey++
    }
    // Capture the surface, then compress + insert off the main thread.
    fun captureScreenshot() {
        val surface = ui.playerView?.videoSurfaceView as? SurfaceView
        if (surface == null || surface.width == 0 || surface.height == 0) {
            flashScreenshotHud(AppText.get(R.string.couldn_t_capture_frame))
            return
        }
        val bitmap = Bitmap.createBitmap(surface.width, surface.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(
            surface,
            bitmap,
            { result ->
                if (result == PixelCopy.SUCCESS) {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            saveBitmapToGallery(context, bitmap, title)
                        }
                        if (saved != null) {
                            flashScreenshotHud(AppText.get(R.string.screenshot_saved), saved)
                        } else {
                            flashScreenshotHud(AppText.get(R.string.couldn_t_save_screenshot))
                        }
                    }
                } else {
                    flashScreenshotHud(AppText.get(R.string.couldn_t_capture_frame))
                }
            },
            Handler(Looper.getMainLooper()),
        )
    }
    // API 24–28 need runtime WRITE_EXTERNAL_STORAGE; 29+ writes via scoped storage.
    val screenshotPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) captureScreenshot() else flashScreenshotHud(AppText.get(R.string.permission_needed))
    }
    fun takeScreenshot() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            screenshotPermLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        captureScreenshot()
    }

    /** Seeks by [skipMs] towards [side], adding up repeats into one "+30s" badge. */
    fun seekWithFeedback(side: SeekSide, skipMs: Long) {
        val delta = if (side == SeekSide.LEFT) -skipMs else skipMs
        val now = System.currentTimeMillis()
        ui.accumulatedSeekMs = if (ui.lastTapSide == side && now - ui.lastTapTime < 800L) ui.accumulatedSeekMs + delta else delta
        ui.lastTapSide = side
        ui.lastTapTime = now
        ui.doubleTapSide = side
        ui.doubleTapKey++
        val max = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + delta).coerceIn(0L, max))
    }

    // ── TV remote ────────────────────────────────────────────────────────────────────────
    // On TV the screen itself holds focus whenever nothing else does, so the remote always has a
    // target. With the controls hidden, OK plays/pauses, ←/→ seek 10 s and ↑/↓ bring the controls
    // up with Play/Pause focused; any other surface (Up Next, the options panel, a marking card)
    // gets focus as it opens. Media keys work in every state, and Menu opens the options panel.
    //
    // The key handler reads these through functions over the screen's state, never as captured
    // values: Compose can keep a handler (and the local functions it calls) from an earlier
    // composition, since references to the same local function compare equal.
    fun overlayActiveNow() =
        ui.optionsPanelOpen || ui.speedPillOpen || speedBoost.active || ui.currentSheet != null || ui.hudKind != null ||
            ui.scrubbing
    fun hudShownNow() = ui.controlsVisible && !ui.locked && ui.playbackError == null && !ui.pipMode &&
        !ui.ended && !overlayActiveNow()
    // Playing with nothing on top but the controls (or not even those).
    fun bareSurfaceNow() = !ui.ended && ui.playbackError == null && ui.unsupportedVideoMime == null && !ui.locked &&
        !overlayActiveNow() && !ui.showSyncHud && !ui.showIntroHud && !ui.showCreditsHud
    val hudShown = hudShownNow()
    val bareSurface = bareSurfaceNow()
    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val skipIntroFocus = remember { FocusRequester() }
    val nextEpisodeFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    fun togglePlay() = if (player.isPlaying) player.pause() else player.play()

    /** Back closes what's open, then hides the controls while playing, then leaves. */
    fun closeTopLayer(allowHide: Boolean): Boolean {
        when {
            ui.speedPillOpen -> ui.speedPillOpen = false
            ui.optionsPanelOpen -> ui.optionsPanelOpen = false
            ui.showSyncHud -> ui.showSyncHud = false
            ui.showIntroHud -> ui.showIntroHud = false
            ui.showCreditsHud -> ui.showCreditsHud = false
            allowHide && hudShownNow() && ui.isPlaying -> ui.controlsVisible = false
            else -> return false
        }
        return true
    }

    @OptIn(ExperimentalComposeUiApi::class)
    fun onRemoteKey(event: KeyEvent): Boolean {
        // Compose would spend Back on moving focus out of the focused control, so on TV the player
        // takes it first.
        if (isTv && event.key == Key.Back) {
            if (event.type == KeyEventType.KeyDown) {
                if (event.nativeKeyEvent.repeatCount == 0) {
                    ui.remoteBackDown = true
                    if (!closeTopLayer(allowHide = true)) onBack()
                }
                return true
            }
            if (event.type == KeyEventType.KeyUp && ui.remoteBackDown) {
                ui.remoteBackDown = false
                return true
            }
        }
        if (event.type != KeyEventType.KeyDown) return false
        ui.remoteActivity++
        when (event.key) {
            Key.MediaPlayPause -> { togglePlay(); return true }
            Key.MediaPlay -> { player.play(); return true }
            Key.MediaPause -> { player.pause(); return true }
            Key.MediaFastForward -> { seekWithFeedback(SeekSide.RIGHT, KEY_STEP_MS); return true }
            Key.MediaRewind -> { seekWithFeedback(SeekSide.LEFT, KEY_STEP_MS); return true }
            Key.Menu -> if (bareSurfaceNow()) { ui.optionsPanelOpen = true; return true }
        }
        val select = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
        val arrow = event.key == Key.DirectionLeft || event.key == Key.DirectionRight ||
            event.key == Key.DirectionUp || event.key == Key.DirectionDown
        if (!select && !arrow) return false
        val bareSurface = bareSurfaceNow()
        if (bareSurface && !hudShownNow()) {
            when (event.key) {
                Key.DirectionLeft -> seekWithFeedback(SeekSide.LEFT, KEY_STEP_MS)
                Key.DirectionRight -> seekWithFeedback(SeekSide.RIGHT, KEY_STEP_MS)
                Key.DirectionUp, Key.DirectionDown -> ui.controlsVisible = true
                // OK on a focused Skip intro / Next episode pill presses that instead.
                else -> if (ui.rootFocused) { togglePlay(); ui.controlsVisible = true } else return false
            }
            return true
        }
        if (!ui.rootFocused) return false // a control has focus: normal D-pad navigation
        when {
            bareSurface && select -> togglePlay()
            bareSurface -> runCatching { playFocus.requestFocus() }
            else -> focusManager.moveFocus(FocusDirection.Enter)
        }
        return true
    }

    // Nothing focused (a focused control just went away) → the screen takes focus back.
    LaunchedEffect(isTv, ui.rootHasFocus) {
        if (isTv && !ui.rootHasFocus) {
            delay(100)
            runCatching { rootFocus.requestFocus() }
        }
    }
    // The controls appear, or the screen takes focus back while they're up → the remote lands on
    // Play/Pause.
    LaunchedEffect(isTv, hudShown, ui.rootFocused) {
        if (isTv && hudShown) {
            delay(80)
            if (ui.rootFocused || !ui.rootHasFocus) runCatching { playFocus.requestFocus() }
        }
    }
    // Up Next, the options panel, a marking card or an error → focus moves into it.
    val overlayUp = !bareSurface && !ui.pipMode
    LaunchedEffect(isTv, overlayUp, ui.rootFocused) {
        if (isTv && overlayUp && ui.rootFocused) {
            delay(150)
            @OptIn(ExperimentalComposeUiApi::class)
            focusManager.moveFocus(FocusDirection.Enter)
        }
    }
    // The system Back (gesture or button) closes an open panel, picker or card rather than leaving
    // the player. (A TV remote's Back is taken in onRemoteKey first.)
    BackHandler(enabled = ui.optionsPanelOpen || ui.speedPillOpen || ui.showSyncHud || ui.showIntroHud || ui.showCreditsHud) {
        closeTopLayer(allowHide = false)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBackground)
            // Surface size, so pan can be clamped to the zoomed content's bounds.
            .onSizeChanged { ui.containerSize = it }
            .onGloballyPositioned {
                hudClearance.surfaceTop = it.boundsInRoot().top
                hudClearance.surfaceHeight = it.size.height.toFloat()
            }
            .focusRequester(rootFocus)
            .onFocusChanged { ui.rootFocused = it.isFocused; ui.rootHasFocus = it.hasFocus }
            // A lambda, not ::onRemoteKey: references to a local function compare equal across
            // recompositions, so Compose would keep the first one and its stale state.
            .onPreviewKeyEvent { onRemoteKey(it) }
            .focusable(enabled = isTv)
            // Locked → LockOverlay owns all touches; ended → the Up Next overlay owns them;
            // optionsPanelOpen → the slide-out menu owns them (so its vertical scroll can't leak
            // into volume/brightness/seek). The surface gesture layer is inert in all three.
            .playerGestures(
                enabled = !ui.locked && !ui.ended && !ui.optionsPanelOpen,
                zoomed = ui.zoomScale > 1f,
            ) { event ->
                when (event) {
                    // Not during a boost: a tap just before the long-press (a double-tap whose
                    // second press is held) would otherwise bring the controls up over it.
                    GestureEvent.ToggleControls -> if (!speedBoost.active) ui.controlsVisible = !ui.controlsVisible
                    is GestureEvent.DoubleTapSeek -> {
                        // Seeks zoomed or not, and leaves the zoom as it is (it used to reset the
                        // zoom while zoomed in, so a double-tap meant to skip lost the zoom).
                        // Pinching back in to 1× is how a zoom is undone.
                        val side = event.side
                        val skipMs = bindings.tapFor(side).skipMs
                        if (skipMs != 0L) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            seekWithFeedback(side, skipMs)
                        }
                    }
                    is GestureEvent.VerticalDrag -> {
                        if (dragOrigin == null) {
                            // A new drag starts from the real levels. The volume keys, another
                            // app or a new audio output may have changed the volume since the
                            // last drag (the fraction is kept when they still agree, so slow
                            // drags don't lose ground). Until a drag sets this player's own
                            // brightness, the screen follows the system setting.
                            val systemVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            if (systemVolume != volumeLevel.roundToInt()) volumeLevel = systemVolume.toFloat()
                            if (playerBrightness == null) brightness = systemBrightness(context)
                            dragOrigin = volumeLevel to brightness
                        }
                        when (bindings.dragFor(event.side)) {
                            DragAction.VOLUME -> {
                                volumeLevel = (volumeLevel + event.deltaFraction * maxVolume)
                                    .coerceIn(0f, maxVolume.toFloat())
                                audioManager.setStreamVolume(
                                    AudioManager.STREAM_MUSIC, volumeLevel.roundToInt(), 0,
                                )
                                ui.hudKind = GestureHudKind.VOLUME
                                ui.hudFraction = volumeLevel / maxVolume
                            }
                            DragAction.BRIGHTNESS -> {
                                applyBrightness((brightness + event.deltaFraction).coerceIn(0.01f, 1f))
                                ui.hudKind = GestureHudKind.BRIGHTNESS
                                ui.hudFraction = brightness
                            }
                            DragAction.NONE -> Unit
                        }
                    }
                    is GestureEvent.Zoom -> {
                        ui.zoomScale = (ui.zoomScale * event.scale).coerceIn(1f, 4f)
                        // Snap back to centre once fully zoomed out; otherwise re-clamp the
                        // existing offset to the new (smaller, when pinching out) bounds so
                        // the image can't stay stranded off-centre.
                        ui.zoomOffset = if (ui.zoomScale == 1f) Offset.Zero else clampPan(ui.zoomOffset, ui.zoomScale, ui.containerSize)
                    }
                    is GestureEvent.Pan -> {
                        if (ui.zoomScale > 1f) {
                            ui.zoomOffset = clampPan(
                                Offset(ui.zoomOffset.x + event.dx, ui.zoomOffset.y + event.dy),
                                ui.zoomScale,
                                ui.containerSize,
                            )
                        }
                    }
                    GestureEvent.SeekScrubStart -> {
                        ui.scrubStartPos = player.currentPosition
                        ui.scrubTargetMs = ui.scrubStartPos
                        ui.scrubLastFraction = 0f
                        ui.scrubPrecision = SeekPrecision.COARSE
                        ui.scrubbing = true
                    }
                    is GestureEvent.SeekScrub -> {
                        // Accumulate incrementally rather than recomputing from the total,
                        // so changing tier mid-drag alters sensitivity going forward
                        // instead of snapping the target to a new mapping.
                        val tier = SeekPrecision.fromVerticalFraction(event.verticalFraction)
                        ui.scrubPrecision = tier
                        val stepFraction = event.totalFraction - ui.scrubLastFraction
                        ui.scrubLastFraction = event.totalFraction
                        val dur = player.duration
                        val max = if (dur > 0) dur else Long.MAX_VALUE
                        ui.scrubTargetMs = (ui.scrubTargetMs + (stepFraction * tier.rangeMs).toLong())
                            .coerceIn(0L, max)
                    }
                    GestureEvent.SeekCommit -> {
                        if (ui.scrubbing) {
                            player.seekTo(ui.scrubTargetMs)
                            ui.scrubbing = false
                        }
                    }
                    GestureEvent.SpeedHoldStart -> {
                        // Long-press boost: play faster while the finger stays down (starting
                        // playback if it was paused), with the controls out of the way.
                        val paused = !player.playWhenReady
                        ui.controlsBeforeBoost = ui.controlsVisible
                        player.setPlaybackSpeed(speedBoost.start(playbackSpeed, paused))
                        if (paused) player.play()
                        ui.controlsVisible = false
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    is GestureEvent.SpeedHoldChange -> {
                        speedBoost.move(event.deltaDp)?.let { speed ->
                            player.setPlaybackSpeed(speed)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                    GestureEvent.SpeedHoldEnd -> endSpeedBoost()
                    GestureEvent.SpeedHoldCancel -> {
                        // The hold turned into a pinch: undo it rather than end it.
                        val boosting = speedBoost.active
                        endSpeedBoost()
                        if (boosting) ui.controlsVisible = ui.controlsBeforeBoost
                    }
                    GestureEvent.DragEnd -> {
                        dragOrigin = null
                        ui.hudDismissKey++
                    }
                    GestureEvent.DragCancel -> {
                        // The drag became a pinch (or was cut off): no seek, and volume and
                        // brightness go back to where the drag found them.
                        ui.scrubbing = false
                        dragOrigin?.let { (volume, bright) ->
                            if (volume != volumeLevel) {
                                volumeLevel = volume
                                audioManager.setStreamVolume(
                                    AudioManager.STREAM_MUSIC, volume.roundToInt(), 0,
                                )
                            }
                            if (bright != brightness) applyBrightness(bright)
                        }
                        dragOrigin = null
                        ui.hudKind = null
                    }
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                newVideoView(ctx).apply {
                    this.player = player
                    keepScreenOn = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = android.view.ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    ui.playerView = this
                    ui.liftedSubtitles = LiftedSubtitles(this, player)
                }
            },
            update = {
                it.resizeMode = ui.aspectMode.resizeMode
                it.videoSurfaceView?.visibility =
                    if (showVideo) android.view.View.VISIBLE else android.view.View.INVISIBLE
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = ui.zoomScale
                    scaleY = ui.zoomScale
                    translationX = ui.zoomOffset.x
                    translationY = ui.zoomOffset.y
                },
            onRelease = {
                ui.liftedSubtitles?.release()
                ui.liftedSubtitles = null
                it.player = null
                ui.playerView = null
            },
        )

        // Push the persisted appearance onto the subtitles; re-applied whenever the style
        // changes so edits from the sheet land on the live subtitles.
        LaunchedEffect(ui.liftedSubtitles, subtitleStyle) {
            ui.liftedSubtitles?.setStyle(subtitleStyle)
        }
        // While the controls show, subtitles move up above them (and back down as they hide).
        HudClearanceEffect(
            clearance = hudClearance,
            controlsShown = hudShown,
            subtitles = ui.liftedSubtitles,
            zoomScale = { ui.zoomScale },
            zoomOffsetY = { ui.zoomOffset.y },
        )

        // Gesture and status indicators, subtitle sync.
        PlayerPart {
            DoubleTapSeekOverlay(
                side = ui.doubleTapSide,
                accumulatedMs = ui.accumulatedSeekMs,
                triggerKey = ui.doubleTapKey,
                modifier = Modifier.fillMaxSize(),
            )

            GestureHud(
                kind = ui.hudKind,
                fraction = ui.hudFraction,
                modifier = Modifier.fillMaxSize(),
            )

            // Surface-gesture scrub: frame + timecode + delta + active precision tier.
            AnimatedVisibility(
                visible = ui.scrubbing,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                ScrubPreview(
                    frame = ui.scrubFrame,
                    targetMs = ui.scrubTargetMs,
                    deltaMs = ui.scrubTargetMs - ui.scrubStartPos,
                    tierLabel = ui.scrubPrecision.label,
                    chapterTitle = chapters.titleAt(ui.scrubTargetMs),
                )
            }

            // Inline over-video speed picker (replaces the old bottom sheet). Gated like the
            // other player surfaces; freezes the controls auto-hide via controlsHeldOpen.
            SpeedControlPill(
                visible = ui.speedPillOpen && !ui.locked && !ui.pipMode && ui.playbackError == null,
                currentSpeed = playbackSpeed,
                onSelect = { viewModel.setPlaybackSpeed(it) },
                onDismiss = { ui.speedPillOpen = false },
                modifier = Modifier.fillMaxSize(),
            )

            // Long-press speed booster's indicator. It takes no touches: the finger stays on the
            // video, whose gesture layer drives it (and never starts a hold while locked or zoomed).
            SpeedBoostHud(
                state = speedBoost,
                modifier = Modifier.fillMaxSize(),
            )

            // Cycled in-place from the panel, where the tile already shows the new value — so the
            // confirmation toast is suppressed while the panel is open (it would overlap it).
            AspectHud(
                visible = ui.showAspectHud && !ui.optionsPanelOpen,
                mode = ui.aspectMode,
                modifier = Modifier.fillMaxSize(),
            )

            OrientationHud(
                visible = ui.showOrientationHud && !ui.optionsPanelOpen,
                mode = ui.orientationMode,
                modifier = Modifier.fillMaxSize(),
            )

            SleepTimerHud(
                visible = ui.showSleepHud,
                label = ui.sleepHudLabel,
                modifier = Modifier.fillMaxSize(),
            )

            ScreenshotHud(
                visible = ui.showScreenshotHud,
                label = ui.screenshotHudLabel,
                actionLabel = ui.lastScreenshotUri?.let { AppText.get(R.string.share) },
                onAction = ui.lastScreenshotUri?.let { uri ->
                    {
                        ui.showScreenshotHud = false
                        shareScreenshot(context, uri)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Sync adjust — interactive, so it renders above the gesture layer. Hidden in
            // PiP and while locked, like the rest of the chrome.
            SubtitleSyncHud(
                visible = ui.showSyncHud && !ui.locked && !ui.pipMode && ui.playbackError == null,
                offsetMs = ui.subtitleOffsetMs,
                onStep = { stepSubtitleOffset(it) },
                onReset = { if (ui.subtitleOffsetMs != 0L) stepSubtitleOffset(-ui.subtitleOffsetMs) },
                onDone = { ui.showSyncHud = false },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Skip intro and end credits: marking cards and pills.
        PlayerPart {
            // Skip intro: the marking panel (interactive, like sync) and the skip pill.
            val showKey = ui.upNext.showKey
            IntroMarkHud(
                visible = ui.showIntroHud && showKey != null && !ui.locked && !ui.pipMode && ui.playbackError == null,
                positionMs = ui.introPositionMs,
                startMs = ui.markStartMs,
                endMs = ui.markEndMs,
                error = introMarkError(ui.markStartMs, ui.markEndMs, player.duration),
                existing = ui.intro.source,
                detecting = ui.introDetecting,
                autoSkip = ui.intro.autoSkip,
                onSetStart = { ui.markStartMs = player.currentPosition },
                onSetEnd = { ui.markEndMs = player.currentPosition },
                onSaveForShow = { saveIntroMarks(episodeOnly = false) },
                onSaveForEpisode = { saveIntroMarks(episodeOnly = true) },
                onRemove = {
                    val source = ui.intro.source ?: return@IntroMarkHud
                    scope.launch {
                        showKey?.let { viewModel.removeIntro(it, source) }
                        Analytics.log(context, Analytics.INTRO_MARKED, "scope" to "removed")
                        reloadIntro()
                        ui.markStartMs = ui.intro.window?.startMs
                        ui.markEndMs = ui.intro.window?.endMs
                    }
                },
                onToggleAutoSkip = {
                    scope.launch {
                        showKey?.let { viewModel.setIntroAutoSkip(it, !ui.intro.autoSkip) }
                        reloadIntro()
                    }
                },
                onClose = { ui.showIntroHud = false },
                modifier = Modifier.fillMaxSize(),
            )
            // End credits: the marking card, for shows where detection found none or the wrong place.
            fun saveCreditsMark(episodeOnly: Boolean) {
                val key = showKey ?: return
                val start = ui.markCreditsStartMs ?: return
                if (creditsMarkError(start, player.duration) != null) return
                viewModel.saveCredits(key, start, player.duration, episodeOnly)
                Analytics.log(context, Analytics.CREDITS_MARKED, "scope" to if (episodeOnly) "episode" else "show")
                scope.launch { reloadIntro() }
                ui.showCreditsHud = false
                // Marked while sitting in them — don't start counting down to the next episode now.
                ui.watchingCreditsUri = ui.currentUri
            }
            CreditsMarkHud(
                visible = ui.showCreditsHud && showKey != null && !ui.locked && !ui.pipMode && ui.playbackError == null,
                positionMs = ui.introPositionMs,
                startMs = ui.markCreditsStartMs,
                error = creditsMarkError(ui.markCreditsStartMs, player.duration),
                existing = ui.creditsSource,
                detecting = ui.introDetecting,
                alwaysWatch = ui.alwaysWatchCredits,
                onToggleAlwaysWatch = {
                    val key = showKey ?: return@CreditsMarkHud
                    ui.alwaysWatchCredits = !ui.alwaysWatchCredits
                    viewModel.setAlwaysWatchCredits(key, ui.alwaysWatchCredits)
                    Analytics.log(context, Analytics.CREDITS_MARKED, "scope" to if (ui.alwaysWatchCredits) "always_watch" else "always_watch_off")
                },
                onSetStart = { ui.markCreditsStartMs = player.currentPosition },
                onSaveForShow = { saveCreditsMark(episodeOnly = false) },
                onSaveForEpisode = { saveCreditsMark(episodeOnly = true) },
                onRemove = {
                    val source = ui.creditsSource ?: return@CreditsMarkHud
                    showKey?.let { viewModel.removeCredits(it, source) }
                    Analytics.log(context, Analytics.CREDITS_MARKED, "scope" to "removed")
                    scope.launch {
                        reloadIntro()
                        ui.markCreditsStartMs = ui.credits?.startMs
                    }
                },
                onClose = { ui.showCreditsHud = false },
                modifier = Modifier.fillMaxSize(),
            )
            val introChromeAllowed = !ui.showIntroHud && !ui.locked && !ui.pipMode && ui.playbackError == null && !ui.ended
            val offerSkip = ui.intro.window?.offersSkipAt(ui.introPositionMs) == true && !ui.showIntroSkipped
            SkipIntroPill(
                visible = introChromeAllowed && (offerSkip || ui.showIntroSkipped),
                label = if (ui.showIntroSkipped) AppText.get(R.string.intro_skipped) else AppText.get(R.string.skip_intro),
                actionLabel = if (ui.showIntroSkipped) AppText.get(R.string.watch) else null,
                onClick = {
                    val window = ui.intro.window ?: return@SkipIntroPill
                    if (ui.showIntroSkipped) {
                        ui.showIntroSkipped = false
                        player.seekTo(window.startMs)
                    } else {
                        player.seekTo(window.endMs)
                        Analytics.log(context, Analytics.INTRO_SKIP, "source" to "button")
                    }
                    ui.introPositionMs = player.currentPosition
                },
                focusRequester = skipIntroFocus,
                modifier = Modifier.fillMaxSize().offset { IntOffset(0, -hudClearance.pillRaise()) },
            )

            NextEpisodePill(
                visible = offerNextEpisode,
                countdownSeconds = ui.creditsCountdown,
                countdownProgress = ui.creditsCountdown?.let { 1f - it.toFloat() / CREDITS_COUNTDOWN_S },
                onNext = { nextFromCredits("credits_next") },
                onWatchCredits = {
                    ui.watchingCreditsUri = ui.currentUri
                    logUpNext("watch_credits")
                },
                focusRequester = nextEpisodeFocus,
                modifier = Modifier.fillMaxSize().offset { IntOffset(0, -hudClearance.pillRaise()) },
            )
            // On TV a pill that appears over playback takes focus, so OK presses it.
            val skipPillUp = introChromeAllowed && (offerSkip || ui.showIntroSkipped)
            LaunchedEffect(isTv, skipPillUp) {
                if (isTv && skipPillUp && !hudShown) { delay(150); runCatching { skipIntroFocus.requestFocus() } }
            }
            LaunchedEffect(isTv, offerNextEpisode) {
                if (isTv && offerNextEpisode && !hudShown) { delay(150); runCatching { nextEpisodeFocus.requestFocus() } }
            }
        }

        // The controls, the lock and the resume chip.
        PlayerPart {
            // Buffering spinner — hidden once the first frame is ready or on error.
            if (ui.isBuffering && ui.playbackError == null && !ui.pipMode) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = OnScrim)
                }
            }

            PlayerHud(
                player = player,
                // Hidden once the video ends (Up Next owns the surface) and whenever any exclusive
                // overlay is active (panel/sheet/speed pill/gesture slider/scrub) — only the
                // actively-used control shows.
                visible = hudShown && !casting,
                title = title,
                skin = skin,
                onBack = onBack,
                aspectMode = ui.aspectMode,
                orientationLabel = ui.orientationMode.label,
                sleepTimerLabel = sleepTimerLabel,
                // Shown whenever the clip carries audio — the top-right audio-track control. The
                // picker lists the track(s) with language/label; switching needs 2+ tracks.
                showAudioTrack = audioTracks.isNotEmpty(),
                showPip = supportsPip,
                showCast = castState is CastController.State.Ready ||
                    castState is CastController.State.Connecting || castState is CastController.State.Connected,
                onCastClick = { ui.currentSheet = PlayerSheet.Cast },
                onCycleAspect = {
                    ui.aspectMode = ui.aspectMode.next()
                    ui.aspectHudKey++
                },
                onCycleOrientation = {
                    ui.orientationMode = ui.orientationMode.next()
                    ui.orientationHudKey++
                },
                onSpeedClick = { ui.speedPillOpen = true },
                // Non-1× speed shown loud in the HUD so a stray boost is never silently stuck.
                speedLabel = playbackSpeed.takeIf { it != 1f }?.let { formatSpeed(it) },
                onSubtitlesClick = { ui.currentSheet = PlayerSheet.Subtitles },
                onAudioClick = { ui.currentSheet = PlayerSheet.Audio },
                onEnterPip = { enterPip() },
                onSleepTimerClick = { ui.currentSheet = PlayerSheet.SleepTimer },
                onScreenshotClick = { takeScreenshot() },
                onFileInfoClick = { ui.currentSheet = PlayerSheet.FileInfo },
                onLockClick = { ui.locked = true; ui.controlsVisible = false },
                onMoreClick = { ui.optionsPanelOpen = true },
                onScrubbingChange = { ui.seekBarDragging = it },
                frameLoader = { thumbnails.frameAt(it) },
                showLock = !isTv,
                playFocusRequester = playFocus,
                chapters = chapters,
                onChaptersClick = { ui.currentSheet = PlayerSheet.Chapters },
                clearance = hudClearance,
                modifier = Modifier.fillMaxSize(),
            )

            // Gesture-lock surface — only the unlock chip is live.
            if (ui.locked && ui.playbackError == null) {
                LockOverlay(
                    onUnlock = { ui.locked = false; ui.controlsVisible = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Transient resume affordance — sits above the HUD controls, taps fall through.
            AnimatedVisibility(
                visible = ui.showResumeChip && ui.playbackError == null && !ui.pipMode && !ui.locked && !exclusiveOverlayActive,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    // On TV it clears the seek bar, so ↑ from the seek bar reaches Restart (focus search
                    // passes over anything overlapping the control it starts from).
                    .padding(bottom = if (isTv) 144.dp else 96.dp)
                    .offset { IntOffset(0, -hudClearance.pillRaise()) },
            ) {
                ResumeChip(
                    positionMs = resumePos,
                    onRestart = {
                        player.seekTo(0L)
                        ui.showResumeChip = false
                    },
                )
            }
        }

        // End of the video and errors.
        PlayerPart {
            // Terminal finished state — Up Next with autoplay/confirm per the preference matrix.
            // Not after an undecodable video: the "can't play" overlay owns that end state.
            if (ui.ended && ui.playbackError == null && ui.unsupportedVideoMime == null && !ui.pipMode && !ui.sleepPausedByTimer) {
                UpNextOverlay(
                    currentUri = ui.currentUri,
                    upcoming = ui.upNext.upcoming,
                    next = nextVideo,
                    positionLabel = ui.upNext.positionLabel,
                    showTitle = ui.upNext.showTitle,
                    episodeCodes = ui.upNext.codes,
                    autoplayEnabled = autoplayNext,
                    confirmMode = confirmMode && !ui.autoplaySuppressed,
                    countdownSec = ui.autoCountdown,
                    onToggleAutoplay = { viewModel.setAutoplayNext(it) },
                    onReplay = {
                        logUpNext("replay")
                        player.seekTo(0L)
                        player.playWhenReady = true
                        ui.ended = false
                        ui.autoplaySuppressed = false
                    },
                    onPlay = { video, dontAsk ->
                        // Don't-ask + Play Next → remember autoplay ON for next time.
                        if (dontAsk) viewModel.setAutoplayNext(true)
                        logUpNext(if (video == nextVideo) "play_next" else "pick")
                        playNext(video)
                    },
                    onNotNow = { dontAsk ->
                        logUpNext(if (ui.autoCountdown != null) "cancel" else "not_now")
                        // Don't-ask + Not Now → autoplay OFF and stop prompting.
                        if (dontAsk) {
                            viewModel.setAutoplayNext(false)
                            viewModel.setAskBeforePlayingNext(false)
                        }
                        ui.autoplaySuppressed = true
                        ui.autoCountdown = null
                    },
                    onClose = {
                        logUpNext("close")
                        onBack()
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // A video track with no decoder is terminal too, but arrives via the track list
            // rather than onPlayerError (ExoPlayer would otherwise play audio over a black frame).
            if (ui.playbackError == null) ui.unsupportedVideoMime?.let { mime ->
                ErrorOverlay(
                    message = AppText.get(R.string.this_device_can_t_decode_video, prettyCodec(mime)),
                    title = stringResource(R.string.can_t_play_this_video),
                    onBack = onBack,
                    onOpenElsewhere = { openInAnotherApp(context, ui.currentUri) },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Terminal error state — actionable, never a bare crash. Network failures are the
            // expected case for streamed URLs, so they get a recoverable message + Retry;
            // codec failures keep the informative code string with no (futile) retry.
            ui.playbackError?.let { error ->
                // A file another app handed over without (or no longer with) the right to read it:
                // nothing to do with the network, and retrying here can't help.
                val refused = ui.currentUri.startsWith("content:") && error.isAccessRefused()
                val networkMessage = if (refused) null else networkErrorMessageFor(error)
                ErrorOverlay(
                    message = networkMessage
                        ?: if (refused) AppText.get(R.string.shared_video_no_access)
                        else AppText.get(R.string.codec, error.errorCodeName),
                    title = if (networkMessage != null) AppText.get(R.string.can_t_play_this_stream) else AppText.get(R.string.can_t_play_this_video),
                    onBack = onBack,
                    onRetry = if (networkMessage != null) {
                        { ui.playbackError = null; player.prepare() }
                    } else null,
                    // Another app would be refused the same way.
                    onOpenElsewhere = if (refused) null else { { openInAnotherApp(context, ui.currentUri) } },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Above the Up Next / error overlays on purpose: a short clip with undecodable audio
            // can reach its end before the 4 s pill is done, and the message must still be seen.
            UnsupportedCodecHud(
                visible = ui.showCodecHud && !ui.pipMode && !ui.optionsPanelOpen,
                label = ui.codecHudLabel,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // The options panel and casting.
        PlayerPart {
            // Slide-out options panel (opened by the top-bar ⋮) — the new overflow surface.
            PlayerOptionsPanel(
                visible = ui.optionsPanelOpen,
                values = panelValues,
                onDismiss = { ui.optionsPanelOpen = false },
                onSpeed = { ui.optionsPanelOpen = false; ui.speedPillOpen = true },
                onAudio = { ui.currentSheet = PlayerSheet.Audio },
                onSubtitles = { ui.currentSheet = PlayerSheet.Subtitles },
                onRepeat = { cycleRepeat() },
                onAbRepeat = { ui.abRepeat = ui.abRepeat.next(player.currentPosition) },
                onSleepTimer = { ui.currentSheet = PlayerSheet.SleepTimer },
                onLock = { ui.locked = true; ui.controlsVisible = false },
                onBackgroundPlay = { viewModel.setBackgroundPlayback(!backgroundPlayback) },
                onOrientation = { ui.orientationMode = ui.orientationMode.next(); ui.orientationHudKey++ },
                onScreenshot = { takeScreenshot() },
                onVideoInfo = { ui.currentSheet = PlayerSheet.FileInfo },
                onEqualizer = onOpenEqualizer,
                onPip = { enterPip() },
                onFavorite = { viewModel.toggleFavorite() },
                onPlayNext = { nextVideo?.let { playNext(it) } },
                onShare = { shareVideo() },
                onIntro = {
                    ui.markStartMs = ui.intro.window?.startMs
                    ui.markEndMs = ui.intro.window?.endMs
                    ui.showIntroHud = true
                },
                onCredits = {
                    ui.markCreditsStartMs = ui.credits?.startMs
                    ui.showCreditsHud = true
                },
                onChapters = { ui.currentSheet = PlayerSheet.Chapters },
                modifier = Modifier.fillMaxSize(),
            )

            // Last, so it covers every other overlay while the TV plays this file.
            CastPlayerPanel(
                controller = cast,
                localPlayer = player,
                uri = ui.currentUri,
                title = title,
                isPrivate = isPrivateUri(context, ui.currentUri),
                ownsPlayer = { ownsPlayer() },
                onBack = onBack,
                onOpenDevices = { ui.currentSheet = PlayerSheet.Cast },
                onCastStarted = { if (ui.currentSheet == PlayerSheet.Cast) ui.currentSheet = null },
            )
        }
    }

    PlayerPart {
        ui.currentSheet?.let { sheet ->
            ModalBottomSheet(
                onDismissRequest = { ui.currentSheet = null },
                sheetState = sheetState,
            ) {
                when (sheet) {
                    is PlayerSheet.Subtitles -> SubtitleSheet(
                        tracks = subtitleTracks,
                        subtitlesDisabled = subtitlesDisabled,
                        // A pick is remembered for the show, so its next episodes start the same way.
                        onSelect = { id ->
                            selectSubtitle(id)
                            ui.upNext.showKey?.let { viewModel.rememberSubtitles(it, on = true, language = ui.tracks.languageOf(id)) }
                        },
                        onDisableSubtitles = {
                            disableSubtitles()
                            ui.upNext.showKey?.let { viewModel.rememberSubtitles(it, on = false, language = null) }
                        },
                        onLoadFromFile = { subtitlePicker.launch(arrayOf("*/*")) },
                        offsetMs = ui.subtitleOffsetMs,
                        onSyncOffset = {
                            ui.currentSheet = null
                            ui.showSyncHud = true
                        },
                        onStyle = { ui.currentSheet = PlayerSheet.SubtitleStyle },
                        onSearchOnline = if (subtitleSearchAvailable) {
                            {
                                scope.launch {
                                    // What the file looks like: its name (and folders) say show/episode or film/year.
                                    val file = runCatching { viewModel.loadFileInfo() }.getOrNull()
                                    ui.subtitleSearchQuery = OpenSubtitles.queryFor(file?.name ?: title, file?.path)
                                    ui.currentSheet = PlayerSheet.SubtitleSearch
                                }
                            }
                        } else {
                            null
                        },
                    )
                    is PlayerSheet.SubtitleSearch -> SubtitleSearchSheet(
                        initialQuery = ui.subtitleSearchQuery,
                        video = Uri.parse(ui.currentUri),
                        onSaved = { saved ->
                            val subUri = Uri.fromFile(saved.file)
                            externalSubs.add(
                                MediaItem.SubtitleConfiguration.Builder(subUri)
                                    .setMimeType(saved.format.mimeType)
                                    .setLabel(saved.label)
                                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                    .build()
                            )
                            reloadWithSubtitles()
                            viewModel.rememberSubtitle(subUri, saved.label, saved.format.mimeType)
                            ui.currentSheet = null
                            Analytics.log(context, Analytics.SUBTITLE_DOWNLOADED, "format" to saved.format.name.lowercase())
                            val left = saved.remaining?.let { AppText.get(R.string.downloads_left_today, it) }.orEmpty()
                            Toast.makeText(context, AppText.get(R.string.subtitles_added, left), Toast.LENGTH_SHORT).show()
                        },
                        onFailed = { message -> Toast.makeText(context, message, Toast.LENGTH_LONG).show() },
                    )
                    is PlayerSheet.SubtitleStyle -> SubtitleStyleEditor(
                        style = subtitleStyle,
                        onChange = { viewModel.setSubtitleStyle(it) },
                        // The real subtitles on the video are a better preview than a sample.
                        showPreview = false,
                    )
                    is PlayerSheet.Audio     -> AudioTrackSheet(
                        tracks = audioTracks,
                        onSelect = { id ->
                            selectAudioTrack(id)
                            ui.upNext.showKey?.let { key -> ui.tracks.languageOf(id)?.let { viewModel.rememberAudio(key, it) } }
                        },
                    )
                    is PlayerSheet.SleepTimer -> SleepTimerSheet(
                        activeMode = sleep.mode,
                        onSelect = { setSleepTimer(it) },
                    )
                    is PlayerSheet.Cast      -> CastSheet(cast)
                    is PlayerSheet.FileInfo  -> FileInfoSheet(info = ui.fileInfo)
                    is PlayerSheet.Chapters  -> {
                        val list = chapters.within(player.duration.coerceAtLeast(0L))
                        ChapterSheet(
                            chapters = list,
                            currentIndex = list.indexAt(player.currentPosition),
                            durationMs = player.duration.coerceAtLeast(0L),
                            frameLoader = { thumbnails.frameAt(it, snap = false) },
                            onSelect = { index ->
                                player.seekTo(list[index].startMs)
                                ui.currentSheet = null
                                Analytics.log(context, Analytics.CHAPTER_JUMP, "source" to "list", "chapters" to list.size)
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * One part of [PlayerScreen]'s screen, compiled and redrawn on its own.
 *
 * Android never compiles a method of more than 10,000 code units: it runs interpreted, many times
 * slower, on every phone. As a single function PlayerScreen was over that (10,415 in 3.6.2), so every
 * update of the player ran that way. A lambda passed to a composable that isn't inline becomes a
 * method of its own, and a change read inside it no longer re-runs the whole screen.
 * `scripts/release/check_dex.py` fails the release build if one of ours gets near the limit again.
 */
@Composable
private fun PlayerPart(content: @Composable () -> Unit) = content()

/**
 * PlayerScreen's own UI state, in one place. Kept out of the composable's locals on purpose:
 * as ~90 separate `remember`ed locals they made [PlayerScreen] so large (257+ registers) that D8's
 * release build placed its arguments above v255 and then miscompiled one of them, and the
 * verifier refused the class (VerifyError, 3.4.7 (85)). Each property is its own snapshot state,
 * exactly as the locals were, so reads and writes behave the same.
 */
@Stable
private class PlayerScreenState(player: Player, uri: String, subtitleOffsetMs: Long) {
    var currentSheet by mutableStateOf<PlayerSheet?>(null)

    // Transient drag HUD (brightness/volume) — orthogonal to controlsVisible.
    var hudKind by mutableStateOf<GestureHudKind?>(null)
    var hudFraction by mutableFloatStateOf(0f)
    var hudDismissKey by mutableIntStateOf(0)

    // Horizontal seek scrub — preview-only until release (commit-on-release).
    var scrubbing by mutableStateOf(false)
    var scrubStartPos by mutableLongStateOf(0L)
    var scrubTargetMs by mutableLongStateOf(0L)
    var scrubLastFraction by mutableFloatStateOf(0f)
    var scrubPrecision by mutableStateOf(SeekPrecision.COARSE)

    // Whether the controls were up when a boost began, so a boost a pinch cancels puts them back.
    var controlsBeforeBoost by mutableStateOf(false)

    // The URI currently loaded. Swapped in place on "Play next" so per-URI state
    // (title, subtitle configs, resume id) re-derives without recreating the screen.
    var currentUri by mutableStateOf(uri)
    var subtitleOffsetMs by mutableLongStateOf(subtitleOffsetMs)

    // Pinch-zoom transform, applied to the video surface. 1x = no zoom.
    var zoomScale by mutableFloatStateOf(1f)
    var zoomOffset by mutableStateOf(Offset.Zero)

    // Surface size in px, used to clamp pan to the zoomed content's bounds.
    var containerSize by mutableStateOf(IntSize.Zero)

    // Picture in Picture is showing. The ON_STOP background-pause rule consults it: PiP is the
    // one case where backgrounding must NOT pause (the video is still on screen).
    var pipMode by mutableStateOf(false)
    var subtitleSearchQuery by mutableStateOf(SubtitleQuery(""))

    // Held so the screenshot capture can reach the video SurfaceView for PixelCopy.
    var playerView by mutableStateOf<PlayerView?>(null)

    // The subtitles, drawn so they can move up clear of the controls (made with the PlayerView).
    var liftedSubtitles by mutableStateOf<LiftedSubtitles?>(null)
    var scrubFrame by mutableStateOf<Bitmap?>(null)

    // A live snapshot of the player's tracks, refreshed by the listener's onTracksChanged.
    var tracks by mutableStateOf(player.currentTracks)

    // Mime of a track with no decoder on this device (see UnsupportedCodec.kt); derived
    // from [tracks], read by File Info and the unsupported-codec UI.
    var unsupportedVideoMime by mutableStateOf<String?>(null)
    var unsupportedAudioMime by mutableStateOf<String?>(null)

    // The subtitle-sync adjust card is open.
    var showSyncHud by mutableStateOf(false)

    // Skip intro (Series Mode phase 3a): the current episode's intro, the marking panel's
    // unsaved marks, and the playhead they're judged against.
    var intro by mutableStateOf(IntroSettings.NONE)
    var showIntroHud by mutableStateOf(false)
    var markStartMs by mutableStateOf<Long?>(null)
    var markEndMs by mutableStateOf<Long?>(null)
    var introPositionMs by mutableLongStateOf(0L)

    // Auto-skip fires once per opened file, so seeking back to watch the intro sticks.
    var autoSkippedUri by mutableStateOf<String?>(null)
    var showIntroSkipped by mutableStateOf(false)

    // A background scan of this season for its intro is queued or running (phase 3b).
    var introDetecting by mutableStateOf(false)

    // End credits (phase 4): where they start in this episode, whether the viewer chose to
    // watch them (once per opened file), and the autoplay countdown while it runs.
    var credits by mutableStateOf<CreditsWindow?>(null)
    var creditsSource by mutableStateOf<CreditsSource?>(null)

    // The credits marking card and its unsaved mark.
    var showCreditsHud by mutableStateOf(false)
    var markCreditsStartMs by mutableStateOf<Long?>(null)
    var watchingCreditsUri by mutableStateOf<String?>(null)

    // The show is set to play its credits through ("Always watch credits" in the credits card).
    var alwaysWatchCredits by mutableStateOf(false)
    var creditsCountdown by mutableStateOf<Int?>(null)
    var pendingOffsetKey by mutableIntStateOf(0)

    // The transient Restart chip, offered after resuming partway into a file.
    var showResumeChip by mutableStateOf(false)

    // Authoritative playback state, driven by the player itself.
    var isPlaying by mutableStateOf(player.isPlaying)

    // Stamp "last played = now" once when this item actually starts, so the floating resume
    // button targets it immediately (reset per file in playNext).
    var playedStamped by mutableStateOf(false)
    var isBuffering by mutableStateOf(player.playbackState == Player.STATE_BUFFERING)
    var playbackError by mutableStateOf<PlaybackException?>(player.playerError)

    // Video dimensions — drive screen orientation to the video's shape.
    var videoWidth by mutableIntStateOf(player.videoSize.width)
    var videoHeight by mutableIntStateOf(player.videoSize.height)

    // Terminal "finished" state (STATE_ENDED) + what plays next: the show's following
    // episode, or the next file in the folder in natural order. Resolved when a file starts —
    // so the options panel's Play Next works mid-video — and refreshed when it ends.
    var ended by mutableStateOf(player.playbackState == Player.STATE_ENDED)
    var upNext by mutableStateOf(UpNext.NONE)

    // The file [upNext] was resolved for — track choice waits until it's this one.
    var upNextUri by mutableStateOf<String?>(null)

    // Autoplay countdown: non-null while an auto-advance is pending at end-of-video. A
    // "Not Now"/"Cancel" suppresses this transition's auto-advance (the effect is in
    // PlayerScreen, after playNext).
    var autoCountdown by mutableStateOf<Int?>(null)
    var autoplaySuppressed by mutableStateOf(false)

    // A playback error happened this visit (its ending doesn't count as a completed video).
    var hadPlaybackError by mutableStateOf(false)

    // Orientation override — session-local, persists across a Play-next swap (a
    // per-session viewing choice, not a per-file property), resets to Auto only on
    // leaving the player. A cycle flashes a transient OrientationHud pill.
    var orientationMode by mutableStateOf(OrientationMode.AUTO)
    var showOrientationHud by mutableStateOf(false)
    var orientationHudKey by mutableIntStateOf(0)

    // Gesture-lock state — when locked, only the unlock chip is live.
    var locked by mutableStateOf(false)

    // Video surface scaling — session-local, resets to Fit on each open. Applied to
    // the PlayerView's resizeMode; a cycle flashes a transient AspectHud pill.
    var aspectMode by mutableStateOf(AspectMode.FIT)
    var showAspectHud by mutableStateOf(false)
    var aspectHudKey by mutableIntStateOf(0)

    // Whether the controls are showing (the rules are in PlayerScreen, at controlsHeldOpen).
    var controlsVisible by mutableStateOf(true)

    // Bumped by every remote key, so the controls stay up while the remote is in use.
    var remoteActivity by mutableIntStateOf(0)
    var optionsPanelOpen by mutableStateOf(false)
    var speedPillOpen by mutableStateOf(false)
    var seekBarDragging by mutableStateOf(false)

    // Double-tap seek state
    var doubleTapSide by mutableStateOf<SeekSide?>(null)
    var accumulatedSeekMs by mutableLongStateOf(0L)
    var doubleTapKey by mutableIntStateOf(0)
    var lastTapSide by mutableStateOf<SeekSide?>(null)
    var lastTapTime by mutableLongStateOf(0L)

    // File Info sheet data — loaded once on first open (file metadata via MediaStore,
    // stream info snapshotted off the player).
    var fileInfo by mutableStateOf<FileInfo?>(null)

    // The unsupported-codec pill, and the file + codec it was last shown for.
    var showCodecHud by mutableStateOf(false)
    var codecHudLabel by mutableStateOf("")
    var codecHudKey by mutableIntStateOf(0)
    var notifiedUnsupportedFor by mutableStateOf<String?>(null)

    // Sleep timer state lives in the app-wide SleepTimer (shared with the music player).

    // Suppresses the Ended/replay overlay after an End-of-video timer fires.
    var sleepPausedByTimer by mutableStateOf(false)

    // Transient confirmation pill (arm / off / paused), on its own dismiss timer.
    var showSleepHud by mutableStateOf(false)
    var sleepHudLabel by mutableStateOf("")
    var sleepHudKey by mutableIntStateOf(0)

    // The player's repeat mode, mirrored for the options panel's tile.
    var repeatMode by mutableIntStateOf(player.repeatMode)
    /** A–B repeat for the file playing; cleared when another file starts. */
    var abRepeat by mutableStateOf(AbRepeat.OFF)

    // The screenshot confirmation pill.
    var showScreenshotHud by mutableStateOf(false)
    var screenshotHudLabel by mutableStateOf("")

    // Non-null once a shot has saved, so the pill can offer Share.
    var lastScreenshotUri by mutableStateOf<Uri?>(null)
    var screenshotHudKey by mutableIntStateOf(0)

    // TV: the screen itself has focus / focus is somewhere inside it.
    var rootFocused by mutableStateOf(false)
    var rootHasFocus by mutableStateOf(false)

    // A Back handled on key-down; its key-up is swallowed too, or the activity would act on it.
    var remoteBackDown by mutableStateOf(false)
}

/** "14m left" for a minute-scale remainder, "45s left" under a minute. */
/** How long the resume decision waits for a file's length before giving up. */
private const val RESUME_WAIT_MS = 15_000L


/**
 * Clamps a pan [offset] so the content scaled by [scale] about the centre always covers the
 * viewport [size] — i.e. panning stops at the zoomed image's edges and never reveals a gap.
 * At scale s the content overhangs each side by (s-1)/2 of the dimension.
 */
private fun clampPan(offset: Offset, scale: Float, size: IntSize): Offset {
    val maxX = (scale - 1f) * size.width / 2f
    val maxY = (scale - 1f) * size.height / 2f
    return Offset(
        offset.x.coerceIn(-maxX, maxX),
        offset.y.coerceIn(-maxY, maxY),
    )
}

/**
 * Writes [bitmap] as a PNG into Pictures/VixPlay via MediaStore, gallery-visible.
 * On API 29+ uses the IS_PENDING scoped-storage flow (no permission); on 24–28 the
 * caller has already secured WRITE_EXTERNAL_STORAGE.
 *
 * Returns the new item's URI so it can be shared, or null on any failure — sharing must
 * hand over the file that actually landed in the gallery, not a second capture.
 */
private fun saveBitmapToGallery(context: Context, bitmap: Bitmap, title: String): Uri? {
    val safeTitle = title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40).ifBlank { "video" }
    val name = "VixPlay_${safeTitle}_${System.currentTimeMillis()}.png"
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/VixPlay")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return try {
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        null
    }
}

/** Hands the saved shot to the system chooser, which is itself the confirmation step. */
private fun shareScreenshot(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, AppText.get(R.string.share_screenshot)))
}

/** Writes the current position to the fast MMKV resume path, guarded against 0. */
private fun flushPositionFast(player: ExoPlayer, viewModel: PlayerViewModel) {
    val pos = player.currentPosition
    if (pos > 0) viewModel.savePositionFast(pos)
}

/** Broadcast action for the in-PiP play/pause RemoteAction. */
private const val ACTION_PIP_TOGGLE = "com.devbytes.vixplayer.app.action.PIP_TOGGLE"

/** The intent that started this activity's task (its root), or null if the task isn't found. */
private fun Activity.taskBaseIntent(): Intent? =
    getSystemService(ActivityManager::class.java)?.appTasks?.firstOrNull { task ->
        val info = task.taskInfo ?: return@firstOrNull false
        val id = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.taskId else @Suppress("DEPRECATION") info.persistentId
        id == taskId
    }?.taskInfo?.baseIntent

/**
 * PiP params: the video's aspect ratio (clamped to Android's allowed PiP range) plus a
 * single play/pause RemoteAction — the only control that works in the tiny window.
 */
@androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
private fun buildPipParams(
    context: Context,
    width: Int,
    height: Int,
    isPlaying: Boolean,
): PictureInPictureParams {
    val ratio = if (width > 0 && height > 0) {
        val value = width.toFloat() / height
        when {
            value < 0.4185f -> Rational(100, 239)
            value > 2.39f -> Rational(239, 100)
            else -> Rational(width, height)
        }
    } else {
        Rational(16, 9)
    }
    val icon = Icon.createWithResource(
        context, if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
    )
    val label = if (isPlaying) AppText.get(R.string.pause) else AppText.get(R.string.play)
    val pendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(ACTION_PIP_TOGGLE).setPackage(context.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    return PictureInPictureParams.Builder()
        .setAspectRatio(ratio)
        .setActions(listOf(RemoteAction(icon, label, label, pendingIntent)))
        .build()
}

/** Best-effort MIME from a subtitle filename's extension; defaults to SubRip. */
private fun subtitleMimeFor(name: String): String =
    when (name.substringAfterLast('.', "").lowercase()) {
        "vtt" -> MimeTypes.TEXT_VTT
        "ssa", "ass" -> MimeTypes.TEXT_SSA
        "ttml", "xml", "dfxp" -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }

/**
 * The file's name as the app that owns it gives it, or null. That app may refuse (no read
 * grant, or one that has expired) or fail in its own provider: a missing name must never
 * take the player down, which shows its own error if the file can't be read either.
 */
private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
}.getOrNull()

/** The app or system that owns the file refused to let VixPlay read it. */
private fun PlaybackException.isAccessRefused(): Boolean =
    errorCode == PlaybackException.ERROR_CODE_IO_NO_PERMISSION ||
        generateSequence(cause) { it.cause }.take(10).any { it is SecurityException }

/**
 * Maps a recoverable network/IO [PlaybackException] to a user-facing message, or null for
 * anything else (codec/decoder errors, where re-preparing won't help). A non-null result
 * is the signal that the error overlay should offer Retry.
 */
private fun networkErrorMessageFor(error: PlaybackException): String? =
    when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
            AppText.get(R.string.can_t_reach_the_server_check_your_connection_and)
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            AppText.get(R.string.access_denied_or_not_found_check_the_url_or_cred)
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            AppText.get(R.string.this_link_doesn_t_point_to_a_playable_stream)
        else -> null
    }

/** Unwraps the host Activity from a (possibly wrapped) Compose context. */
private fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** An SSA/ASS subtitle track, raw or already turned into cues during extraction. */
private fun Tracks.hasSsaSubtitles(): Boolean = groups.any { group ->
    (0 until group.length).any { i ->
        val format = group.getTrackFormat(i)
        format.sampleMimeType == MimeTypes.TEXT_SSA || format.codecs == MimeTypes.TEXT_SSA
    }
}

/** The system brightness setting (0–255) as a window brightness, 0.01–1. */
private fun systemBrightness(context: Context): Float =
    (Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f)
        .coerceIn(0.01f, 1f)

/**
 * Offers the file to the other players on the device (a chooser without VixPlay in it), for
 * when this one can't decode it. Read access goes with it for content:// URIs.
 */
private fun openInAnotherApp(context: Context, uri: String) {
    // Android won't hand a file:// URI to another app; use the file's MediaStore entry instead.
    val parsed = Uri.parse(uri).let { if (it.scheme == "file") mediaStoreUriFor(context, it.path) ?: it else it }
    val type = runCatching { context.contentResolver.getType(parsed) }.getOrNull() ?: "video/*"
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(parsed, type)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val chooser = Intent.createChooser(view, context.getString(R.string.open_with_another_app))
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
    runCatching { context.startActivity(chooser) }.onFailure {
        android.util.Log.w("PlayerScreen", "can't hand a ${parsed.scheme} URI to another app", it)
        Toast.makeText(context, R.string.no_other_app_can_open_this_file, Toast.LENGTH_SHORT).show()
    }
}

/** The MediaStore content URI of the file at [path], if MediaStore knows it. */
private fun mediaStoreUriFor(context: Context, path: String?): Uri? {
    if (path.isNullOrBlank()) return null
    // MediaStore stores the real path: /sdcard/… is a link to /storage/emulated/0/….
    val paths = listOfNotNull(path, runCatching { java.io.File(path).canonicalPath }.getOrNull()).distinct()
    val where = paths.joinToString(" OR ") { "${android.provider.MediaStore.MediaColumns.DATA} = ?" }
    // The video and audio collections: the app can read those; the Files collection hides
    // other apps' media from it.
    return listOf(
        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
    ).firstNotNullOfOrNull { collection ->
        runCatching {
            context.contentResolver.query(
                collection, arrayOf(android.provider.MediaStore.MediaColumns._ID), where, paths.toTypedArray(), null,
            )?.use { c -> if (c.moveToFirst()) android.content.ContentUris.withAppendedId(collection, c.getLong(0)) else null }
        }.getOrNull()
    }
}
