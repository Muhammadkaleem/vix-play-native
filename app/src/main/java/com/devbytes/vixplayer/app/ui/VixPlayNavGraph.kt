package com.devbytes.vixplayer.app.ui

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import android.app.Activity
import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.google.firebase.crashlytics.FirebaseCrashlytics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.devbytes.vixplayer.app.ads.AdBanner
import com.devbytes.vixplayer.app.ads.AdsViewModel
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.analytics.PlaybackAnalytics
import com.devbytes.vixplayer.app.shortcuts.ShortcutRequest
import com.devbytes.vixplayer.app.shortcuts.ShortcutTarget
import com.devbytes.vixplayer.app.player.PlaybackKind
import com.devbytes.vixplayer.app.navigation.ABOUT_PRO_ROUTE
import com.devbytes.vixplayer.app.navigation.PRO_REWARDS_ROUTE
import com.devbytes.vixplayer.app.navigation.REWARD_HISTORY_ROUTE
import com.devbytes.vixplayer.app.ui.premium.ProRewardsScreen
import com.devbytes.vixplayer.app.ui.premium.RewardConfig
import com.devbytes.vixplayer.app.ui.premium.RewardHistoryScreen
import com.devbytes.vixplayer.app.navigation.BRIEFING_ROUTE
import com.devbytes.vixplayer.app.navigation.BRIEFING_SETTINGS_ROUTE
import com.devbytes.vixplayer.app.navigation.BRIEFING_SETUP_ROUTE
import com.devbytes.vixplayer.app.navigation.SPLASH_ROUTE
import com.devbytes.vixplayer.app.navigation.AUDIO_PLAYER_ROUTE
import com.devbytes.vixplayer.app.navigation.AUDIO_ROUTE
import com.devbytes.vixplayer.app.navigation.CAST_ROUTE
import com.devbytes.vixplayer.app.navigation.EQUALIZER_ROUTE
import com.devbytes.vixplayer.app.navigation.FOLDER_BROWSER_ROUTE
import com.devbytes.vixplayer.app.navigation.GESTURE_REMAP_ROUTE
import com.devbytes.vixplayer.app.navigation.HISTORY_ROUTE
import com.devbytes.vixplayer.app.navigation.HOME_ROUTE
import com.devbytes.vixplayer.app.navigation.TAB_HOME_ROUTE
import com.devbytes.vixplayer.app.navigation.VIDEO_LIST_ROUTE
import com.devbytes.vixplayer.app.navigation.videoListRoute
import com.devbytes.vixplayer.app.navigation.FOLDER_VIDEOS_ROUTE
import com.devbytes.vixplayer.app.navigation.SHOW_ROUTE
import com.devbytes.vixplayer.app.navigation.showRoute
import com.devbytes.vixplayer.app.ui.shows.ShowScreen
import com.devbytes.vixplayer.app.navigation.folderVideosRoute
import com.devbytes.vixplayer.app.navigation.SHORTS_FEED_ROUTE
import com.devbytes.vixplayer.app.ui.dashboard.ShortsFeedScreen
import com.devbytes.vixplayer.app.navigation.NETWORK_ROUTE
import com.devbytes.vixplayer.app.navigation.NETWORK_STREAM_ROUTE
import com.devbytes.vixplayer.app.navigation.NOTIFICATIONS_ROUTE
import com.devbytes.vixplayer.app.navigation.LYRICS_SETTINGS_ROUTE
import com.devbytes.vixplayer.app.navigation.PLAYBACK_DEFAULTS_ROUTE
import com.devbytes.vixplayer.app.navigation.PLAYER_ROUTE
import com.devbytes.vixplayer.app.navigation.PLAYLISTS_ROUTE
import com.devbytes.vixplayer.app.navigation.PLAYLIST_DETAIL_ROUTE
import com.devbytes.vixplayer.app.navigation.playlistDetailRoute
import com.devbytes.vixplayer.app.navigation.PRIVATE_FOLDER_ROUTE
import com.devbytes.vixplayer.app.navigation.SEARCH_ROUTE
import com.devbytes.vixplayer.app.navigation.SETTINGS_ROUTE
import com.devbytes.vixplayer.app.navigation.SMB_BROWSER_ROUTE
import com.devbytes.vixplayer.app.navigation.SUBTITLE_DEFAULTS_ROUTE
import com.devbytes.vixplayer.app.navigation.TRASH_ROUTE
import com.devbytes.vixplayer.app.navigation.TAB_AUDIO_ROUTE
import com.devbytes.vixplayer.app.navigation.TAB_NETWORK_ROUTE
import com.devbytes.vixplayer.app.navigation.TAB_SETTINGS_ROUTE
import com.devbytes.vixplayer.app.navigation.TAB_VIDEO_ROUTE
import com.devbytes.vixplayer.app.navigation.THEME_SKINS_ROUTE
import com.devbytes.vixplayer.app.navigation.audioPlayerRoute
import com.devbytes.vixplayer.app.navigation.playerRoute
import com.devbytes.vixplayer.app.navigation.searchRoute
import com.devbytes.vixplayer.app.navigation.smbBrowserRoute
import androidx.compose.foundation.layout.Column
import com.devbytes.vixplayer.app.briefing.ui.BriefingScreen
import com.devbytes.vixplayer.app.briefing.ui.BriefingSettingsScreen
import com.devbytes.vixplayer.app.briefing.ui.SetupWizardScreen
import com.devbytes.vixplayer.app.ui.audio.AudioLibraryScreen
import com.devbytes.vixplayer.app.ui.dashboard.DashboardScreen
import com.devbytes.vixplayer.app.ui.dashboard.DashboardSource
import com.devbytes.vixplayer.app.ui.dashboard.VideoListScreen
import com.devbytes.vixplayer.app.ui.audio.MiniPlayer
import com.devbytes.vixplayer.app.ui.audio.MiniPlayerViewModel
import com.devbytes.vixplayer.app.ui.audio.AudioPlayerScreen
import com.devbytes.vixplayer.app.ui.audio.EqualizerScreen
import com.devbytes.vixplayer.app.ui.audio.PlaylistDetailScreen
import com.devbytes.vixplayer.app.ui.audio.PlaylistsScreen
import com.devbytes.vixplayer.app.ui.common.LocalBottomBarInset
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import com.devbytes.vixplayer.app.ui.common.TvSafeVertical
import com.devbytes.vixplayer.app.ui.common.TvSafeHorizontal
import com.devbytes.vixplayer.app.ui.common.VixBottomNav
import com.devbytes.vixplayer.app.ui.library.FolderBrowserScreen
import com.devbytes.vixplayer.app.ui.library.HistoryScreen
import com.devbytes.vixplayer.app.ui.library.SearchScreen
import com.devbytes.vixplayer.app.ui.library.TrashScreen
import com.devbytes.vixplayer.app.ui.network.CastScreen
import com.devbytes.vixplayer.app.ui.network.NetworkScreen
import com.devbytes.vixplayer.app.ui.network.NetworkStreamScreen
import com.devbytes.vixplayer.app.ui.network.SmbBrowserScreen
import com.devbytes.vixplayer.app.ui.player.PlayerScreen
import com.devbytes.vixplayer.app.ui.settings.AboutProScreen
import com.devbytes.vixplayer.app.ui.settings.GestureRemapScreen
import com.devbytes.vixplayer.app.ui.settings.NotificationsScreen
import com.devbytes.vixplayer.app.ui.settings.LyricsSettingsScreen
import com.devbytes.vixplayer.app.ui.settings.PlaybackDefaultsScreen
import com.devbytes.vixplayer.app.ui.settings.PrivateFolderScreen
import com.devbytes.vixplayer.app.ui.settings.SettingsScreen
import com.devbytes.vixplayer.app.ui.settings.SubtitleDefaultsScreen
import com.devbytes.vixplayer.app.ui.settings.ThemeSkinsScreen
import com.devbytes.vixplayer.app.ui.splash.SplashScreen
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.navigation.NavOptionsBuilder
import com.devbytes.vixplayer.app.ui.player.PlayerOrientation
import com.devbytes.vixplayer.app.ui.player.ROTATION_FAILSAFE_MS
import com.devbytes.vixplayer.app.ui.player.probeVideoOrientation
import com.devbytes.vixplayer.app.ui.theme.AmoledBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Sentinel for "expand whatever is already playing" — the mini-player has no track to
 * request, and `AudioPlayerViewModel.ensureQueued` ignores non-positive ids, so this
 * opens the now-playing screen without disturbing the queue.
 */
