package com.devbytes.vixplayer.app.defaultplayer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.analytics.Analytics
import java.io.File

/** Which app opens a video another app hands over (WhatsApp, Files, a browser). */
enum class DefaultPlayerState {
    /** VixPlay, without asking. */
    VIXPLAY,

    /** Another player, without asking. */
    OTHER,

    /** No default: Android shows its "Open with" chooser. */
    NONE,
}

/**
 * Android has no "default video player" role to request. A player becomes the default when the
 * user picks it in Android's own chooser and taps "Always", which it remembers per file type.
 * So [request] opens that chooser on a tiny clip VixPlay ships ([R.raw.default_player_probe]),
 * marked with [EXTRA_PROBE]: if VixPlay is picked, [MainActivity] sees the mark and says it's
 * set instead of playing the clip. If another player is already the default, Android opens it
 * without a chooser, so [request] isn't used then: the user clears that app's default first.
 *
 * Checked against `video/mp4` over `content://`, the way most apps hand over videos. Other types
 * (MKV, …) are remembered separately by Android, the first time they're opened with "Always".
 */
object DefaultPlayer {
    /** Set on the chooser's intent; reaches MainActivity when VixPlay is picked. */
    const val EXTRA_PROBE = "com.devbytes.vixplayer.app.DEFAULT_PLAYER_PROBE"
    const val EXTRA_FROM = "com.devbytes.vixplayer.app.DEFAULT_PLAYER_FROM"

    private const val MIME = "video/mp4"
    private const val PROBE_DIR = "default_probe"
    private const val PROBE_NAME = "vixplay.mp4"

    /** Chooser activities: no default is set when these resolve. */
    private val RESOLVERS = setOf("android", "com.android.intentresolver", "com.google.android.intentresolver")

    private fun authority(context: Context) = "${context.packageName}.files"

    private fun probeUri(context: Context): Uri? = runCatching {
        val dir = File(context.cacheDir, PROBE_DIR).apply { mkdirs() }
        val file = File(dir, PROBE_NAME)
        if (!file.exists() || file.length() == 0L) {
            context.resources.openRawResource(R.raw.default_player_probe).use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
        }
        FileProvider.getUriForFile(context, authority(context), file)
    }.getOrNull()

    private fun probeIntent(context: Context, uri: Uri?): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri ?: Uri.parse("content://${authority(context)}/probe/$PROBE_NAME"), MIME)
            .addCategory(Intent.CATEGORY_DEFAULT)

    /** The app Android would open a handed-over MP4 with, or null when it would ask. */
    private fun defaultPackage(context: Context): String? {
        val info = runCatching {
            context.packageManager.resolveActivity(probeIntent(context, null), PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull() ?: return null
        val pkg = info.activityInfo?.packageName ?: return null
        val name = info.activityInfo?.name.orEmpty()
        return if (pkg in RESOLVERS || name.endsWith("ResolverActivity") || name.endsWith("ChooserActivity")) null else pkg
    }

    fun state(context: Context): DefaultPlayerState = when (defaultPackage(context)) {
        null -> DefaultPlayerState.NONE
        context.packageName -> DefaultPlayerState.VIXPLAY
        else -> DefaultPlayerState.OTHER
    }

    /** The current default player's name, when it's another app. */
    fun otherAppLabel(context: Context): String? {
        val pkg = defaultPackage(context)?.takeIf { it != context.packageName } ?: return null
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrNull()
    }

    /** Opens Android's chooser so the user can pick VixPlay and "Always". False if it couldn't. */
    fun openChooser(context: Context, from: String): Boolean {
        val uri = probeUri(context) ?: return false
        val intent = probeIntent(context, uri)
            .putExtra(EXTRA_PROBE, true)
            .putExtra(EXTRA_FROM, from)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /** The current default player's App info page, where its default can be cleared. */
    fun openOtherAppSettings(context: Context) {
        val pkg = defaultPackage(context)?.takeIf { it != context.packageName } ?: return
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun isProbe(intent: Intent?): Boolean = intent?.getBooleanExtra(EXTRA_PROBE, false) == true

    /**
     * VixPlay was picked in the chooser. With "Always" it's now the default; with "Just once" it
     * isn't, so say how to finish. The outcome event is logged when the asking screen resumes.
     */
    fun onProbeReceived(context: Context) {
        val message = if (state(context) == DefaultPlayerState.VIXPLAY) {
            R.string.default_player_is_set
        } else {
            R.string.default_player_tap_always
        }
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
    }

    /** Analytics user property `default_player`: yes / no. Set at launch and after a change. */
    fun reportState(context: Context) {
        Analytics.setUserProperty(
            context,
            "default_player",
            if (state(context) == DefaultPlayerState.VIXPLAY) "yes" else "no",
        )
    }
}
