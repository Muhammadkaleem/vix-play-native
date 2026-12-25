package com.devbytes.vixplayer.app.ui.dashboard

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import com.devbytes.vixplayer.app.ui.common.joinMeta
import com.devbytes.vixplayer.app.ui.common.DurationText
import androidx.compose.ui.res.pluralStringResource
import com.devbytes.vixplayer.app.ui.common.AppText
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import com.devbytes.vixplayer.app.analytics.Analytics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.devbytes.vixplayer.app.ui.library.VideoWithPosition
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import coil.request.videoFramePercent
import com.devbytes.vixplayer.app.ads.rememberAdsSupported
import com.devbytes.vixplayer.app.ui.common.LocalIsTv
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.data.repository.VideoFile
import com.devbytes.vixplayer.app.data.series.EpisodeParser
import com.devbytes.vixplayer.app.ui.shows.ShowPosterCard
import com.devbytes.vixplayer.app.ui.premium.PremiumCard
import com.devbytes.vixplayer.app.ui.common.AskForNotifications
import com.devbytes.vixplayer.app.ui.common.MediaKind
import com.devbytes.vixplayer.app.ui.common.VideoAccess
import com.devbytes.vixplayer.app.ui.common.rememberMediaAccessRequest
import com.devbytes.vixplayer.app.ui.premium.PremiumViewModel
import com.devbytes.vixplayer.app.ui.premium.ProDetailsSheet
import com.devbytes.vixplayer.app.ui.premium.ProSuccessSheet
import com.devbytes.vixplayer.app.ui.library.VideoHeaderTitle
import com.devbytes.vixplayer.app.ui.library.components.VideoCard
import com.devbytes.vixplayer.app.ui.library.components.formatDuration
import com.devbytes.vixplayer.app.ui.theme.BrandEnd
import com.devbytes.vixplayer.app.ui.theme.ProGold
import com.devbytes.vixplayer.app.ui.theme.BrandStart
import com.devbytes.vixplayer.app.ui.theme.Error
import com.devbytes.vixplayer.app.ui.theme.OnScrim
import com.devbytes.vixplayer.app.ui.theme.Success
import com.devbytes.vixplayer.app.ui.theme.Warning
import com.devbytes.vixplayer.app.ui.theme.ScrimStrong
import com.devbytes.vixplayer.app.ui.theme.TrackInactive
import com.devbytes.vixplayer.app.ui.common.screenInsets
import com.devbytes.vixplayer.app.ui.common.withoutBottom
import com.devbytes.vixplayer.app.ui.common.bottomOnly
import com.devbytes.vixplayer.app.ui.common.focusRow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.unit.Dp
import com.devbytes.vixplayer.app.defaultplayer.DefaultPlayerPromptDialog
import com.devbytes.vixplayer.app.defaultplayer.rememberDefaultPlayerPrompter
import com.devbytes.vixplayer.app.defaultplayer.rememberSetDefaultPlayer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onVideoClick: (VideoFile) -> Unit = {},
    onFolderClick: (bucketId: Long, name: String) -> Unit = { _, _ -> },
    onBrowseFolders: () -> Unit = {},
    onViewAll: (DashboardSource) -> Unit = {},
    onOpenShorts: () -> Unit = {},
    onOpenShow: (showKey: String) -> Unit = {},
    onSearch: () -> Unit = {},
    onPlayLink: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
    premiumViewModel: PremiumViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isProActive by premiumViewModel.isProActive.collectAsStateWithLifecycle()
    val proUntil by premiumViewModel.proUntil.collectAsStateWithLifecycle()
    val rewardedLoading by premiumViewModel.rewardedLoading.collectAsStateWithLifecycle()

    val context = LocalContext.current
    // null = no modal; "launch" = the Pro sheet that opens by itself; "success" = Pro unlocked.
    var premiumModal by remember { mutableStateOf<String?>(null) }

    // Shared rewarded-ad launch — used by the Pro card and the launch Pro sheet.
    val startWatchAd: (String) -> Unit = { entryPoint ->
        val activity = context.findActivity()
        if (activity == null) {
            android.widget.Toast.makeText(context, AppText.get(R.string.can_t_show_the_ad_right_now), android.widget.Toast.LENGTH_SHORT).show()
        } else {
            premiumViewModel.watchAdForPro(activity, entryPoint) { result ->
                when (result) {
                    PremiumViewModel.Result.Granted -> {
                        Analytics.log(context, Analytics.PRO_SUCCESS_SHOWN, "entry_point" to entryPoint)
                        premiumModal = "success"
                    }
                    PremiumViewModel.Result.Unavailable ->
                        android.widget.Toast.makeText(context, AppText.get(R.string.no_ad_available_try_again_shortly), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Re-read every time the dashboard comes to the foreground (tab re-selection, returning from
    // the player), so favourites / pins / new videos / resume positions reflect back — a plain
    // LaunchedEffect(Unit) only fires on first composition and would show stale data.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    // Counts Home coming on screen; the launch Pro sheet below is checked each time.
    var homeResumes by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
                homeResumes++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val adsSupported = rememberAdsSupported()
    // Once something has been watched, ask for notifications (media controls, reminders) — the
    // first launch no longer asks for everything up front.
    val videoAccess = state.videoAccess
    var askedNotificationsThisVisit by remember { mutableStateOf(false) }
    AskForNotifications(
        // Not right after someone has turned down video access: one question at a time.
        enabled = !state.loading && state.hasPlayed && videoAccess != VideoAccess.NONE,
        from = "home",
        onAsk = { askedNotificationsThisVisit = true },
    )
    val requestVideoAccess = rememberMediaAccessRequest(MediaKind.VIDEO, from = "home") { viewModel.refresh() }
    // Nothing to show: no access, a limited grant with none picked, or an empty phone.
    val homeEmpty = !state.loading && (state.stats?.videoCount ?: 0) == 0 && state.continueWatching.isEmpty()
    val emptyReason = when {
        !homeEmpty -> null
        videoAccess == VideoAccess.NONE -> "no_access"
        videoAccess == VideoAccess.LIMITED -> "limited"
        else -> "no_videos"
    }
    LaunchedEffect(emptyReason, homeResumes) {
        if (emptyReason != null) Analytics.log(context, Analytics.HOME_EMPTY, "reason" to emptyReason)
    }
    // The "VixPlay Pro" sheet opens by itself as Home appears at the start of a session — at most
    // once a session, and only as often as ProLaunchOffer allows. A short wait lets Home settle.
    // "Play every video in VixPlay?" shares this slot: at most one of the two per Home visit, and
    // it goes first when due (it's asked at most three times, a week apart; DefaultPlayerPrompter).
    val defaultPrompter = rememberDefaultPlayerPrompter()
    val setDefaultPlayer = rememberSetDefaultPlayer(from = "prompt")
    var showDefaultPrompt by remember { mutableStateOf(false) }
    val isTvForPrompt = LocalIsTv.current
    LaunchedEffect(homeResumes, adsSupported) {
        if (homeResumes == 0 || premiumModal != null || showDefaultPrompt) return@LaunchedEffect
        delay(LAUNCH_SHEET_DELAY_MS)
        // Not before the first video, not over the "get started" card while there are no videos
        // to show, and not over the notification question asked on this visit.
        val now = viewModel.state.value
        if (!now.hasPlayed || (now.stats?.videoCount ?: 0) == 0 || askedNotificationsThisVisit) return@LaunchedEffect
        if (premiumModal == null && defaultPrompter.shouldAsk(now.hasPlayed, isTvForPrompt)) {
            defaultPrompter.recordShown()
            showDefaultPrompt = true
            Analytics.log(context, Analytics.DEFAULT_PLAYER_PROMPT, "action" to "shown", "ask_number" to defaultPrompter.askCount)
            return@LaunchedEffect
        }
        if (!adsSupported || defaultPrompter.askedThisRun) return@LaunchedEffect
        if (premiumModal == null && premiumViewModel.shouldOfferAtLaunch()) {
            premiumModal = "launch"
            Analytics.log(context, Analytics.PRO_LAUNCH_SHEET, "action" to "shown")
        }
    }
    // On TV, coming back from the Shorts feed puts the remote back on the Shorts card. (Compose
    // brings focus back for most cards on its own, but lands on the folder card above this one.)
    val isTvHome = LocalIsTv.current
    val shortsFocus = remember { FocusRequester() }
    var returnToShorts by rememberSaveable { mutableStateOf(false) }
    // Keyed on Unit: runs as Home comes back (the flag survives in saved state), not on the click.
    LaunchedEffect(Unit) {
        if (!returnToShorts || !isTvHome) return@LaunchedEffect
        // The card may not be laid out yet as the screen comes back; try for a moment.
        repeat(10) {
            delay(50)
            if (runCatching { shortsFocus.requestFocus() }.isSuccess) {
                returnToShorts = false
                return@LaunchedEffect
            }
        }
        returnToShorts = false
    }
    if (showDefaultPrompt) {
        DefaultPlayerPromptDialog(onSetDefault = setDefaultPlayer, onClose = { showDefaultPrompt = false })
    }
    Scaffold(
        contentWindowInsets = screenInsets(),
        topBar = {
            TopAppBar(
                title = { VideoHeaderTitle() },
                actions = {
                    if (adsSupported && isProActive) ProHeaderBadge()
                    IconButton(onClick = onSearch) {
                        Icon(painterResource(R.drawable.ic_search), contentDescription = stringResource(R.string.search))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            // Bottom reserved inside the list so the feed scrolls behind the translucent nav bar.
            modifier = Modifier.fillMaxSize().padding(padding.withoutBottom()),
            contentPadding = padding.bottomOnly(extra = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1. Continue watching — swipeable carousel of up to 5 in-progress videos.
            if (state.continueWatching.isNotEmpty()) {
                item { ContinueWatchingCarousel(state.continueWatching, onResume = onVideoClick) }
            }

            // 2. From this folder — sits right under Continue Watching (no header, just the rail).
            if (state.fromThisFolder.isNotEmpty()) {
                item { FolderPillRow(state.fromThisFolder, onVideoClick) }
            }

            // 3. Pro — rewarded-ad offer (or the active-entitlement card). Pro only removes ads, so
            // the ad-free Amazon build and TVs have none.
            // 0. Nothing to show yet — say why and what to do about it.
            if (emptyReason != null) item {
                HomeGetStarted(
                    access = videoAccess,
                    onAllow = requestVideoAccess,
                    onPlayLink = onPlayLink,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            // Not before the first video: a new user's first look at Home shouldn't be an ad offer.
            if (adsSupported && (state.hasPlayed || isProActive)) item {
                // Warm a rewarded ad only once the offer is actually on screen.
                // Once per offer state per visit: counts how many Home visits actually see the card.
                LaunchedEffect(isProActive) {
                    Analytics.log(
                        context,
                        Analytics.PRO_CARD_VIEWED,
                        "state" to if (isProActive) "active" else "offer",
                    )
                }
                // Not while Home is still settling: loading an ad builds a WebView on the main thread,
                // and the banner is already doing that. Tapping sooner loads it then.
                LaunchedEffect(Unit) {
                    delay(REWARDED_PRELOAD_DELAY_MS)
                    premiumViewModel.preloadRewarded()
                }
                PremiumCard(
                    isProActive = isProActive,
                    proUntil = proUntil,
                    loading = rewardedLoading,
                    onWatchAd = { startWatchAd("home_card") },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // Your Shows — episodes grouped into shows across season folders; each card opens the
            // show at the episode you're up to.
            if (state.shows.isNotEmpty()) {
                item { SectionHeader(AppText.get(R.string.your_shows), onViewAll = null, iconRes = R.drawable.ic_playlist) }
                item {
                    // 80 % of the row on a phone — one show fills the shelf, the next peeks in —
                    // capped on tablets, where 80 % of the screen would be a giant card, and lower on
                    // a TV, whose screen is short: three shows in view rather than two.
                    val isTv = LocalIsTv.current
                    BoxWithConstraints {
                        val cardWidth = min(maxWidth * 0.8f, if (isTv) 300.dp else 440.dp)
                        androidx.compose.foundation.lazy.LazyRow(
                            modifier = Modifier.focusRow(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.shows.size, key = { state.shows[it].show.key }) { i ->
                                val entry = state.shows[i]
                                ShowPosterCard(entry, Modifier.width(cardWidth)) { onOpenShow(entry.show.key) }
                            }
                        }
                    }
                }
            }

            // 3. How much time do you have? — pick a window, see videos that finish within it.
            if (state.timeWindowPool.isNotEmpty()) {
                item { TimeWindowSection(state.timeWindowPool, onVideoClick) }
            }

            // 4. New on this device — recently added (last 7 days), top 5 + "View all".
            if (state.newOnDevice.isNotEmpty()) {
                item {
                    NewOnDeviceSection(
                        videos = state.newOnDevice,
                        onPlay = onVideoClick,
                        onFavorite = { viewModel.toggleFavorite(it.mediaStoreId) },
                        onShare = { shareVideo(context, it) },
                        onViewAll = { onViewAll(DashboardSource.NEW_ON_DEVICE) },
                    )
                }
            }

            // 6. Your folders
            if (state.folders.isNotEmpty()) {
                item { SectionHeader(AppText.get(R.string.your_folders), onViewAll = onBrowseFolders, iconRes = R.drawable.ic_folder) }
                items2(state.folders) { pf ->
                    FolderCard(
                        name = pf.folder.name,
                        count = pf.folder.videoCount,
                        sampleUri = pf.folder.sampleUri,
                        isPinned = pf.isPinned,
                        onClick = { onFolderClick(pf.folder.bucketId, pf.folder.name) },
                        onLongClick = { viewModel.togglePin(pf.folder.bucketId) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Your Shorts — sits right under Your folders. Opens the TikTok-style vertical feed.
            if (state.shortsCount > 0) {
                item { SectionHeader(AppText.get(R.string.your_shorts), onViewAll = null, iconRes = R.drawable.ic_play) }
                item {
                    ShortsCard(
                        samples = state.shortsSamples,
                        count = state.shortsCount,
                        onClick = {
                            returnToShorts = true
                            onOpenShorts()
                        },
                        modifier = Modifier.focusRequester(shortsFocus),
                    )
                }
            }

            // 4b. HD & 4K — highest-resolution videos in storage (top 5), "View all" for the rest.
            if (state.highRes.isNotEmpty()) {
                item { SectionHeader("HD & 4K", onViewAll = { onViewAll(DashboardSource.HIGH_RES) }, iconRes = R.drawable.ic_aspect) }
                item { VideoRail(state.highRes, onVideoClick) }
            }

            // 5. Favorites
            if (state.favorites.isNotEmpty()) {
                item { SectionHeader(AppText.get(R.string.favorites), onViewAll = { onViewAll(DashboardSource.FAVORITES) }, iconRes = R.drawable.ic_favorite) }
                items(state.favorites.size, key = { state.favorites[it].mediaStoreId }) { i ->
                    val video = state.favorites[i]
                    FavoriteRow(
                        video = video,
                        onClick = { onVideoClick(video) },
                        onUnfavorite = { viewModel.toggleFavorite(video.mediaStoreId) },
                    )
                }
            }

            // 7. Your library — overview stats + category breakdown (last on the dashboard).
            state.stats?.let { s ->
                if (s.videoCount > 0) {
                    item {
                        LibraryStatsCard(
                            stats = s,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        when (premiumModal) {
            "launch" -> ProDetailsSheet(
                onDismiss = {
                    premiumModal = null
                    premiumViewModel.onLaunchSheetClosed(watched = false)
                    Analytics.log(context, Analytics.PRO_LAUNCH_SHEET, "action" to "dismissed")
                },
                loading = rewardedLoading,
                onWatchAd = {
                    premiumModal = null
                    premiumViewModel.onLaunchSheetClosed(watched = true)
                    Analytics.log(context, Analytics.PRO_LAUNCH_SHEET, "action" to "watch")
                    startWatchAd("launch_sheet")
                },
            )
            "success" -> ProSuccessSheet(onDismiss = { premiumModal = null })
        }
    }
}

/** How long the Pro card is on screen before its rewarded ad is loaded. */
private const val REWARDED_PRELOAD_DELAY_MS = 4_000L

/** How long Home is on screen before the launch Pro sheet may open. */
private const val LAUNCH_SHEET_DELAY_MS = 1_200L

/** Gold "PRO" pill shown in the dashboard top bar while a Pro entitlement is active. */
@Composable
private fun ProHeaderBadge() {
    val accent = ProGold.Accent
    Row(
        modifier = Modifier
            .padding(end = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_crown_outline),
            contentDescription = stringResource(R.string.pro_active),
            tint = accent,
            modifier = Modifier.size(15.dp),
        )
        Text(
            "PRO",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.5.sp),
            fontWeight = FontWeight.Bold,
            color = accent,
        )
    }
}

/** Unwraps the hosting Activity from a Compose context (for showing a full-screen rewarded ad). */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var ctx: android.content.Context? = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** Lays [items] out two-per-row inside a LazyColumn (can't nest a LazyVerticalGrid). */
private fun <T> androidx.compose.foundation.lazy.LazyListScope.items2(
    items: List<T>,
    content: @Composable androidx.compose.foundation.layout.RowScope.(T) -> Unit,
) {
    val rows = items.chunked(2)
    items(rows.size) { r ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            rows[r].forEach { content(it) }
            if (rows[r].size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SectionHeader(title: String, onViewAll: (() -> Unit)?, iconRes: Int? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                tint = Error, // consistent with the AppText.get(R.string.new_on_this_device) / AppText.get(R.string.how_much_time) headers
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        // The title gives way (ellipsis) before "View all" does, for longer translations.
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onViewAll != null) {
            TextButton(onClick = onViewAll) { Text(stringResource(R.string.view_all), maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
private fun thumbRequest(uri: Any?) = ImageRequest.Builder(LocalContext.current)
    .data(uri)
    .decoderFactory(VideoFrameDecoder.Factory())
    .videoFramePercent(0.1)
    .build()

/**
 * Swipeable Continue Watching carousel — up to 5 in-progress videos (newest first). Each slide
 * is the cinematic card (full-bleed frame, bottom-to-top gradient, overlaid title/progress and a
 * circular Resume button); pagination dots sit inside the card at the bottom centre. Horizontal
 * swipe pages the carousel; vertical drags fall through to the dashboard's own scroll.
 */
@Composable
private fun ContinueWatchingCarousel(videos: List<VideoWithPosition>, onResume: (VideoFile) -> Unit) {
    val pager = rememberPagerState(pageCount = { videos.size })
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        HorizontalPager(state = pager, modifier = Modifier.focusRow()) { page ->
            ContinueSlide(videos[page], onResume)
        }
        if (videos.size > 1) {
            PagerDots(
                count = videos.size,
                current = pager.currentPage,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun ContinueSlide(item: VideoWithPosition, onResume: (VideoFile) -> Unit) {
    val video = item.video
    val accent = MaterialTheme.colorScheme.primary
    // A TV screen is short: at 1.9:1 the slide is taller than the space above the nav bar, which
    // also stops the remote's ↑ from reaching it. A wide banner keeps the next rows in view.
    val aspect = if (LocalIsTv.current) 3f else 1.9f
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(18.dp))
            .cardEdge(18.dp, PictureEdge)
            .clickable { onResume(video) },
    ) {
        AsyncImage(
            model = thumbRequest(video.uri),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Cinematic bottom-to-top gradient: clear at the top, darkening to near-opaque at the
        // bottom so the title/progress stay readable without a separate container.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.28f to Color.Black.copy(alpha = 0.22f),
                    0.6f to Color.Black.copy(alpha = 0.62f),
                    1.0f to Color.Black.copy(alpha = 0.94f),
                ),
            ),
        )
        // Pill label, top-left — dark backing + sparkle icon, matching the section-header style.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_sparkle),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp),
            )
            Text(
                AppText.get(R.string.continue_watching),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = OnScrim,
            )
        }
        // Bottom info (left of the play button).
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 16.dp, end = 82.dp, bottom = 30.dp),
        ) {
            // An episode reads as "Peaky Blinders · S02E05", not its release file name.
            val title = remember(video.mediaStoreId) {
                EpisodeParser.parse(video.name, video.path)?.let { "${it.showTitle} · ${it.code}" }
                    ?: video.name.substringBeforeLast('.')
            }
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = OnScrim,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            // Gradient progress bar with the remaining time to its right.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(OnScrim.copy(alpha = 0.3f)),
                ) {
                    Box(
                        Modifier.fillMaxWidth(item.progressFraction.coerceIn(0f, 1f)).height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Brush.horizontalGradient(listOf(BrandStart, BrandEnd))),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    remainingLabel(item.positionMs, video.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = OnScrim.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }
        }
        // Secondary "glass" Resume button — translucent frosted circle, not a solid accent fill.
        // Tap-only; a swipe over it pages the carousel instead.
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 26.dp)
                .size(50.dp).clip(CircleShape)
                .background(OnScrim.copy(alpha = 0.16f))
                .border(1.dp, OnScrim.copy(alpha = 0.4f), CircleShape)
                .clickable { onResume(video) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_play), AppText.get(R.string.resume), tint = OnScrim, modifier = Modifier.size(22.dp))
        }
    }
}

/** The colour of [cardEdge]: the app's card hairline (as on the mini-player and the nav pill),
 *  a touch stronger so it holds up over a thumbnail. Follows the theme: dark on Light, light on Dark. */
@Composable
private fun cardEdgeColor() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

/** The same over a picture: light in every theme, since pictures are mostly dark along the bottom. */
private val PictureEdge = OnScrim.copy(alpha = 0.18f)

/** How much stronger the bottom edge is than the outline it grows out of. */
private const val BOTTOM_EDGE_STRENGTH = 2.8f

/**
 * The edge of the dashboard's cards (Continue Watching, "From this folder", "How much time do you
 * have?", "HD & 4K", and the "Your library" card and its stat tiles): a hairline outline that
 * grows into a thick, stronger edge along the bottom, so a card reads as a solid block sitting on
 * the page. Drawn inside the card's bounds, over its content, so the card's size and
 * layout don't change; [corner] is the card's corner radius.
 */
internal fun Modifier.cardEdge(corner: Dp, color: Color, width: Dp = 1.dp, bottom: Dp = 5.dp): Modifier =
    drawWithCache {
        val w = width.toPx()
        val b = bottom.toPx()
        val r = corner.toPx()
        val outer = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r)))
        }
        val top = CornerRadius((r - w).coerceAtLeast(0f))
        val low = CornerRadius((r - b).coerceAtLeast(0f))
        val inner = Path().apply {
            addRoundRect(
                RoundRect(
                    left = w, top = w, right = size.width - w, bottom = size.height - b,
                    topLeftCornerRadius = top, topRightCornerRadius = top,
                    bottomRightCornerRadius = low, bottomLeftCornerRadius = low,
                ),
            )
        }
        val ring = Path.combine(PathOperation.Difference, outer, inner)
        // The outline's colour down to the corners, then up to full strength where the thick part is.
        val brush = Brush.verticalGradient(
            0f to color,
            1f to color.copy(alpha = (color.alpha * BOTTOM_EDGE_STRENGTH).coerceAtMost(1f)),
            startY = size.height - r - b,
            endY = size.height - b,
        )
        onDrawWithContent {
            drawContent()
            drawPath(ring, brush)
        }
    }

@Composable
private fun PagerDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val active = i == current
            val w by animateDpAsState(if (active) 16.dp else 5.dp, label = "dotWidth")
            Box(
                Modifier.width(w).height(5.dp).clip(RoundedCornerShape(3.dp))
                    .background(if (active) Color.White else Color.White.copy(alpha = 0.35f)),
            )
        }
    }
}

@Composable
private fun FolderPillRow(videos: List<VideoWithPosition>, onClick: (VideoFile) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        modifier = Modifier.focusRow(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(videos.size, key = { videos[it].video.mediaStoreId }) { i -> FolderPillCard(videos[i]) { onClick(videos[i].video) } }
    }
}

/** Horizontal "pill" card: thumbnail (with a red resume bar if in progress) + title + time. */
@Composable
private fun FolderPillCard(item: VideoWithPosition, onClick: () -> Unit) {
    val video = item.video
    val inProgress = item.progressFraction in 0.02f..0.97f
    Row(
        Modifier.width(280.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .cardEdge(16.dp, cardEdgeColor())
            .clickable(onClick = onClick)
            .padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(104.dp).height(64.dp).clip(RoundedCornerShape(12.dp))) {
            AsyncImage(
                model = thumbRequest(video.uri),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (inProgress) {
                Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(
                        Modifier.fillMaxWidth(item.progressFraction.coerceIn(0f, 1f)).height(3.dp)
                            .background(Error),
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                video.name.substringBeforeLast('.'),
                // Allow up to 2 lines; smaller type so a wrapped title still fits the card height.
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 16.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                if (inProgress) {
                    AppText.get(R.string.left, clockLabel((video.durationMs - item.positionMs).coerceAtLeast(0)))
                } else {
                    clockLabel(video.durationMs)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun VideoRail(videos: List<VideoFile>, onClick: (VideoFile) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        modifier = Modifier.focusRow(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(videos.size, key = { videos[it].mediaStoreId }) { i ->
            CinematicVideoCard(videos[i], modifier = Modifier.width(156.dp), onClick = { onClick(videos[i]) })
        }
    }
}

/**
 * Compact sibling of the Continue Watching card — same cinematic language (full-card frame +
 * bottom-to-top gradient + overlaid info, no separate metadata block), just smaller: a 4:5
 * poster so more fit per row. Used by "HD & 4K".
 */
@Composable
private fun CinematicVideoCard(video: VideoFile, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .aspectRatio(4f / 5f)
            .clip(RoundedCornerShape(13.dp))
            .cardEdge(13.dp, PictureEdge)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = thumbRequest(video.uri),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.45f to Color.Black.copy(alpha = 0.15f),
                    1.0f to Color.Black.copy(alpha = 0.88f),
                ),
            ),
        )
        // Subtle quality badge, top-right.
        qualityLabel(video.width, video.height)?.let { q ->
            Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ScrimStrong)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    q,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = OnScrim,
                )
            }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                video.name.substringBeforeLast('.'),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 15.sp),
                fontWeight = FontWeight.SemiBold,
                color = OnScrim,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${formatDuration(video.durationMs)} • ${formatSize(video.sizeBytes)}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = OnScrim.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Category colours for the library breakdown bar + legend (by size rank). */
private val categoryColors = listOf(Error, Warning, Success)

@Composable
private fun categoryColor(index: Int) =
    categoryColors.getOrNull(index) ?: MaterialTheme.colorScheme.onSurfaceVariant

/**
 * "Your library" overview: a drive header + Scan, three stat tiles (videos / size / unwatched),
 * a stacked category bar, and a 2-column legend. All values are live from MediaStore + history.
 */
@Composable
private fun LibraryStatsCard(
    stats: DashboardViewModel.LibraryStats,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .cardEdge(20.dp, cardEdgeColor())
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_folder), null, tint = Error, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.your_library), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(Modifier.weight(1f), "%,d".format(stats.videoCount), AppText.get(R.string.stat_videos))
            StatTile(Modifier.weight(1f), formatSize(stats.totalBytes), AppText.get(R.string.on_device))
            StatTile(Modifier.weight(1f), DurationText.hours(stats.unwatchedMs / 3_600_000), AppText.get(R.string.stat_unwatched))
        }
        if (stats.categories.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            val total = stats.categories.sumOf { it.count }.coerceAtLeast(1)
            Row(
                Modifier.fillMaxWidth().height(8.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                stats.categories.forEachIndexed { i, c ->
                    Box(
                        Modifier.weight(c.count.toFloat().coerceAtLeast(0.01f))
                            .fillMaxHeight().clip(RoundedCornerShape(50)).background(categoryColor(i)),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            stats.categories.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    pair.forEachIndexed { j, c ->
                        val globalIndex = stats.categories.indexOf(c)
                        LegendItem(Modifier.weight(1f), c.name, c.count, categoryColor(globalIndex))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatTile(modifier: Modifier, value: String, label: String) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .cardEdge(14.dp, cardEdgeColor())
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LegendItem(modifier: Modifier, name: String, count: Int, color: Color) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("%,d".format(count), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private data class TimeWindow(val label: String, val maxMs: Long)

private val timeWindows get() = listOf(
    TimeWindow(AppText.get(R.string.n_15_min), 15L * 60_000L),
    TimeWindow(AppText.get(R.string.n_30_min), 30L * 60_000L),
    TimeWindow(AppText.plural(R.plurals.n_hours, 1), 60L * 60_000L),
    TimeWindow(AppText.get(R.string.all_night), 8L * 3_600_000L),
)

/**
 * "How much time do you have?" — a window picker (15 min … All night) over a rail of videos
 * that finish within the chosen window. Filters the pre-loaded pool client-side, so switching
 * windows is instant (no re-query).
 */
@Composable
private fun TimeWindowSection(pool: List<VideoFile>, onClick: (VideoFile) -> Unit) {
    var selected by remember { mutableStateOf(0) }
    val filtered = remember(pool, selected) {
        pool.filter { it.durationMs in 1..timeWindows[selected].maxMs }.take(12)
    }
    Column(Modifier.padding(top = 10.dp)) {
        // Header.
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_timer),
                contentDescription = null,
                tint = Error,
                modifier = Modifier.size(22.dp),
            )
            Column {
                Text(stringResource(R.string.how_much_time_do_you_have), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    AppText.get(R.string.videos_that_finish_within_your_window),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        // Segmented window picker.
        val onSurface = MaterialTheme.colorScheme.onSurface
        Row(
            Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp))
                .background(onSurface.copy(alpha = 0.06f)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            timeWindows.forEachIndexed { i, w ->
                val active = i == selected
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                        .background(if (active) onSurface.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { selected = i }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    FitLabel(
                        w.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) onSurface else onSurface.copy(alpha = 0.55f),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (filtered.isEmpty()) {
            Text(
                AppText.get(R.string.no_videos_finish_within, timeWindows[selected].label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        } else {
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier.focusRow(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered.size) { i -> TimeCard(filtered[i], onClick = { onClick(filtered[i]) }) }
            }
        }
    }
}

/** Landscape card for the time-window rail: thumbnail + quality/duration badges, title below. */
@Composable
private fun TimeCard(video: VideoFile, onClick: () -> Unit) {
    Column(Modifier.width(236.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp))
                .cardEdge(14.dp, PictureEdge),
        ) {
            AsyncImage(
                model = thumbRequest(video.uri),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.55f to Color.Transparent, 1.0f to Color.Black.copy(alpha = 0.55f)),
                ),
            )
            qualityLabel(video.width, video.height)?.let { q ->
                BadgePill(q, Modifier.align(Alignment.TopStart).padding(8.dp))
            }
            BadgePill(clockLabel(video.durationMs), Modifier.align(Alignment.BottomEnd).padding(8.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            video.name.substringBeforeLast('.'),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            folderExtLabel(video),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BadgePill(text: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(7.dp)).background(ScrimStrong).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), fontWeight = FontWeight.SemiBold, color = OnScrim)
    }
}

/**
 * "New on this device" — a vertical list of videos added in the last 7 days, with a count pill,
 * thumbnail + duration badge, rich metadata (folder · quality · size · when), and a ⋮ menu.
 */
@Composable
private fun NewOnDeviceSection(
    videos: List<VideoFile>,
    onPlay: (VideoFile) -> Unit,
    onFavorite: (VideoFile) -> Unit,
    onShare: (VideoFile) -> Unit,
    onViewAll: () -> Unit,
) {
    Column(Modifier.padding(top = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_sparkle),
                contentDescription = null,
                tint = Error,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.new_on_this_device),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(Error.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        AppText.get(R.string.new_text, videos.size),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Error,
                        maxLines = 1,
                    )
                }
            }
            TextButton(onClick = onViewAll) { Text(stringResource(R.string.view_all), maxLines = 1, softWrap = false) }
        }
        Spacer(Modifier.height(4.dp))
        videos.take(5).forEach { v ->
            NewRow(v, onPlay, onFavorite, onShare)
            androidx.compose.material3.HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            )
        }
    }
}

@Composable
private fun NewRow(
    video: VideoFile,
    onPlay: (VideoFile) -> Unit,
    onFavorite: (VideoFile) -> Unit,
    onShare: (VideoFile) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { onPlay(video) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(96.dp).height(54.dp).clip(RoundedCornerShape(10.dp))) {
            AsyncImage(
                model = thumbRequest(video.uri),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            BadgePill(clockLabel(video.durationMs), Modifier.align(Alignment.BottomEnd).padding(4.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                video.name.substringBeforeLast('.'),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                newMeta(video),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(
                    painterResource(R.drawable.ic_more_vert),
                    contentDescription = stringResource(R.string.more),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.play)) },
                    onClick = { menu = false; onPlay(video) },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.add_to_favorites)) },
                    onClick = { menu = false; onFavorite(video) },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.share)) },
                    onClick = { menu = false; onShare(video) },
                )
            }
        }
    }
}

/** "Camera · 1080p · 412 MB · 2h" for the New-on-device rows. */
private fun newMeta(video: VideoFile): String {
    val folder = video.path.substringBeforeLast('/', "").substringAfterLast('/', "")
    return listOfNotNull(
        folder.ifBlank { null },
        qualityLabel(video.width, video.height),
        formatSize(video.sizeBytes),
        relativeAdded(video.dateAddedMs).ifBlank { null },
    ).joinMeta()
}

/** Compact "2h" / "Yesterday" / "3d" from an added-at timestamp. */
private fun relativeAdded(ms: Long): String {
    if (ms <= 0) return ""
    val diff = System.currentTimeMillis() - ms
    val min = diff / 60_000
    val h = diff / 3_600_000
    val d = diff / 86_400_000
    return when {
        d >= 2 -> DurationText.days(d)
        d >= 1 -> AppText.get(R.string.yesterday)
        h >= 1 -> DurationText.hours(h)
        min >= 1 -> DurationText.minutes(min)
        else -> AppText.get(R.string.just_now)
    }
}

/** Fires an ACTION_SEND chooser for a video's MediaStore URI. */
private fun shareVideo(context: android.content.Context, video: VideoFile) {
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "video/*"
        putExtra(android.content.Intent.EXTRA_STREAM, video.uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(android.content.Intent.createChooser(intent, AppText.get(R.string.share_video))) }
}

/** "45s" / "9m" / "1h 20m" from a duration in ms. */
private fun clockLabel(ms: Long): String {
    val totalSec = (ms / 1000).toInt()
    if (totalSec < 60) return DurationText.seconds(totalSec)
    val totalMin = totalSec / 60
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) DurationText.hoursMinutes(h, m) else DurationText.minutes(m)
}

/** "Camera · MP4" from a video's folder + extension. */
private fun folderExtLabel(video: VideoFile): String {
    val folder = video.path.substringBeforeLast('/', "").substringAfterLast('/', "")
    val ext = video.name.substringAfterLast('.', "").uppercase()
    return listOf(folder, ext).filter { it.isNotBlank() }.joinMeta()
}

/** Compact quality badge label from pixel dimensions; null below 720p / when unknown. */
private fun qualityLabel(width: Int, height: Int): String? {
    val p = minOf(width, height)
    return when {
        p >= 2160 -> "4K"
        p >= 1080 -> "1080p"
        p >= 720 -> "720p"
        else -> null
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(
    name: String,
    count: Int,
    sampleUri: Any?,
    isPinned: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AsyncImage(
                model = thumbRequest(sampleUri),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 64.dp, height = 44.dp).clip(RoundedCornerShape(6.dp)),
            )
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPinned) Text("📌 ", style = MaterialTheme.typography.bodySmall)
                    Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(pluralStringResource(R.plurals.n_videos, count, count),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FavoriteRow(video: VideoFile, onClick: () -> Unit, onUnfavorite: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .combinedClickableSafe(onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = thumbRequest(video.uri),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 72.dp, height = 44.dp).clip(RoundedCornerShape(6.dp)),
        )
        Text(video.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        IconButton(onClick = onUnfavorite) {
            Icon(painterResource(R.drawable.ic_favorite), contentDescription = stringResource(R.string.remove_from_favorites),
                tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ShortsCard(samples: List<VideoFile>, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(modifier)
            .background(Brush.linearGradient(listOf(Color(0xFF3C3658), Color(0xFF272338))))
            .combinedClickableSafe(onClick)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Overlapping "deck" of the latest 3 vertical thumbnails (first on top).
            Box(Modifier.size(width = 86.dp, height = 66.dp)) {
                samples.take(3).forEachIndexed { i, v ->
                    AsyncImage(
                        model = thumbRequest(v.uri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .zIndex((3 - i).toFloat())
                            .offset(x = (i * 22).dp)
                            .size(width = 42.dp, height = 66.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(2.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    AppText.get(R.string.your_vertical_videos),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = OnScrim,
                )
                Text(
                    pluralStringResource(R.plurals.n_videos, count, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = OnScrim.copy(alpha = 0.7f),
                )
            }
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = OnScrim.copy(alpha = 0.8f),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableSafe(onClick: () -> Unit): Modifier =
    this.combinedClickable(onClick = onClick, onLongClick = null)

/** m:ss / h:mm:ss for the resume position. */
private fun formatClock(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** "12m left" / "1h 5m left" from the current position to the end. Also used by the widget. */
internal fun remainingLabel(positionMs: Long, durationMs: Long): String {
    val rem = ((durationMs - positionMs).coerceAtLeast(0)) / 1000
    val h = rem / 3600; val m = (rem % 3600) / 60
    return when {
        h > 0 -> AppText.get(R.string.h_m_left, h, m)
        m > 0 -> AppText.get(R.string.m_left, m)
        else -> AppText.get(R.string.s_left, rem)
    }
}

/** "2.4 GB" / "856 MB" / "512 KB". */
private fun formatSize(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> "%.1f GB".format(gb)
        mb >= 1.0 -> "%.0f MB".format(mb)
        else -> "%.0f KB".format(kb)
    }
}

/**
 * One line of text that shrinks (down to 70 %) instead of wrapping when a translation is
 * longer than the segment it sits in ("Toda la noche").
 */
@Composable
private fun FitLabel(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    fontWeight: FontWeight,
    color: Color,
) {
    var scale by remember(text) { mutableFloatStateOf(1f) }
    Text(
        text,
        style = style.copy(fontSize = style.fontSize * scale),
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && scale > 0.7f) scale -= 0.06f },
    )
}
