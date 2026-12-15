package com.devbytes.vixplayer.app.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

/**
 * While composed (and [enabled]), keeps the window out of screenshots, screen recordings and the
 * recent-apps preview (`FLAG_SECURE`). Used by the private folder and by the player while it
 * plays a private file.
 *
 * Counted per window: during a screen change the next screen's effect runs before the previous
 * one's dispose, so a plain add/clear pair would drop the flag the new screen just asked for.
 */
@Composable
fun SecureWindow(enabled: Boolean = true) {
    val activity = LocalContext.current.findHostActivity() ?: return
    DisposableEffect(activity, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val window = activity.window
        SecureWindowCount.acquire(window)
        onDispose { SecureWindowCount.release(window) }
    }
}

private object SecureWindowCount {
    private val holders = WeakHashMap<Window, Int>()

    fun acquire(window: Window) {
        val count = (holders[window] ?: 0) + 1
        holders[window] = count
        if (count == 1) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun release(window: Window) {
        val count = (holders[window] ?: 0) - 1
        if (count <= 0) {
            holders.remove(window)
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            holders[window] = count
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
