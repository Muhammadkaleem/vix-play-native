package com.devbytes.vixplayer.app.analytics

import android.content.Context

/**
 * `video_start` and `video_complete`: how many people actually watch something, and where the
 * video came from. Only the kind of source is sent, never a file's name or address.
 */
object PlaybackAnalytics {

    /** The file the latest "Open with" or share from another app handed to VixPlay. */
    @Volatile private var openedFromAnotherApp: String? = null

    /** Called by the nav graph when it routes a video another app opened into the player. */
    fun markOpenedFromAnotherApp(uri: String) {
        openedFromAnotherApp = uri
    }

    /** The first time a file plays. [upNext]: it followed another video (Up Next, next episode). */
    fun videoStarted(context: Context, uri: String, upNext: Boolean) = Analytics.log(
        context,
        Analytics.VIDEO_START,
        "source" to sourceOf(uri),
        "up_next" to upNext,
    )

    /** A video watched to the end ([via] = "end") or left at its credits for the next episode ("credits"). */
    fun videoCompleted(context: Context, uri: String, via: String) = Analytics.log(
        context,
        Analytics.VIDEO_COMPLETE,
        "source" to sourceOf(uri),
        "via" to via,
    )

    private fun sourceOf(uri: String) = playSource(uri, fromAnotherApp = uri == openedFromAnotherApp)
}

/** Where a video came from, as sent with the playback events. */
internal fun playSource(uri: String, fromAnotherApp: Boolean): String = when {
    fromAnotherApp -> "other_app"
    else -> when (uri.substringBefore(':', "").lowercase()) {
        "http", "https", "rtsp", "rtmp" -> "stream"
        "smb", "ftp" -> "network_share"
        else -> "library"
    }
}