private const val NOW_PLAYING_ID = -1L

/** How long a library screen is up before the consent check and the ads SDK start. */
private const val LIBRARY_SETTLED_MS = 1_500L

/** Extra room between the banner and the tabs (or mini-player) under it, against accidental taps. */
private val BANNER_NAV_GAP = 16.dp

// ── Navigation motion system ─────────────────────────────────────────────────
// A single classifier picks one of three motions per transition (see classifyMotion),
// so all ~35 destinations share one coherent language with nothing configured per-screen.
// Durations/easings live here as the one place to retune on-device.

private const val DUR_SLIDE = 300           // forward / back shared-axis
private const val DUR_MODAL = 300           // full-screen fade + scale
private const val FADE_THROUGH_OUT = 90     // tab switch: outgoing fade
private const val FADE_THROUGH_IN = 180     // tab switch: incoming fade (delayed by _OUT)

/** Material 3 emphasized easings — the "settles into place" quality that reads as designed. */
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

/** Full-screen surfaces get the modal fade+scale (not a lateral page motion). */
private val FULLSCREEN_ROUTES = setOf(
    PLAYER_ROUTE, AUDIO_PLAYER_ROUTE, SHORTS_FEED_ROUTE, SPLASH_ROUTE,
    BRIEFING_ROUTE, BRIEFING_SETUP_ROUTE, BRIEFING_SETTINGS_ROUTE,
)

private enum class NavMotion { FORWARD, TAB, FULLSCREEN }

/**
 * Classifies a transition by the relationship between the two destinations — not by which
 * screen it is — so a tab switch that *restores a deep sub-screen* is still detected as a
 * tab switch (cross-graph), resolving the saveState/restoreState vs forward-slide conflict.
 */
private fun classifyMotion(initial: NavBackStackEntry, target: NavBackStackEntry): NavMotion {
    val ir = initial.destination.route
    val tr = target.destination.route
    if (ir in FULLSCREEN_ROUTES || tr in FULLSCREEN_ROUTES) return NavMotion.FULLSCREEN
    // Peer tabs live in different nested graphs (tab_home / tab_video / …).
    return if (initial.destination.parent?.route != target.destination.parent?.route)
        NavMotion.TAB else NavMotion.FORWARD
}

private fun enterFor(motion: NavMotion, slidePx: Int): EnterTransition = when (motion) {
    NavMotion.FULLSCREEN -> fadeIn(tween(DUR_MODAL, easing = FastOutSlowInEasing)) +
        scaleIn(initialScale = 0.92f, animationSpec = tween(DUR_MODAL, easing = EmphasizedDecelerate))
    NavMotion.TAB -> fadeIn(tween(FADE_THROUGH_IN, delayMillis = FADE_THROUGH_OUT, easing = FastOutSlowInEasing)) +
        scaleIn(initialScale = 0.92f, animationSpec = tween(FADE_THROUGH_IN, delayMillis = FADE_THROUGH_OUT, easing = EmphasizedDecelerate))
    NavMotion.FORWARD -> fadeIn(tween(DUR_SLIDE, easing = FastOutSlowInEasing)) +
        slideInHorizontally(tween(DUR_SLIDE, easing = EmphasizedDecelerate)) { slidePx }
}

