package com.devbytes.vixplayer.app.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface AdEventsEntryPoint {
    fun adEvents(): AdEvents
}

/**
 * Anchored adaptive banner. Callers gate rendering on consent + `adsEnabled` + route, so
 * this only ever composes where a banner is allowed — never on the player surfaces.
 * [adUnitId] defaults to the app-chrome unit; pass another (e.g. the video-list unit) to
 * reuse the same widget elsewhere.
 *
 * - The banner's height is reserved from the first frame, so content never jumps when it fills.
 * - [visible] = false collapses it to zero height and pauses it (no refresh, no request) while
 *   keeping the loaded ad, so a host that hides it on some routes doesn't re-request on return.
 *   The first request waits until it is visible.
 * - [keep] = true is for a banner inside a screen's content: the loaded ad then belongs to the screen
 *   ([KeptBannerViewModel]) instead of to this place in the layout, so scrolling it away, or opening
 *   a video and coming back, shows the same ad again instead of requesting another.
 * - The ad is paused/resumed with the lifecycle and destroyed with its owner.
 */
@Composable
fun AdBanner(
    modifier: Modifier = Modifier,
    adUnitId: String = AdUnits.bannerMain,
    unitName: String = "VixPlay_Banner_Main",
    visible: Boolean = true,
    keep: Boolean = false,
) {
    val context = LocalContext.current
    // The window's width while the banner is on screen. Not while it's hidden: a landscape video turns
    // the window, and a banner of a new width means a new AdView, so every trip to the player threw
    // the loaded ad away and requested another on the way back.
    val windowWidthDp = LocalConfiguration.current.screenWidthDp
    val shownWidth = remember { ShownWidth(windowWidthDp) }
    if (visible) shownWidth.dp = windowWidthDp
    val widthDp = shownWidth.dp
    val adSize = remember(widthDp) {
        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
    }
    val events = remember {
        EntryPointAccessors.fromApplication(context.applicationContext, AdEventsEntryPoint::class.java).adEvents()
    }
    val kept = if (keep) hiltViewModel<KeptBannerViewModel>() else null
    val banner = remember(context, adUnitId, adSize) {
        kept?.banner(context, adUnitId, adSize) { BannerAd(context, adUnitId, unitName, adSize, events) }
            ?: BannerAd(context, adUnitId, unitName, adSize, events)
    }
    DisposableEffect(banner) {
        onDispose { if (keep) banner.show(false) else banner.destroy() }
    }

    // Load on first visibility; pause while hidden so a collapsed banner never refreshes.
    LaunchedEffect(banner, visible) { banner.show(visible) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, banner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> banner.view.pause()
                Lifecycle.Event.ON_RESUME -> banner.resumeIfShown()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // AndroidView builds its view once. Without the key, a banner rebuilt for a new width stayed off
    // screen: the old, destroyed one was left showing while the new one's ad loaded and was never seen.
    key(banner) {
        AndroidView(
            modifier = modifier
                .fillMaxWidth()
                .height(if (visible) adSize.height.dp else 0.dp),
            factory = {
                // A kept banner may still sit in the place it was last shown in.
                (banner.view.parent as? ViewGroup)?.removeView(banner.view)
                banner.view
            },
        )
    }
}

private class ShownWidth(var dp: Int)

/** One [AdView] with its ad. Requests on first [show]; hidden, it neither refreshes nor requests. */
internal class BannerAd(
    context: Context,
    adUnitId: String,
    unitName: String,
    size: AdSize,
    events: AdEvents,
) {
    private var requestedAt = 0L
    private var requested = false
    private var shown = false
    private var destroyed = false

    val view = AdView(context).apply {
        this.adUnitId = adUnitId
        setAdSize(size)
        adListener = object : AdListener() {
            override fun onAdLoaded() =
                events.loaded(AdFormat.BANNER, unitName, SystemClock.elapsedRealtime() - requestedAt)
            override fun onAdFailedToLoad(error: LoadAdError) =
                events.loadFailed(AdFormat.BANNER, unitName, error.code)
            override fun onAdClicked() = events.clicked(AdFormat.BANNER, unitName)
        }
        setOnPaidEventListener { v -> events.paid(AdFormat.BANNER, unitName, v, responseInfo) }
    }

    fun show(visible: Boolean) {
        if (destroyed) return
        shown = visible
        when {
            !visible -> if (requested) view.pause()
            requested -> view.resume()
            else -> {
                requested = true
                requestedAt = SystemClock.elapsedRealtime()
                view.loadAd(AdRequest.Builder().build())
            }
        }
    }

    fun resumeIfShown() {
        if (requested && shown && !destroyed) view.resume()
    }

    fun destroy() {
        destroyed = true
        view.destroy()
    }
}

/**
 * Holds one screen's in-content banner for as long as the screen is on the back stack. An AdView needs
 * its activity, which this can outlive (a language or theme change), so the banner goes when its
 * activity does and is made again for the next one.
 */
@HiltViewModel
internal class KeptBannerViewModel @Inject constructor() : ViewModel() {
    private var banner: BannerAd? = null
    private var key: List<Any>? = null
    private var stopWatching: () -> Unit = {}

    fun banner(context: Context, adUnitId: String, size: AdSize, create: () -> BannerAd): BannerAd {
        val wanted = listOf(context, adUnitId, size)
        banner?.takeIf { key == wanted }?.let { return it }
        drop()
        (context.activity() as? LifecycleOwner)?.lifecycle?.let { lifecycle ->
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_DESTROY) drop() }
            lifecycle.addObserver(observer)
            stopWatching = { lifecycle.removeObserver(observer) }
        }
        key = wanted
        return create().also { banner = it }
    }

    private fun drop() {
        stopWatching()
        stopWatching = {}
        banner?.destroy()
        banner = null
        key = null
    }

    override fun onCleared() = drop()

    private tailrec fun Context.activity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }
}
