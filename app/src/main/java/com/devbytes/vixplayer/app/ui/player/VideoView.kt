package com.devbytes.vixplayer.app.ui.player

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.devbytes.vixplayer.app.R

/**
 * A [PlayerView] with only the picture and the subtitles in it (`layout/video_view_content`).
 *
 * `PlayerView(context)` also builds Media3's whole control bar, even with `useController = false`
 * set straight after: views and icons VixPlay never shows, which took most of the longest pause on
 * the main thread while the player opened. The layout to use can only be given in XML.
 */
@SuppressLint("InflateParams") // The caller (AndroidView) gives it its parent and layout params.
@UnstableApi
internal fun newVideoView(context: Context): PlayerView =
    LayoutInflater.from(context).inflate(R.layout.video_view, null, false) as PlayerView
