package com.devbytes.vixplayer.app.ui.player

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.hardware.SensorManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.view.OrientationEventListener
import android.view.Surface
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Longest the player waits for the window to turn before carrying on anyway. Not how the
 *  hand-over is timed (that is the configuration change itself): a safety net for a device
 *  that ignores the request in a way [PlayerOrientation.canRotate] can't see. */
const val ROTATION_FAILSAFE_MS = 1_000L

/**
 * Turns the window for the video player *before* the player is drawn, and back *before* the
 * screen under it is drawn again, so neither is ever shown in the other's orientation.
 *
 * The app's screens follow the device (no fixed orientation); the player asks for the video's
 * orientation. Before, that request came only once the decoder had reported the video's size —
 * after the player had already been drawn in the library's orientation — and the device default
 * came back only when the player was disposed, after the library had been laid out in the
 * player's orientation. Now:
 *
 * - **Entry** ([beforeEnter], then [applyEntering]): the video's shape is read from MediaStore
 *   (or the file) before navigating. When it needs the window turned, the player route swaps in
 *   without its fade ([instantSwap]), black, and asks for the orientation from its first
 *   composition — once it covers the screen underneath, which would otherwise be redrawn turned
 *   if the window turned before the navigation took effect. It draws nothing but black until
 *   the window's orientation matches.
 * - **Exit** ([leave]): the orientation the previous screen will have once the player lets go
 *   is worked out (auto-rotate on: how the phone is held; off: the user's locked rotation) and
 *   requested while the player is still on screen, drawing black; the back stack is popped once
 *   the window has turned. The system bars come back first, so the screen underneath lays out
 *   with them.
 *
 * Nothing turns on a TV, in split screen, or on a large screen with Android 16 (which ignores
 * app orientation requests there); those just navigate as before.
 */
@Stable
class PlayerOrientation(private val activity: Activity?, private val isTv: Boolean) {

    /** The next player transition (in or out) happens with a rotation, so it skips its fade. */
    var instantSwap by mutableStateOf(false)

    /** The player is on its way out, waiting for the window to turn back; it draws nothing. */
    var leaving by mutableStateOf(false)
        private set

    /** What the exit is waiting for (a Configuration.ORIENTATION_ value). */
    var leaveTarget = Configuration.ORIENTATION_UNDEFINED
        private set

    /** The orientation the player being opened needs, if that turns the window; the player
     *  route takes it to hold its drawing until the window has turned. */
    private var enteringOrientation: Int? = null

    /** The orientation request for the player being opened, made by [applyEntering]. */
    private var enteringRequest: Int? = null

    /** The previous screen's orientation when the player opened: the fallback when how the
     *  phone is held is unknown (flat on a table). */
    private var entryOrientation = Configuration.ORIENTATION_UNDEFINED
    private var heldQuadrant: Int? = null
    private var listener: OrientationEventListener? = null

    private val currentOrientation: Int
        get() = activity?.resources?.configuration?.orientation ?: Configuration.ORIENTATION_UNDEFINED

    /** Whether an orientation request will actually turn the window here. */
    fun canRotate(): Boolean {
        val a = activity ?: return false
        if (isTv) return false
        if (a.isInMultiWindowMode) return false
        // Android 16 ignores orientation requests from apps targeting it on large screens.
        if (Build.VERSION.SDK_INT >= 36 && a.resources.configuration.smallestScreenWidthDp >= 600) return false
        return true
    }

