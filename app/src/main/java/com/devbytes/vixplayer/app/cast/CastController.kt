package com.devbytes.vixplayer.app.cast

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.TvDevice
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.ui.common.AppText
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.CastState
import com.google.android.gms.cast.framework.SessionManagerListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Chromecast for the whole app: finds devices, connects, and plays a video on the receiver
 * (Google's Default Media Receiver, see [CastOptionsProvider]).
 *
 * The local ExoPlayer is never touched here: a cast video plays on Media3's [CastPlayer], and
 * the video player screen pauses its own player while casting and picks up again from the
 * receiver's position when the session ends ([stopped]).
 *
 * Casting needs Google Play services, so on Fire devices (no Play services) and on TVs (nothing
 * to cast to) [state] stays [State.Unavailable] and no Cast control is shown.
 *
 * Main thread only, like the Cast SDK and MediaRouter it wraps.
 */
@Singleton
class CastController @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    sealed interface State {
        /** No Play services, a TV, or the Cast SDK failed to start. */
        data object Unavailable : State
        data object NoDevices : State
        /** Devices nearby, none connected. */
        data object Ready : State
        data class Connecting(val device: String) : State
        data class Connected(val device: String) : State
    }

    data class Device(
        val id: String,
        val name: String,
        val description: String?,
        val connecting: Boolean,
        val selected: Boolean,
    )

    /** What the receiver is playing for this app. */
    data class Remote(
        val uri: String,
        val positionMs: Long,
        val durationMs: Long,
        val isPlaying: Boolean,
        val buffering: Boolean,
        val ended: Boolean,
    )

    data class Request(
        val uri: String,
        val title: String,
        val positionMs: Long,
        val play: Boolean,
        /** The type the system reports for [uri], if any. */
        val resolvedMime: String?,
        val isPrivate: Boolean,
        val videoMime: String?,
        val audioMime: String?,
    )

    sealed interface Result {
        /** Playing on the receiver; [warning] when it may not play there (see [CastCompatibility]). */
        data class Started(val warning: String?) : Result
        data class Refused(val message: String) : Result
    }

    private val _state = MutableStateFlow<State>(State.Unavailable)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _devices = MutableStateFlow<List<Device>>(emptyList())
    val devices: StateFlow<List<Device>> = _devices.asStateFlow()

    private val _remote = MutableStateFlow<Remote?>(null)
    /** The receiver's playback, while it plays something of ours; null otherwise. */
    val remote: StateFlow<Remote?> = _remote.asStateFlow()

    private val _stopped = MutableSharedFlow<Remote>(extraBufferCapacity = 1)
    /** The last known receiver playback, once its session ends — to carry on locally. */
    val stopped: SharedFlow<Remote> = _stopped.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** Messages for things that went wrong on the receiver or while connecting. */
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val server = MediaHttpServer(context)
    private var castContext: CastContext? = null
    private var castPlayer: CastPlayer? = null
    private var router: MediaRouter? = null
    private var selector: MediaRouteSelector? = null
    private var initStarted = false
    private var pollJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    /** The receiver-side player, for the controls; null until Cast is ready. */
    val player: Player? get() = castPlayer

    /** Starts the Cast SDK once, off the main thread. Call from the main thread. */
    fun init() {
        if (initStarted) return
        initStarted = true
        if (TvDevice.isTv(context)) return
        runCatching {
            CastContext.getSharedInstance(context, Executors.newSingleThreadExecutor())
                .addOnSuccessListener { runCatching { onReady(it) }.onFailure { e -> Log.w(TAG, "Cast setup failed", e) } }
                .addOnFailureListener { Log.i(TAG, "Cast unavailable: ${it.message}") }
        }.onFailure { Log.i(TAG, "Cast unavailable: ${it.message}") }
    }

    private fun onReady(ctx: CastContext) {
        castContext = ctx
        val mediaRouter = MediaRouter.getInstance(context)
        router = mediaRouter
        selector = ctx.mergedSelector
        ctx.addCastStateListener { refreshState() }
        ctx.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
        castPlayer = CastPlayer(ctx).also { p ->
            p.setSessionAvailabilityListener(object : SessionAvailabilityListener {
                override fun onCastSessionAvailable() = refreshState()
                override fun onCastSessionUnavailable() = onSessionGone()
            })
            p.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    _errors.tryEmit(AppText.get(R.string.cast_could_not_play, deviceName()))
                }
            })
        }
        selector?.let { mediaRouter.addCallback(it, routerCallback, 0) }
        refreshState()
        refreshDevices()
    }

    /** Looks for devices actively, while a device list is on screen. */
    fun startDiscovery() {
        val r = router ?: return
        val s = selector ?: return
        r.addCallback(s, routerCallback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        refreshDevices()
    }

    /** Back to the passive discovery the Cast SDK does by itself. */
    fun stopDiscovery() {
        val r = router ?: return
        val s = selector ?: return
        r.addCallback(s, routerCallback, 0)
    }

    fun connect(deviceId: String) {
        val route = router?.routes?.firstOrNull { it.id == deviceId } ?: return
        Analytics.log(context, "cast_connect")
        route.select()
    }

    /** Ends the session and stops the receiver; local playback then carries on ([stopped]). */
    fun disconnect() {
        castContext?.sessionManager?.endCurrentSession(true)
    }

    val isConnected: Boolean get() = castPlayer?.isCastSessionAvailable == true

    /** Whether the receiver is playing [uri] for us. */
    fun isCasting(uri: String): Boolean = _remote.value?.uri == uri && isConnected

    /** Plays [request] on the connected receiver. */
    fun cast(request: Request): Result {
        val p = castPlayer
        if (p == null || !p.isCastSessionAvailable) {
            return Result.Refused(AppText.get(R.string.cast_could_not_play, deviceName()))
        }
        val (url, mime, served) = when (val plan = CastMedia.plan(request.uri, request.resolvedMime, request.isPrivate)) {
            is CastPlan.Direct -> Triple(plan.url, plan.mime, false)
            is CastPlan.Served -> {
                if (!server.start()) return refuse("server", AppText.get(R.string.cast_could_not_play, deviceName()))
                server.unregisterAll()
                val served = server.register(Uri.parse(plan.uri), plan.mime)
                    ?: return refuse("no_wifi", AppText.get(R.string.cast_needs_wifi))
                Triple(served, plan.mime, true)
            }
            is CastPlan.Refused -> return when (plan.reason) {
                CastPlan.Reason.PRIVATE -> refuse("private", AppText.get(R.string.cast_private_refused))
                CastPlan.Reason.UNSUPPORTED_SCHEME -> refuse("scheme", AppText.get(R.string.cast_link_not_supported))
            }
        }
        val verdict = CastCompatibility.check(request.videoMime, request.audioMime, mime)
        if (verdict.support == CastSupport.INCOMPATIBLE) {
            return refuse("codec", verdict.reason ?: AppText.get(R.string.cast_could_not_play, deviceName()))
        }
        val item = MediaItem.Builder()
            .setUri(url)
            .setMimeType(mime)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(request.title).build())
            .build()
        p.setMediaItem(item, request.positionMs.coerceAtLeast(0L))
        p.playWhenReady = request.play
        p.prepare()
        if (served) holdLocks() else releaseLocks()
        _remote.value = Remote(request.uri, request.positionMs, 0L, request.play, true, false)
        startPolling(request.uri)
        Analytics.log(
            context, "cast_start",
            "source" to if (served) "phone" else "link",
            "warning" to (verdict.support == CastSupport.WARN),
        )
        return Result.Started(verdict.reason?.takeIf { verdict.support == CastSupport.WARN })
    }

    fun deviceName(): String =
        castContext?.sessionManager?.currentCastSession?.castDevice?.friendlyName?.takeIf { it.isNotBlank() }
            ?: AppText.get(R.string.cast_your_tv)

    private fun refuse(reason: String, message: String): Result {
        Analytics.log(context, "cast_refused", "reason" to reason)
        return Result.Refused(message)
    }

    private fun startPolling(uri: String) {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val p = castPlayer ?: break
                if (!p.isCastSessionAvailable) break
                _remote.value = Remote(
                    uri = uri,
                    positionMs = p.currentPosition.coerceAtLeast(0L),
                    durationMs = p.duration.coerceAtLeast(0L),
                    isPlaying = p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING),
                    buffering = p.playbackState == Player.STATE_BUFFERING,
                    ended = p.playbackState == Player.STATE_ENDED,
                )
                delay(POLL_MS)
            }
        }
    }

    private fun onSessionGone() {
        pollJob?.cancel()
        pollJob = null
        _remote.value?.let { _stopped.tryEmit(it) }
        _remote.value = null
        server.stop()
        releaseLocks()
        refreshState()
    }

    private fun refreshState() {
        val ctx = castContext ?: run { _state.value = State.Unavailable; return }
        _state.value = when (ctx.castState) {
            CastState.CONNECTED -> State.Connected(deviceName())
            CastState.CONNECTING -> State.Connecting(deviceName())
            CastState.NOT_CONNECTED -> State.Ready
            else -> State.NoDevices
        }
        refreshDevices()
    }

    private fun refreshDevices() {
        val r = router ?: return
        val s = selector ?: return
        _devices.value = r.routes
            .filter { !it.isDefaultOrBluetooth && it.isEnabled && it.matchesSelector(s) }
            .map {
                Device(
                    id = it.id,
                    name = it.name,
                    description = it.description?.takeIf { d -> d.isNotBlank() },
                    connecting = it.connectionState == MediaRouter.RouteInfo.CONNECTION_STATE_CONNECTING,
                    selected = it.isSelected,
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    /** The phone serves the video, so it must not sleep or drop Wi-Fi while the TV plays it. */
    @SuppressLint("WakelockTimeout")
    private fun holdLocks() {
        if (wakeLock == null) {
            wakeLock = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VixPlay:cast")
                .apply { setReferenceCounted(false); acquire() }
        }
        if (wifiLock == null) {
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION") WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = runCatching {
                (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
                    .createWifiLock(mode, "VixPlay:cast")
                    .apply { setReferenceCounted(false); acquire() }
            }.getOrNull()
        }
    }

    private fun releaseLocks() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        wifiLock?.let { if (it.isHeld) it.release() }
        wifiLock = null
    }

    private val routerCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshDevices()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshDevices()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshDevices()
        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshDevices()
        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshDevices()
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) = refreshState()
        override fun onSessionStarted(session: CastSession, sessionId: String) = refreshState()
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            refreshState()
            _errors.tryEmit(AppText.get(R.string.cast_could_not_connect))
        }
        override fun onSessionEnding(session: CastSession) = Unit
        override fun onSessionEnded(session: CastSession, error: Int) = onSessionGone()
        override fun onSessionResuming(session: CastSession, sessionId: String) = refreshState()
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = refreshState()
        override fun onSessionResumeFailed(session: CastSession, error: Int) = refreshState()
        override fun onSessionSuspended(session: CastSession, reason: Int) = refreshState()
    }

    private companion object {
        const val TAG = "CastController"
        const val POLL_MS = 500L
    }
}