private fun exitFor(motion: NavMotion, slidePx: Int): ExitTransition = when (motion) {
    NavMotion.FULLSCREEN -> fadeOut(tween(DUR_MODAL, easing = FastOutSlowInEasing)) +
        scaleOut(targetScale = 0.92f, animationSpec = tween(DUR_MODAL, easing = EmphasizedAccelerate))
    NavMotion.TAB -> fadeOut(tween(FADE_THROUGH_OUT, easing = FastOutSlowInEasing))
    NavMotion.FORWARD -> fadeOut(tween(DUR_SLIDE, easing = FastOutSlowInEasing)) +
        slideOutHorizontally(tween(DUR_SLIDE, easing = EmphasizedAccelerate)) { -slidePx }
}

private fun popEnterFor(motion: NavMotion, slidePx: Int): EnterTransition = when (motion) {
    NavMotion.FULLSCREEN -> fadeIn(tween(DUR_MODAL, easing = FastOutSlowInEasing)) +
        scaleIn(initialScale = 0.92f, animationSpec = tween(DUR_MODAL, easing = EmphasizedDecelerate))
    NavMotion.TAB -> fadeIn(tween(FADE_THROUGH_IN, delayMillis = FADE_THROUGH_OUT, easing = FastOutSlowInEasing)) +
        scaleIn(initialScale = 0.92f, animationSpec = tween(FADE_THROUGH_IN, delayMillis = FADE_THROUGH_OUT, easing = EmphasizedDecelerate))
    // Returning screen slides back in from the left.
    NavMotion.FORWARD -> fadeIn(tween(DUR_SLIDE, easing = FastOutSlowInEasing)) +
        slideInHorizontally(tween(DUR_SLIDE, easing = EmphasizedDecelerate)) { -slidePx }
}

private fun popExitFor(motion: NavMotion, slidePx: Int): ExitTransition = when (motion) {
    NavMotion.FULLSCREEN -> fadeOut(tween(DUR_MODAL, easing = FastOutSlowInEasing)) +
        scaleOut(targetScale = 0.92f, animationSpec = tween(DUR_MODAL, easing = EmphasizedAccelerate))
    NavMotion.TAB -> fadeOut(tween(FADE_THROUGH_OUT, easing = FastOutSlowInEasing))
    // Current screen exits to the right on back.
    NavMotion.FORWARD -> fadeOut(tween(DUR_SLIDE, easing = FastOutSlowInEasing)) +
        slideOutHorizontally(tween(DUR_SLIDE, easing = EmphasizedAccelerate)) { slidePx }
}