    /** Asks for [videoOrientation] (a Configuration.ORIENTATION_ value, or null when the video's
     *  shape isn't known up front) before the player route is pushed. */
    fun beforeEnter(videoOrientation: Int?) {
        entryOrientation = currentOrientation
        enteringOrientation = null
        enteringRequest = null
        if (videoOrientation == null || !canRotate()) return
        enteringRequest = when (videoOrientation) {
            Configuration.ORIENTATION_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
        if (videoOrientation != currentOrientation) {
            enteringOrientation = videoOrientation
            instantSwap = true
        }
    }

    /** The orientation the player route must wait for before drawing (null: nothing turns).
     *  Read once, when the route is first composed. */
    fun takeEnteringOrientation(): Int? = enteringOrientation.also { enteringOrientation = null }

    /** Makes the request [beforeEnter] prepared. Called from the player route's first
     *  composition, before that frame is drawn. */
    fun applyEntering() {
        enteringRequest?.let { activity?.requestedOrientation = it }
        enteringRequest = null
    }

    /**
     * Leaves the player: [pop] right away when the screen underneath keeps the current
     * orientation, otherwise after the window has turned to it (the caller watches the
     * configuration and calls [finishLeave]).
     */
    fun leave(pop: () -> Unit) {
        if (leaving) return
        val a = activity
        a?.window?.let { WindowInsetsControllerCompat(it, it.decorView).show(WindowInsetsCompat.Type.systemBars()) }
        val target = if (a != null && canRotate()) orientationAfterPlayer(a) else null
        if (target == null || target == currentOrientation) {
            pop()
            return
        }
        leaveTarget = target
        leaveDone = false
        leaving = true
        a?.requestedOrientation = when (target) {
            Configuration.ORIENTATION_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        }
    }

    /** The player route is gone (popped by [finishLeave], or another way while waiting). */
    fun cancelLeave() {
        leaving = false
        leaveDone = false
    }

    /** The window has turned back (or the failsafe ran out): pop without the fade. [leaving]
     *  stays set — the player keeps drawing black until it is gone ([cancelLeave] on dispose). */
    fun finishLeave(pop: () -> Unit) {
        if (!leaving || leaveDone) return
        leaveDone = true
        instantSwap = true
        pop()
    }
    private var leaveDone = false

    /** Follows how the phone is held while the player is open (for [leave] with auto-rotate on). */
    fun startTracking(context: Context) {
        if (listener != null) return
        heldQuadrant = null
        val l = object : OrientationEventListener(context, SensorManager.SENSOR_DELAY_NORMAL) {
            override fun onOrientationChanged(degrees: Int) {
                quadrantOf(degrees)?.let { heldQuadrant = it }
            }
        }
        if (l.canDetectOrientation()) {
            l.enable()
            listener = l
        }
    }

    fun stopTracking() {
        listener?.disable()
        listener = null
    }

    private fun orientationAfterPlayer(a: Activity): Int {
        val cr = a.contentResolver
        val autoRotate = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        val userRotation = Settings.System.getInt(cr, Settings.System.USER_ROTATION, Surface.ROTATION_0)
        return orientationAfterRelease(
            autoRotate = autoRotate,
            heldQuadrant = heldQuadrant,
            userRotation = userRotation,
            naturalPortrait = naturalIsPortrait(a),
            fallback = entryOrientation,
        )
    }

    private fun naturalIsPortrait(a: Activity): Boolean {
        val rotation = if (Build.VERSION.SDK_INT >= 30) {
            a.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            a.windowManager.defaultDisplay.rotation
        }
        val upright = rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_180
        return upright == (a.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT)
    }
}

/** Device tilt from [OrientationEventListener] (0 = upright in its natural orientation, then
 *  clockwise) as a quarter turn 0–3, or null when flat. */
internal fun quadrantOf(degrees: Int): Int? = when {
    degrees == OrientationEventListener.ORIENTATION_UNKNOWN || degrees < 0 -> null
    degrees >= 315 || degrees < 45 -> 0
    degrees < 135 -> 1
    degrees < 225 -> 2
    else -> 3
}

/**
 * The orientation (Configuration.ORIENTATION_) the app's screens will have once the player
 * stops asking for one. With auto-rotate on that is how the phone is held ([heldQuadrant]; when
 * unknown, [fallback] — the orientation the player was opened from). With it off it is the
 * user's locked rotation ([userRotation], a Surface.ROTATION_ value). Quarter turns are relative
 * to the device's natural orientation ([naturalPortrait] for phones).
 */
internal fun orientationAfterRelease(
    autoRotate: Boolean,
    heldQuadrant: Int?,
    userRotation: Int,
    naturalPortrait: Boolean,
    fallback: Int,
): Int {
    val quarterTurns = if (autoRotate) heldQuadrant ?: return fallback else userRotation
    val upright = quarterTurns % 2 == 0
    return if (upright == naturalPortrait) Configuration.ORIENTATION_PORTRAIT else Configuration.ORIENTATION_LANDSCAPE
}

/** A video's display orientation from its stored size and rotation (degrees), or null when the
 *  size isn't known or the video is square. */
internal fun orientationOfVideo(width: Int, height: Int, rotationDegrees: Int): Int? {
    if (width <= 0 || height <= 0) return null
    val turned = rotationDegrees % 180 != 0
    val w = if (turned) height else width
    val h = if (turned) width else height
    return when {
        w > h -> Configuration.ORIENTATION_LANDSCAPE
        h > w -> Configuration.ORIENTATION_PORTRAIT
        else -> null
    }
}

/**
 * The video's display orientation, read before the player opens: MediaStore's size and rotation
 * for library files (Android 10+), else the local file's own metadata. Anything else — network
 * streams, and other apps' content URIs, which may be a cloud file that would stall the open —
 * isn't probed (null): its orientation follows once the first frames are decoded, as before.
 * Blocking — call off the main thread.
 */
fun probeVideoOrientation(context: Context, uri: Uri): Int? {
    val local = uri.scheme == ContentResolver.SCHEME_FILE ||
        (uri.scheme == ContentResolver.SCHEME_CONTENT && uri.authority == MediaStore.AUTHORITY)
    if (!local) return null
    if (uri.scheme == ContentResolver.SCHEME_CONTENT && Build.VERSION.SDK_INT >= 29) {
        val fromStore = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    MediaStore.MediaColumns.WIDTH,
                    MediaStore.MediaColumns.HEIGHT,
                    MediaStore.MediaColumns.ORIENTATION,
                ),
                null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) orientationOfVideo(c.getInt(0), c.getInt(1), c.getInt(2)) else null
            }
        }.getOrNull()
        if (fromStore != null) return fromStore
    }
    return runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            orientationOfVideo(
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0,
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
            )
        } finally {
            r.release()
        }
    }.getOrNull()
}
