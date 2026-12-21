package com.devbytes.vixplayer.app.ui.common

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.devbytes.vixplayer.app.analytics.Analytics

/** How much of the phone's video library VixPlay can see. */
enum class VideoAccess {
    /** Every video. */
    FULL,

    /** Android 14+: only the videos the user picked ("Allow limited access"). */
    LIMITED,

    /** None: not granted yet, or refused. */
    NONE,
}

enum class MediaKind { VIDEO, AUDIO }

/**
 * Media and notification permissions, asked for when they're needed rather than all at once on
 * the first launch: three system dialogs before the app had shown anything, and a dead end for
 * anyone who refused, were where most new users left (2026-12-17). Nothing here blocks the app;
 * each screen shows what it can and offers to ask.
 */
object MediaAccess {

    private const val PREFS = "vixplay_first_run"
    private const val INTRO_DONE = "intro_done"
    private const val NOTIFICATIONS_ASKED = "asked_notifications"
    private const val READ_VISUAL_SELECTED = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun video(context: Context): VideoAccess = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            when {
                granted(context, Manifest.permission.READ_MEDIA_VIDEO) -> VideoAccess.FULL
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    granted(context, READ_VISUAL_SELECTED) -> VideoAccess.LIMITED
                else -> VideoAccess.NONE
            }
        granted(context, Manifest.permission.READ_EXTERNAL_STORAGE) -> VideoAccess.FULL
        else -> VideoAccess.NONE
    }

    fun hasAudio(context: Context): Boolean =
        granted(context, permissions(MediaKind.AUDIO).first())

    /** What the system is asked for. Video asks for the "limited" grant too on 14+, so its picker offers it. */
    fun permissions(kind: MediaKind): Array<String> = when (kind) {
        MediaKind.VIDEO -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                arrayOf(Manifest.permission.READ_MEDIA_VIDEO, READ_VISUAL_SELECTED)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        MediaKind.AUDIO ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
            } else {
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
    }

    /** The first-launch "Find your videos" screen has been answered (allowed or skipped). */
    fun introDone(context: Context): Boolean = prefs(context).getBoolean(INTRO_DONE, false)

    fun markIntroDone(context: Context) = prefs(context).edit().putBoolean(INTRO_DONE, true).apply()

    private fun askedKey(kind: MediaKind) = "asked_${kind.name.lowercase()}"

    fun wasAsked(context: Context, kind: MediaKind): Boolean = prefs(context).getBoolean(askedKey(kind), false)

    fun markAsked(context: Context, kind: MediaKind) =
        prefs(context).edit().putBoolean(askedKey(kind), true).apply()

    /** Android 13+ needs a runtime grant before the media notification and reminders can show. */
    fun needsNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !granted(context, Manifest.permission.POST_NOTIFICATIONS)

    fun notificationsAsked(context: Context): Boolean = prefs(context).getBoolean(NOTIFICATIONS_ASKED, false)

    fun markNotificationsAsked(context: Context) =
        prefs(context).edit().putBoolean(NOTIFICATIONS_ASKED, true).apply()

    /** Analytics value for a video grant. */
    fun label(access: VideoAccess): String = when (access) {
        VideoAccess.FULL -> "granted"
        VideoAccess.LIMITED -> "limited"
        VideoAccess.NONE -> "denied"
    }

    /**
     * Whether asking for [kind] now would open VixPlay's page in system settings rather than a
     * system dialog: Android stops showing its dialog after a refusal (twice, or "Don't ask again").
     * A limited video grant can always reopen the picker.
     */
    fun requestOpensSettings(context: Context, kind: MediaKind): Boolean {
        val permission = permissions(kind).first()
        if (granted(context, permission)) return false
        if (!wasAsked(context, kind)) return false
        if (kind == MediaKind.VIDEO && video(context) == VideoAccess.LIMITED) return false
        return activityOf(context)?.shouldShowRequestPermissionRationale(permission) == false
    }

    internal fun openAppSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    internal fun activityOf(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}

/** The current video access, read again whenever the screen comes back (e.g. from system settings). */
@Composable
fun rememberVideoAccess(): VideoAccess {
    val context = LocalContext.current
    var access by remember { mutableStateOf(MediaAccess.video(context)) }
    OnResume { access = MediaAccess.video(context) }
    return access
}

/**
 * Whether asking for [kind] would now open system settings instead of a dialog (see
 * [MediaAccess.requestOpensSettings]), read again when the screen comes back and whenever [key]
 * changes (pass the current access, so a refusal shows up at once).
 */
@Composable
fun rememberRequestOpensSettings(kind: MediaKind, key: Any?): Boolean {
    val context = LocalContext.current
    var opens by remember(key) { mutableStateOf(MediaAccess.requestOpensSettings(context, kind)) }
    OnResume { opens = MediaAccess.requestOpensSettings(context, kind) }
    return opens
}

/** Whether music can be read, read again whenever the screen comes back. */
@Composable
fun rememberAudioAccess(): Boolean {
    val context = LocalContext.current
    var access by remember { mutableStateOf(MediaAccess.hasAudio(context)) }
    OnResume { access = MediaAccess.hasAudio(context) }
    return access
}

@Composable
private fun OnResume(action: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(action)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) current()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

/**
 * Returns a function that asks for [kind] access. Once the system won't show its dialog any more
 * (refused twice, or "Don't ask again"), it opens VixPlay's page in system settings instead, so the
 * button never silently does nothing. [onResult] runs after the dialog closes.
 */
@Composable
fun rememberMediaAccessRequest(kind: MediaKind, from: String, onResult: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val result = when (kind) {
            MediaKind.VIDEO -> MediaAccess.label(MediaAccess.video(context))
            MediaKind.AUDIO -> if (MediaAccess.hasAudio(context)) "granted" else "denied"
        }
        Analytics.log(
            context,
            Analytics.MEDIA_ACCESS_RESULT,
            "type" to kind.name.lowercase(),
            "result" to result,
            "from" to from,
        )
        latest()
    }
    return {
        val blocked = MediaAccess.requestOpensSettings(context, kind)
        MediaAccess.markAsked(context, kind)
        if (blocked) {
            Analytics.log(
                context,
                Analytics.MEDIA_ACCESS_RESULT,
                "type" to kind.name.lowercase(),
                "result" to "settings",
                "from" to from,
            )
            MediaAccess.openAppSettings(context)
        } else {
            launcher.launch(MediaAccess.permissions(kind))
        }
    }
}

/**
 * Asks once for notifications (Android 13+) when [enabled] turns true: after the first video, when
 * music starts, or when background playback is switched on ([always] = asked whenever it's off,
 * since the user just chose something that needs it; [key] changes to ask again). [onAsk] runs
 * as the dialog opens.
 */
@Composable
fun AskForNotifications(
    enabled: Boolean,
    from: String,
    always: Boolean = false,
    key: Any? = null,
    onAsk: () -> Unit = {},
) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Analytics.log(
            context,
            Analytics.NOTIFICATION_PERMISSION,
            "result" to if (granted) "granted" else "denied",
            "from" to from,
        )
    }
    LaunchedEffect(enabled, key) {
        if (!enabled || !MediaAccess.needsNotificationPermission(context)) return@LaunchedEffect
        if (!always && MediaAccess.notificationsAsked(context)) return@LaunchedEffect
        MediaAccess.markNotificationsAsked(context)
        onAsk()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
