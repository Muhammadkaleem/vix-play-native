package com.devbytes.vixplayer.app.ui.dashboard

import com.devbytes.vixplayer.app.ui.common.AppText
import com.devbytes.vixplayer.app.R
import androidx.annotation.StringRes

/** A flat video list the dashboard's "View all" / Shorts entries open in the shared list screen. */
enum class DashboardSource(@StringRes private val titleRes: Int) {
    RECENTLY_ADDED(R.string.recently_added),
    FAVORITES(R.string.favorites),
    HIGH_RES(R.string.hd_4k),
    NEW_ON_DEVICE(R.string.new_on_this_device),
    ;

    val title: String get() = AppText.get(titleRes)
}