/** Switches bottom-nav tabs the same way VixBottomNav does (save/restore per-tab state). */
private fun switchTab(navController: androidx.navigation.NavController, tabRoute: String) {
    navController.navigate(tabRoute) {
        // Pop to the Home *screen*, not the Home graph: popping up to the graph entry also pops
        // its start screen, leaving an empty graph shell under the new tab — Back from any tab
        // then exited the app (or fell through to a stale tab) instead of returning Home.
        popUpTo(HOME_ROUTE) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun VixPlayNavGraph(
    pendingExternalMedia: List<Uri> = emptyList(),
    onExternalMediaConsumed: () -> Unit = {},
    pulsePlayUri: String? = null,
    onPulsePlayConsumed: () -> Unit = {},
    /** The playback notification was tapped — show what's playing. */
    openNowPlaying: Boolean = false,
    onNowPlayingConsumed: () -> Unit = {},
    openBriefing: Boolean = false,
    onBriefingConsumed: () -> Unit = {},
    /** An app shortcut or widget tap, routed once the splash has finished. */
    shortcut: ShortcutRequest? = null,
    onShortcutConsumed: () -> Unit = {},
    /** True once a Flexible Play update has downloaded — shows the restart Snackbar. */
    updateReady: Boolean = false,
    onInstallUpdate: () -> Unit = {},
    /** A library screen (not the splash, a player or a feed) has been on screen for a moment. */
    onLibraryShown: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route
    val context = LocalContext.current
    val adsViewModel: AdsViewModel = hiltViewModel()
    val reviewViewModel: com.devbytes.vixplayer.app.review.ReviewViewModel = hiltViewModel()

    // The video player's orientation hand-over (see PlayerOrientation): the window turns for the
    // video before the player is drawn and back before the screen under it is drawn again.
    val isTvDevice = LocalIsTv.current
    val playerOrientation = remember(context, isTvDevice) {
        PlayerOrientation(context as? Activity, isTvDevice)
    }
    val openScope = rememberCoroutineScope()
    var openingPlayer by remember { mutableStateOf(false) }
    /** The back-stack id of the player entry that has been composed (on screen), if any. */
    var playerOnScreen by remember { mutableStateOf<String?>(null) }

    /** Reads the video's shape, prepares its orientation, then pushes the player route.
     *  Every way into the player goes through here; returns once the route is pushed. */
    suspend fun showPlayer(uri: String, navOptions: NavOptionsBuilder.() -> Unit = {}) {
        val orientation = withContext(Dispatchers.IO) {
            probeVideoOrientation(context, Uri.parse(uri))
        }
        playerOrientation.beforeEnter(orientation)
        navController.navigate(playerRoute(Uri.encode(uri)), navOptions)
    }

    /** [showPlayer] for a tap: ignores further taps until this one has opened the player. */
    fun openPlayer(uri: String, navOptions: NavOptionsBuilder.() -> Unit = {}) {
        if (openingPlayer) return
        openingPlayer = true
        openScope.launch {
            try { showPlayer(uri, navOptions) } finally { openingPlayer = false }
        }
    }

    // Crash breadcrumb: which screen the user was on when a crash hit.
    LaunchedEffect(currentRoute) {
        FirebaseCrashlytics.getInstance().setCustomKey("route", currentRoute ?: "none")
    }

    // An external open jumps straight into the player, popping the splash gate — the intent
    // already granted read access, so no permission request is needed. Popping splash
    // inclusive makes the player the back-stack root, so Back finishes to the caller (see the
    // PLAYER_ROUTE onBack below). A warm open (onNewIntent) has no splash to pop, so Back
    // returns to wherever the user was.
    val externalUri = pendingExternalMedia.firstOrNull()?.toString()
    LaunchedEffect(externalUri) {
        if (externalUri != null) {
            // Leaving a player another app opened must never show an interstitial.
            adsViewModel.markExternalPlayerVisit()
            reviewViewModel.markExternalPlayerVisit()
            PlaybackAnalytics.markOpenedFromAnotherApp(externalUri)
            // Consumed only once the player is pushed: until then the splash must keep
            // waiting (its autoRequest reads externalUri), or it routes to Home over the player.
            showPlayer(externalUri) {
                popUpTo(SPLASH_ROUTE) { inclusive = true }
                launchSingleTop = true
            }
            onExternalMediaConsumed()
        }
    }

    // Resume-nudge tap: establish the Video home first, then push the player on top, so Back
    // returns to the library rather than exiting (unlike an external open). The video
    // auto-resumes from its saved position via the player's existing MediaStore-id path.
    LaunchedEffect(pulsePlayUri) {
        if (pulsePlayUri != null) {
            navController.navigate(TAB_HOME_ROUTE) {
                popUpTo(SPLASH_ROUTE) { inclusive = true }
                launchSingleTop = true
            }
            showPlayer(pulsePlayUri)
            onPulsePlayConsumed()
        }
    }

    // Playback notification / lock-screen tap: show what's playing. Audio opens the now-playing
    // screen; a video brings its player back (usually already on top, so nothing to do). From a
    // cold start, Home goes beneath first so Back lands in the library.
    val nowPlaying: MiniPlayerViewModel = hiltViewModel()
    LaunchedEffect(openNowPlaying) {
        if (!openNowPlaying) return@LaunchedEffect
        val route = navController.currentDestination?.route
        fun homeBeneath() {
            if (route == null || route == SPLASH_ROUTE) {
                navController.navigate(TAB_HOME_ROUTE) {
                    popUpTo(SPLASH_ROUTE) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        when (nowPlaying.kind.value) {
            PlaybackKind.AUDIO -> if (route != AUDIO_PLAYER_ROUTE) {
                homeBeneath()
                navController.navigate(audioPlayerRoute(NOW_PLAYING_ID)) { launchSingleTop = true }
            }
            PlaybackKind.VIDEO -> if (route != PLAYER_ROUTE) {
                nowPlaying.player.currentMediaItem?.localConfiguration?.uri?.toString()?.let { uri ->
                    homeBeneath()
                    showPlayer(uri)
                }
            }
            PlaybackKind.NONE -> Unit
        }
        onNowPlayingConsumed()
    }

    // Briefing notification tap: land on the brief with the library home beneath (Back → home).
    LaunchedEffect(openBriefing) {
        if (openBriefing) {
            navController.navigate(TAB_HOME_ROUTE) {
                popUpTo(SPLASH_ROUTE) { inclusive = true }
                launchSingleTop = true
            }
            navController.navigate(BRIEFING_ROUTE)
            onBriefingConsumed()
        }
    }

    // App shortcut or Continue watching widget. Unlike the notification taps this waits for the
    // splash to finish (permission check included) and lands on Home, then goes to the target:
    // Search and History in the Video tab, Play a link in the Network tab, or the player.
    LaunchedEffect(shortcut, currentRoute) {
        val request = shortcut ?: return@LaunchedEffect
        if (currentRoute == null || currentRoute == SPLASH_ROUTE) return@LaunchedEffect
        onShortcutConsumed()
        Analytics.log(context, "app_shortcut", "target" to request.target.name.lowercase(), "source" to request.source)
        when (request.target) {
            ShortcutTarget.SEARCH -> {
                switchTab(navController, TAB_VIDEO_ROUTE)
                navController.navigate(searchRoute()) { launchSingleTop = true }
            }
            ShortcutTarget.HISTORY -> {
                switchTab(navController, TAB_VIDEO_ROUTE)
                navController.navigate(HISTORY_ROUTE) { launchSingleTop = true }
            }
            ShortcutTarget.STREAM -> {
                switchTab(navController, TAB_NETWORK_ROUTE)
                navController.navigate(NETWORK_STREAM_ROUTE) { launchSingleTop = true }
            }
            // Its own scope (openPlayer): consuming the request above restarts this effect, which
            // would cancel the player's orientation probe halfway.
            ShortcutTarget.RESUME -> request.uri?.let { openPlayer(it) }
        }
    }

    // The chrome (bottom bar, banner, selected tab) follows the screen on display. Pushing the
    // player changes the back stack a frame before the NavHost swaps it in, and the player's
    // first composition is slow; until it has been composed, the screen underneath is still
    // what's showing, so it keeps its chrome instead of losing the bar and shifting its
    // content while still on screen. (No screen underneath — an external open — counts as
    // full screen.)
    val playerPending = currentRoute == PLAYER_ROUTE && playerOnScreen != backStackEntry?.id
    val shownEntry = if (playerPending) navController.previousBackStackEntry else backStackEntry
    val shownDestination = shownEntry?.destination
    val shownRoute = shownDestination?.route
    val isFullScreen = shownEntry == null
            || shownRoute == PLAYER_ROUTE
            || shownRoute == AUDIO_PLAYER_ROUTE
            || shownRoute == SHORTS_FEED_ROUTE
            || shownRoute == SPLASH_ROUTE
            || shownRoute == BRIEFING_ROUTE
            || shownRoute == BRIEFING_SETUP_ROUTE
            || shownRoute == BRIEFING_SETTINGS_ROUTE

    // Lets the screen draw and settle first; leaving it (a video was opened) starts the wait again.
    LaunchedEffect(isFullScreen) {
        if (!isFullScreen) {
            delay(LIBRARY_SETTLED_MS)
            onLibraryShown()
        }
    }

    // "Library chrome" excludes Settings — no ads while configuring the app or reading
    // legal text. Players/splash are already excluded by isFullScreen.
    val inSettingsTab = shownDestination?.hierarchy?.any { it.route == TAB_SETTINGS_ROUTE } == true
    // The folder browser hosts its own inline native/banner ads, so the app-level banner
    // is suppressed there to avoid stacking two ads on one screen.
    val inFolderBrowser = shownRoute == FOLDER_BROWSER_ROUTE

    val canRequestAds by adsViewModel.canRequestAds.collectAsState()
    val adsEnabled by adsViewModel.adsEnabled.collectAsState()

    // The one interstitial placement: the video player was left for a library screen (HUD back,
    // system back, Up Next back — all pop the route). Opening the equalizer from the player is
    // not an exit. The frequency rules decide whether an ad actually shows.
    var previousRoute by remember { mutableStateOf<String?>(null) }
    var skipPlayerExit by remember { mutableStateOf(false) }
    LaunchedEffect(currentRoute) {
        // The rotation that came with this player swap is done with; the next swap fades again.
        playerOrientation.instantSwap = false
        val prev = previousRoute
        previousRoute = currentRoute
        when {
            prev == PLAYER_ROUTE && skipPlayerExit -> skipPlayerExit = false
            currentRoute == PLAYER_ROUTE && prev != EQUALIZER_ROUTE -> {
                adsViewModel.onPlayerEntered()
                reviewViewModel.onPlayerEntered()
            }
            // The same natural break may also ask for a Play review, but only after the ad rules
            // have decided and no interstitial is on screen; one or the other, never both.
            prev == PLAYER_ROUTE && currentRoute != null && currentRoute != EQUALIZER_ROUTE ->
                (context as? Activity)?.let { activity ->
                    reviewViewModel.onPlayerLeft()
                    adsViewModel.onPlayerExited(activity) {
                        (activity as? androidx.activity.ComponentActivity)?.let { reviewViewModel.onBreakFree(it) }
                    }
                }
        }
    }

    // Flexible-update restart prompt: an indefinite Snackbar with a Restart action. If the
    // user dismisses it, AppUpdater auto-applies the update on the next launch.
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    LaunchedEffect(updateReady) {
        if (updateReady) {
            val result = snackbarHostState.showSnackbar(
                message = AppText.get(R.string.update_ready),
                actionLabel = AppText.get(R.string.restart),
                duration = SnackbarDuration.Indefinite,
            )
            if (result == SnackbarResult.ActionPerformed) onInstallUpdate()
        }
    }

    // Right after an interstitial closes, offer the trade it makes obvious: one rewarded ad for
    // hours without ads. Rate-limited in AdFrequencyPolicy.offersAdFree; Play build only.
    LaunchedEffect(Unit) {
        adsViewModel.adFreeOffers.collect {
            val result = snackbarHostState.showSnackbar(
                message = AppText.get(R.string.skip_ads_like_that_watch_one_short_video_for_hou, RewardConfig.REWARD_PER_AD_MS / RewardConfig.HOUR_MS),
                actionLabel = AppText.get(R.string.go_ad_free),
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            val accepted = result == SnackbarResult.ActionPerformed
            adsViewModel.onAdFreeOffer(accepted)
            if (accepted) navController.navigate(PRO_REWARDS_ROUTE) { launchSingleTop = true }
        }
    }

    // TV: keep screens inside the overscan-safe area; the player, Shorts and splash bleed to the edges.
    // The margins go on the screens and on the bottom chrome, not on the Scaffold, which clips to its
    // bounds and would cut the nav pill's shadow off square.
    val tvSafe = LocalIsTv.current &&
        shownEntry != null &&
        shownRoute != PLAYER_ROUTE && shownRoute != SHORTS_FEED_ROUTE && shownRoute != SPLASH_ROUTE
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            // Mini-player sits above the tabs and inside the same slot, so Scaffold
            // padding accounts for both and content is never hidden behind it.
            Column(
                if (tvSafe) {
                    Modifier.padding(start = TvSafeHorizontal, end = TvSafeHorizontal, bottom = TvSafeVertical)
                } else {
                    Modifier
                },
            ) {
                // Anchored banner on top (furthest from the nav thumb), once consent + SDK are
                // ready and the user isn't Pro. It stays composed everywhere and only collapses
                // (paused) on routes without a banner, so the loaded ad survives a trip to the
                // player or the Video tab instead of being re-requested on every return.
                if (adsEnabled && canRequestAds) {
                    val bannerShown = !isFullScreen && !inSettingsTab && !inFolderBrowser
                    AdBanner(
                        modifier = Modifier.padding(bottom = if (bannerShown) BANNER_NAV_GAP else 0.dp),
                        visible = bannerShown,
                    )
                }
                if (!isFullScreen) {
                    MiniPlayer(
                        onExpand = {
                            navController.navigate(audioPlayerRoute(NOW_PLAYING_ID)) {
                                launchSingleTop = true
                            }
                        },
                        // Swipe-down stops playback; a short Undo covers an accidental swipe.
                        onDismissed = { undo ->
                            snackbarScope.launch {
                                val result = snackbarHostState.showSnackbar(
                                    message = AppText.get(R.string.playback_stopped),
                                    actionLabel = AppText.get(R.string.undo),
                                    duration = SnackbarDuration.Short,
                                )
                                if (result == SnackbarResult.ActionPerformed) undo()
                            }
                        },
                    )
                    VixBottomNav(
                        currentDestination = shownDestination,
                        onNavigate = { tabRoute -> switchTab(navController, tabRoute) },
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->

        // 30dp shared-axis offset in px (needs density; computed once per recomposition).
        val slidePx = with(LocalDensity.current) { 30.dp.roundToPx() }

        // Screens draw behind the bottom chrome (translucent pill, clear margins) and reserve
        // its height inside their own scrolling content — see LocalBottomBarInset. Not on TV:
        // there a list that runs behind the bar doesn't count as "above" it, so ↑ from the bar
        // would skip the screen's content; the screens sit above the bar instead.
        val bottomChrome = padding.calculateBottomPadding()
        val isTv = LocalIsTv.current
        CompositionLocalProvider(LocalBottomBarInset provides if (isTv) 0.dp else bottomChrome) {
            NavHost(
                navController = navController,
                startDestination = SPLASH_ROUTE,
                modifier = when {
                    tvSafe -> Modifier.padding(
                        start = TvSafeHorizontal,
                        top = TvSafeVertical,
                        end = TvSafeHorizontal,
                        bottom = bottomChrome,
                    )
                    isTv -> Modifier.padding(bottom = bottomChrome)
                    else -> Modifier
                },
                // A player swap that turns the window happens without the fade: the rotation is
                // the transition, and a fading screen would be drawn turned the wrong way.
                enterTransition = {
                    if (playerOrientation.instantSwap) EnterTransition.None
                    else enterFor(classifyMotion(initialState, targetState), slidePx)
                },
                exitTransition = {
                    if (playerOrientation.instantSwap) ExitTransition.None
                    else exitFor(classifyMotion(initialState, targetState), slidePx)
                },
                popEnterTransition = {
                    if (playerOrientation.instantSwap) EnterTransition.None
                    else popEnterFor(classifyMotion(initialState, targetState), slidePx)
                },
                popExitTransition = {
                    if (playerOrientation.instantSwap) ExitTransition.None
                    else popExitFor(classifyMotion(initialState, targetState), slidePx)
                },
            ) {

                // ── Splash / Permission gate ─────────────────────────────────────
                composable(SPLASH_ROUTE) {
                    SplashScreen(
                        // Suppress the permission request + auto-navigate while an external open
                        // or a resume-nudge deep-link is in flight — the graph is about to route
                        // past splash to the player.
                        autoRequest = externalUri == null && pulsePlayUri == null && !openBriefing && !openNowPlaying,
                        onNavigateToLibrary = {
                            navController.navigate(TAB_HOME_ROUTE) {
                                popUpTo(SPLASH_ROUTE) { inclusive = true }
                            }
                        },
                    )
                }

                // ── Top-level: Video Player ──────────────────────────────────────
                composable(
                    route = PLAYER_ROUTE,
                    arguments = listOf(navArgument("uri") { type = NavType.StringType }),
                ) { entry ->
                    val encodedUri = entry.arguments?.getString("uri") ?: return@composable
                    val windowOrientation = LocalConfiguration.current.orientation

                    // Entry: when opening this player turns the window, draw nothing but black
                    // until it has turned, so the player is never shown the wrong way round.
                    val entering = remember(entry) { playerOrientation.takeEnteringOrientation() }
                    // Composed: the chrome of the screen underneath can go now (see shownEntry).
                    DisposableEffect(entry) {
                        playerOnScreen = entry.id
                        onDispose { if (playerOnScreen == entry.id) playerOnScreen = null }
                    }
                    // Asked for now that this route (black until turned) is what's on screen.
                    DisposableEffect(entry) {
                        playerOrientation.applyEntering()
                        onDispose { }
                    }
                    var turned by remember(entry) {
                        mutableStateOf(entering == null || entering == windowOrientation)
                    }
                    LaunchedEffect(windowOrientation) { if (windowOrientation == entering) turned = true }
                    LaunchedEffect(Unit) {
                        if (!turned) {
                            delay(ROTATION_FAILSAFE_MS)
                            turned = true
                        }
                    }

                    // Exit: the window turns back to the previous screen's orientation while the
                    // player is still up (drawing black), and the route is popped once it has.
                    fun popPlayer() {
                        if (navController.currentBackStackEntry?.id == entry.id) navController.popBackStack()
                    }
                    // Back to the screen under the player — or, with nothing to pop (an external
                    // open, where the player is the root), finish back to whatever opened it.
                    fun closePlayer() {
                        if (navController.previousBackStackEntry == null) {
                            (context as? Activity)?.finish()
                        } else {
                            popPlayer()
                        }
                    }
                    // Either way the window turns first, behind the black player, so what's
                    // underneath (this app's screen or another app) appears the right way up.
                    var closing by remember { mutableStateOf(false) }
                    val exitPlayer: () -> Unit = {
                        if (!closing) {
                            closing = true
                            playerOrientation.leave(::closePlayer)
                        }
                    }
                    val leaving = playerOrientation.leaving
                    LaunchedEffect(leaving, windowOrientation) {
                        if (leaving && windowOrientation == playerOrientation.leaveTarget) {
                            playerOrientation.finishLeave(::closePlayer)
                        }
                    }
                    LaunchedEffect(leaving) {
                        if (leaving) {
                            delay(ROTATION_FAILSAFE_MS)
                            playerOrientation.finishLeave(::closePlayer)
                        }
                    }
                    DisposableEffect(Unit) {
                        playerOrientation.startTracking(context)
                        onDispose {
                            playerOrientation.stopTracking()
                            playerOrientation.cancelLeave()
                        }
                    }
                    // System Back and the back gesture take the same way out. Composed before the
                    // player, so the player's own Back handlers (open panels, cards) come first.
                    BackHandler(enabled = !closing) { exitPlayer() }

                    val draw = turned && !leaving
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(AmoledBackground)
                            // Covered rather than skipped: the video is a SurfaceView, which
                            // shows through unless something opaque is drawn over it.
                            .drawWithContent {
                                drawContent()
                                if (!draw) drawRect(AmoledBackground)
                            },
                    ) {
                        PlayerScreen(
                            uri = Uri.decode(encodedUri),
                            onBack = exitPlayer,
                            // The video is a SurfaceView, which can't fade with the route: taken
                            // off as the player starts to leave, so the exit fades out a black
                            // player instead of the picture staying fully opaque and then
                            // vanishing at the end.
                            showVideo = !closing,
                            // Another player screen took over the shared player while this one sat
                            // in the background. Not a "player exit" for the interstitial.
                            onTakenOver = {
                                skipPlayerExit = true
                                if (!navController.popBackStack()) (context as? Activity)?.finish()
                            },
                            onOpenEqualizer = { navController.navigate(EQUALIZER_ROUTE) },
                        )
                    }
                }

                // ── Top-level: Shorts feed (TikTok-style vertical pager) ─────────
                composable(SHORTS_FEED_ROUTE) {
                    ShortsFeedScreen(onBack = { navController.popBackStack() })
                }

                // ── Top-level: Audio Player ──────────────────────────────────────
                composable(
                    route = AUDIO_PLAYER_ROUTE,
                    arguments = listOf(navArgument("mediaStoreId") { type = NavType.LongType }),
                ) { entry ->
                    val id = entry.arguments?.getLong("mediaStoreId") ?: return@composable
                    AudioPlayerScreen(
                        mediaStoreId = id,
                        onBack = { navController.popBackStack() },
                        onEqualizerClick = { navController.navigate(EQUALIZER_ROUTE) },
                        onLyricsSettings = { navController.navigate(LYRICS_SETTINGS_ROUTE) },
                    )
                }

                // ── Daily Briefing (full-screen; reached from Settings / notification / home card) ──
                composable(BRIEFING_ROUTE) {
                    BriefingScreen(onBack = { navController.popBackStack() })
                }
                composable(BRIEFING_SETUP_ROUTE) {
                    SetupWizardScreen(
                        onExit = { navController.popBackStack() },
                        onFinished = { navController.popBackStack() },
                    )
                }
                composable(BRIEFING_SETTINGS_ROUTE) {
                    BriefingSettingsScreen(
                        onBack = { navController.popBackStack() },
                        onSetup = { navController.navigate(BRIEFING_SETUP_ROUTE) },
                        onViewBrief = { navController.navigate(BRIEFING_ROUTE) },
                    )
                }

                // ── Tab: Home (dashboard) ────────────────────────────────────────
                navigation(startDestination = HOME_ROUTE, route = TAB_HOME_ROUTE) {

                    composable(HOME_ROUTE) {
                        DashboardScreen(
                            onVideoClick = { video ->
                                openPlayer(video.uri.toString())
                            },
                            // Tap a folder tile → its video list; "Browse all" → the Videos tab.
                            onFolderClick = { bucketId, name ->
                                navController.navigate(folderVideosRoute(bucketId, Uri.encode(name)))
                            },
                            onBrowseFolders = { switchTab(navController, TAB_VIDEO_ROUTE) },
                            onViewAll = { source -> navController.navigate(videoListRoute(source.name)) },
                            onOpenShorts = { navController.navigate(SHORTS_FEED_ROUTE) },
                            onOpenShow = { key -> navController.navigate(showRoute(Uri.encode(key))) },
                            onSearch = { navController.navigate(searchRoute()) },
                            onPlayLink = { navController.navigate(NETWORK_STREAM_ROUTE) },
                        )
                    }

                    composable(
                        route = SHOW_ROUTE,
                        arguments = listOf(navArgument("showKey") { type = NavType.StringType }),
                    ) { entry ->
                        val showKey = entry.arguments?.getString("showKey")?.let { Uri.decode(it) } ?: return@composable
                        ShowScreen(
                            showKey = showKey,
                            onPlay = { video -> openPlayer(video.uri.toString()) },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = VIDEO_LIST_ROUTE,
                        arguments = listOf(navArgument("source") { type = NavType.StringType }),
                    ) { entry ->
                        val source = entry.arguments?.getString("source")
                            ?.let { runCatching { DashboardSource.valueOf(it) }.getOrNull() }
                            ?: DashboardSource.RECENTLY_ADDED
                        VideoListScreen(
                            source = source,
                            onVideoClick = { video ->
                                openPlayer(video.uri.toString())
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = FOLDER_VIDEOS_ROUTE,
                        arguments = listOf(
                            navArgument("bucketId") { type = NavType.LongType },
                            navArgument("title") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        val bucketId = entry.arguments?.getLong("bucketId") ?: return@composable
                        val title = entry.arguments?.getString("title")?.let { Uri.decode(it) }.orEmpty()
                        VideoListScreen(
                            folderBucketId = bucketId,
                            folderTitle = title,
                            onVideoClick = { video ->
                                openPlayer(video.uri.toString())
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                // ── Tab: Video ───────────────────────────────────────────────────
                // Folder listing is the Video-tab home; Search and History are reached from it.
                navigation(startDestination = FOLDER_BROWSER_ROUTE, route = TAB_VIDEO_ROUTE) {

                    composable(
                        route = FOLDER_BROWSER_ROUTE,
                        arguments = listOf(
                            navArgument("bucketId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) {
                        FolderBrowserScreen(
                            onPlayLink = { navController.navigate(NETWORK_STREAM_ROUTE) },
                            onVideoClick = { uri ->
                                openPlayer(uri.toString())
                            },
                            onSearchClick = { navController.navigate(searchRoute()) },
                            onHistoryClick = { navController.navigate(HISTORY_ROUTE) },
                            onTrashClick = { navController.navigate(TRASH_ROUTE) },
                            onOpenBriefing = { navController.navigate(BRIEFING_ROUTE) },
                        )
                    }

                    composable(
                        route = SEARCH_ROUTE,
                        arguments = listOf(
                            navArgument("query") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) { entry ->
                        SearchScreen(
                            initialQuery = entry.arguments?.getString("query")?.let { Uri.decode(it) },
                            onVideoClick = { uri ->
                                openPlayer(uri.toString())
                            },
                            onAudioClick = { id -> navController.navigate(audioPlayerRoute(id)) },
                            onFolderClick = { bucketId, name ->
                                navController.navigate(folderVideosRoute(bucketId, Uri.encode(name)))
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(HISTORY_ROUTE) {
                        HistoryScreen(
                            onVideoClick = { uri ->
                                openPlayer(uri.toString())
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(TRASH_ROUTE) {
                        TrashScreen(onBack = { navController.popBackStack() })
                    }
                }

                // ── Tab: Audio ───────────────────────────────────────────────────
                navigation(startDestination = AUDIO_ROUTE, route = TAB_AUDIO_ROUTE) {

                    composable(AUDIO_ROUTE) {
                        AudioLibraryScreen(
                            onAudioPlayerClick = { id ->
                                navController.navigate(audioPlayerRoute(id))
                            },
                            onPlaylistsClick = { navController.navigate(PLAYLISTS_ROUTE) },
                            onOpenPlaylist = { navController.navigate(playlistDetailRoute(it)) },
                            onEqualizerClick = { navController.navigate(EQUALIZER_ROUTE) },
                        )
                    }

                    composable(PLAYLISTS_ROUTE) {
                        PlaylistsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenPlaylist = { navController.navigate(playlistDetailRoute(it)) },
                        )
                    }

                    composable(
                        route = PLAYLIST_DETAIL_ROUTE,
                        arguments = listOf(navArgument("playlistId") { type = NavType.LongType }),
                    ) { entry ->
                        val id = entry.arguments?.getLong("playlistId") ?: return@composable
                        PlaylistDetailScreen(
                            playlistId = id,
                            onBack = { navController.popBackStack() },
                            onOpenPlayer = { navController.navigate(audioPlayerRoute(NOW_PLAYING_ID)) },
                        )
                    }

                    composable(EQUALIZER_ROUTE) {
                        EqualizerScreen(onBack = { navController.popBackStack() })
                    }
                }

                // ── Tab: Network ─────────────────────────────────────────────────
                navigation(startDestination = NETWORK_ROUTE, route = TAB_NETWORK_ROUTE) {

                    composable(NETWORK_ROUTE) {
                        NetworkScreen(
                            onStreamClick = { navController.navigate(NETWORK_STREAM_ROUTE) },
                            onSmbClick = { navController.navigate(smbBrowserRoute()) },
                            onCastClick = { navController.navigate(CAST_ROUTE) },
                        )
                    }

                    composable(NETWORK_STREAM_ROUTE) {
                        NetworkStreamScreen(
                            onPlayUrl = { uri ->
                                openPlayer(uri.toString())
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = SMB_BROWSER_ROUTE,
                        arguments = listOf(
                            navArgument("path") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) { entry ->
                        SmbBrowserScreen(
                            initialPath = entry.arguments?.getString("path")?.let { Uri.decode(it) },
                            onFileClick = { uri ->
                                openPlayer(uri.toString())
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(CAST_ROUTE) {
                        CastScreen(onBack = { navController.popBackStack() })
                    }
                }

                // ── Tab: Settings ────────────────────────────────────────────────
                navigation(startDestination = SETTINGS_ROUTE, route = TAB_SETTINGS_ROUTE) {

                    composable(SETTINGS_ROUTE) {
                        SettingsScreen(onNavigate = { route -> navController.navigate(route) })
                    }

                    composable(GESTURE_REMAP_ROUTE) {
                        GestureRemapScreen(onBack = { navController.popBackStack() })
                    }

                    composable(THEME_SKINS_ROUTE) {
                        ThemeSkinsScreen(onBack = { navController.popBackStack() })
                    }

                    composable(SUBTITLE_DEFAULTS_ROUTE) {
                        SubtitleDefaultsScreen(onBack = { navController.popBackStack() })
                    }

                    composable(PLAYBACK_DEFAULTS_ROUTE) {
                        PlaybackDefaultsScreen(onBack = { navController.popBackStack() })
                    }

                    composable(LYRICS_SETTINGS_ROUTE) {
                        LyricsSettingsScreen(onBack = { navController.popBackStack() })
                    }

                    composable(PRIVATE_FOLDER_ROUTE) {
                        PrivateFolderScreen(
                            onBack = { navController.popBackStack() },
                            onPlay = { uri ->
                                openPlayer(uri)
                            },
                        )
                    }

                    composable(NOTIFICATIONS_ROUTE) {
                        NotificationsScreen(onBack = { navController.popBackStack() })
                    }

                    composable(ABOUT_PRO_ROUTE) {
                        AboutProScreen(onBack = { navController.popBackStack() })
                    }

                    composable(PRO_REWARDS_ROUTE) {
                        ProRewardsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenHistory = { navController.navigate(REWARD_HISTORY_ROUTE) },
                        )
                    }

                    composable(REWARD_HISTORY_ROUTE) {
                        RewardHistoryScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}
