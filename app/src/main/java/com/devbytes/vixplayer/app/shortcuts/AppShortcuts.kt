package com.devbytes.vixplayer.app.shortcuts

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.devbytes.vixplayer.app.MainActivity
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import com.devbytes.vixplayer.app.widget.ContinueItem

/** Where an app shortcut or the widget asks to go. */
enum class ShortcutTarget(val action: String) {
    SEARCH("com.devbytes.vixplayer.app.action.SHORTCUT_SEARCH"),
    STREAM("com.devbytes.vixplayer.app.action.SHORTCUT_STREAM"),
    HISTORY("com.devbytes.vixplayer.app.action.SHORTCUT_HISTORY"),
    RESUME("com.devbytes.vixplayer.app.action.SHORTCUT_RESUME"),
}

/** A shortcut or widget tap: the target, the video for [ShortcutTarget.RESUME], and what was tapped. */
data class ShortcutRequest(val target: ShortcutTarget, val uri: String?, val source: String)

/**
 * App shortcuts (long-press the launcher icon). Search, Play a link and History are static
 * (`res/xml/shortcuts.xml`); "Resume <video>" is a dynamic one kept current by
 * [com.devbytes.vixplayer.app.widget.ContinueWatchingPublisher]. The widget opens videos through
 * the same [ShortcutTarget.RESUME] intent.
 */
object AppShortcuts {
    const val EXTRA_URI = "com.devbytes.vixplayer.app.extra.SHORTCUT_URI"
    const val EXTRA_SOURCE = "com.devbytes.vixplayer.app.extra.SHORTCUT_SOURCE"
    const val SOURCE_SHORTCUT = "shortcut"
    const val SOURCE_WIDGET = "widget"
    private const val RESUME_ID = "resume"

    fun fromIntent(intent: Intent?): ShortcutRequest? {
        val target = ShortcutTarget.entries.firstOrNull { it.action == intent?.action } ?: return null
        val uri = intent?.getStringExtra(EXTRA_URI)
        if (target == ShortcutTarget.RESUME && uri == null) return null
        return ShortcutRequest(target, uri, intent?.getStringExtra(EXTRA_SOURCE) ?: SOURCE_SHORTCUT)
    }

    /** Opens [uri] in the player with Home beneath it. Reused by the widget. */
    fun resumeIntent(context: Context, uri: String, source: String): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ShortcutTarget.RESUME.action)
            .putExtra(EXTRA_URI, uri)
            .putExtra(EXTRA_SOURCE, source)
            // Bring the running app forward (onNewIntent) rather than stacking a second copy.
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Shows "Resume <title>" for [item], or removes it when there's nothing to continue. */
    fun publishResume(context: Context, item: ContinueItem?) {
        if (item == null) {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(RESUME_ID))
            return
        }
        val shortcut = ShortcutInfoCompat.Builder(context, RESUME_ID)
            .setShortLabel(AppText.get(R.string.shortcut_resume_short))
            .setLongLabel(AppText.get(R.string.shortcut_resume_long, item.title))
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_resume))
            .setIntent(resumeIntent(context, item.uri, SOURCE_SHORTCUT))
            .setRank(0)
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }
}
