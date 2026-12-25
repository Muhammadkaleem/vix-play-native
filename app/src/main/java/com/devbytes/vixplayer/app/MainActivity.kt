package com.devbytes.vixplayer.app

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.defaultplayer.DefaultPlayer
import androidx.compose.runtime.CompositionLocalProvider
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.devbytes.vixplayer.app.ads.AdsController
import com.devbytes.vixplayer.app.briefing.BriefingNotifier
import com.devbytes.vixplayer.app.data.repository.SettingsRepository
import com.devbytes.vixplayer.app.notifications.PulseEvaluator
import com.devbytes.vixplayer.app.notifications.PulseNotifier
import com.devbytes.vixplayer.app.notifications.PulseScheduler
import com.devbytes.vixplayer.app.player.PipController
import com.devbytes.vixplayer.app.player.PlaybackService
import com.devbytes.vixplayer.app.update.AppUpdater
import com.devbytes.vixplayer.app.shortcuts.AppShortcuts
import com.devbytes.vixplayer.app.shortcuts.ShortcutRequest
import com.devbytes.vixplayer.app.widget.ContinueWatchingPublisher
import com.devbytes.vixplayer.app.ui.VixPlayNavGraph
import com.devbytes.vixplayer.app.ui.splash.SplashViewModel
import com.devbytes.vixplayer.app.ui.theme.ThemeViewModel
import com.devbytes.vixplayer.app.ui.theme.VixPlayTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val splashViewModel: SplashViewModel by viewModels()
    private val themeViewModel: ThemeViewModel by viewModels()

    @Inject lateinit var adsController: AdsController
    @Inject lateinit var castController: com.devbytes.vixplayer.app.cast.CastController
    @Inject lateinit var pulseScheduler: PulseScheduler
    @Inject lateinit var pulseEvaluator: PulseEvaluator
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var continueWatching: ContinueWatchingPublisher

    /** PlayerScreen registers its PiP contract here; the OS hooks below call it. */
    val pipController = PipController()

    /**
     * Media handed to us by another app via ACTION_VIEW / ACTION_SEND. A one-shot the nav
     * graph consumes to jump straight into the player, bypassing the splash permission gate
     * — the launching app already granted read access through the intent. Cleared once the
     * graph has routed it so a rotation or process return doesn't replay the launch.
     */
    val pendingExternalMedia = mutableStateOf<List<Uri>>(emptyList())

    /**
     * A resume-nudge notification tap carries the video URI here. Distinct from
     * [pendingExternalMedia]: this lands on the player with the library beneath it (Back →
     * library), whereas an external open makes the player the root (Back → caller).
     */
    val pendingPulsePlayUri = mutableStateOf<String?>(null)
    /** A tap on the playback notification: show what's playing. One-shot, like the others. */
    val pendingOpenNowPlaying = mutableStateOf(false)

    /** A Daily Briefing notification tap asks to open today's brief with the library beneath. */
    val pendingOpenBriefing = mutableStateOf(false)

    /** An app shortcut or the Continue watching widget: where to go once the splash is done. */
    val pendingShortcut = mutableStateOf<ShortcutRequest?>(null)

    // ── In-app updates (Google Play) ──────────────────────────────────────────
    /** Launcher for the Play update consent/progress UI (registered on the Activity). */
    private val updateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        // Analytics only — onResume reconciles in-progress / downloaded state.
        if (::appUpdater.isInitialized) appUpdater.onPromptResult(result.resultCode)
    }

    /** Flipped true when a Flexible update has downloaded; drives the restart Snackbar. */
    private val updateReady = mutableStateOf(false)

    private lateinit var appUpdater: AppUpdater

    /** The consent check and ads SDK have been started from this activity. */
    private var adsStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { !splashViewModel.checkDone.value }
        super.onCreate(savedInstanceState)
        // Android's chooser, opened by "Set as default player", came back to VixPlay: say whether
        // it's now the default and go back to where the user was (the clip isn't played).
        if (DefaultPlayer.isProbe(intent)) {
            DefaultPlayer.onProbeReceived(this)
            finish()
            return
        }
        DefaultPlayer.reportState(this)
        // Chromecast: loads the Cast SDK off the main thread (nothing on TVs or without Play services).
        castController.init()
        enableEdgeToEdge()
        pendingExternalMedia.value = extractMedia(intent)
        pendingPulsePlayUri.value = intent?.getStringExtra(PulseNotifier.EXTRA_PLAY_URI)
        if (savedInstanceState == null) logPulseOpen(intent)
        pendingOpenNowPlaying.value = intent?.action == PlaybackService.ACTION_OPEN_NOW_PLAYING
        pendingOpenBriefing.value = intent?.getBooleanExtra(BriefingNotifier.EXTRA_OPEN_BRIEFING, false) == true
        pendingShortcut.value = AppShortcuts.fromIntent(intent)
        // Crash breadcrumb: external-open sessions exercise a different (intent-granted URI)
        // code path than in-app browsing.
        if (pendingExternalMedia.value.isNotEmpty()) {
            FirebaseCrashlytics.getInstance().setCustomKey("external_open", true)
        }
        // Record app usage (kills the idle nudge condition, acknowledges the library) and
        // (re)schedule the Pulse job if enabled.
        lifecycleScope.launch {
            // Pulse bookkeeping must never take down app startup.
            runCatching {
                pulseEvaluator.onAppOpened()
                if (settingsRepository.pulseSettings.first().master) pulseScheduler.schedule()
            }
        }
        // Check for a Play update: Flexible in the background by default, escalating to the
        // Immediate blocking flow for high-priority / very-stale releases. No-op off-Play.
        appUpdater = AppUpdater(this, updateLauncher) { updateReady.value = true }
        appUpdater.checkForUpdate()
        val isTv = TvDevice.isTv(this)
        setContent {
            val themeState by themeViewModel.themeState.collectAsState()
            VixPlayTheme(mode = themeState.mode, accent = themeState.accent) {
                CompositionLocalProvider(LocalIsTv provides isTv) {
                    VixPlayNavGraph(
                        pendingExternalMedia = pendingExternalMedia.value,
                        onExternalMediaConsumed = { pendingExternalMedia.value = emptyList() },
                        pulsePlayUri = pendingPulsePlayUri.value,
                        onPulsePlayConsumed = { pendingPulsePlayUri.value = null },
                        openNowPlaying = pendingOpenNowPlaying.value,
                        onNowPlayingConsumed = { pendingOpenNowPlaying.value = false },
                        openBriefing = pendingOpenBriefing.value,
                        onBriefingConsumed = { pendingOpenBriefing.value = false },
                        shortcut = pendingShortcut.value,
                        onShortcutConsumed = { pendingShortcut.value = null },
                        updateReady = updateReady.value,
                        onInstallUpdate = { appUpdater.completeUpdate() },
                        // EEA consent (UMP), then the ads SDK: only once there's a screen that can
                        // show an ad. Starting them with the app took a third of the main thread
                        // while Home was being drawn, and ran while a video opened from another
                        // app. The banner stays hidden until this resolves, so no ad loads before
                        // consent.
                        onLibraryShown = {
                            if (!adsStarted) {
                                adsStarted = true
                                adsController.ensureConsentAndInit(this@MainActivity)
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Session counting for the interstitial frequency rules.
        adsController.onAppForeground()
    }

    override fun onStop() {
        adsController.onAppBackground()
        // Leaving the app: bring the widget and the "Resume" shortcut up to date with what was watched.
        continueWatching.refresh()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // Resume an interrupted Immediate update; re-surface a finished Flexible download.
        if (::appUpdater.isInitialized) appUpdater.onResume()
    }

    override fun onDestroy() {
        if (::appUpdater.isInitialized) appUpdater.unregister()
        super.onDestroy()
    }

    /** A Library Pulse notification (or its Resume button) opened the app. */
    private fun logPulseOpen(intent: Intent?) {
        if (intent?.getBooleanExtra(PulseNotifier.EXTRA_FROM_PULSE, false) != true) return
        Analytics.log(
            this,
            Analytics.PULSE_NOTIFICATION,
            "action" to "opened",
            "trigger" to intent.getStringExtra(PulseNotifier.EXTRA_TRIGGER),
            "via" to intent.getStringExtra(PulseNotifier.EXTRA_VIA),
            "has_image" to intent.getBooleanExtra(PulseNotifier.EXTRA_HAS_IMAGE, false).toString(),
        )
    }

    // A file opened (or a Pulse tap) while the app is already running arrives here.
    override fun onNewIntent(intent: Intent) {
        if (DefaultPlayer.isProbe(intent)) {
            super.onNewIntent(intent)
            DefaultPlayer.onProbeReceived(this)
            return
        }
        super.onNewIntent(intent)
        setIntent(intent)
        val media = extractMedia(intent)
        if (media.isNotEmpty()) pendingExternalMedia.value = media
        intent.getStringExtra(PulseNotifier.EXTRA_PLAY_URI)?.let { pendingPulsePlayUri.value = it }
        logPulseOpen(intent)
        if (intent.getBooleanExtra(BriefingNotifier.EXTRA_OPEN_BRIEFING, false)) pendingOpenBriefing.value = true
        if (intent.action == PlaybackService.ACTION_OPEN_NOW_PLAYING) pendingOpenNowPlaying.value = true
        AppShortcuts.fromIntent(intent)?.let { pendingShortcut.value = it }
    }

    /** Pulls playable URIs out of a VIEW / SEND / SEND_MULTIPLE intent (empty otherwise). */
    private fun extractMedia(intent: Intent?): List<Uri> = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data?.let { listOf(it) } ?: emptyList()
        Intent.ACTION_SEND ->
            (IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri)
                ?.let { listOf(it) } ?: emptyList()
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: emptyList()
        else -> emptyList()
    }

    // Home / recents while a video is actively playing → seamless PiP. The decision
    // (is this a playing video on the player route?) is owned by PlayerScreen.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && pipController.canEnterPip()) {
            pipController.buildParams()?.let { enterPictureInPictureMode(it) }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipController.onModeChanged(isInPictureInPictureMode)
    }
}
