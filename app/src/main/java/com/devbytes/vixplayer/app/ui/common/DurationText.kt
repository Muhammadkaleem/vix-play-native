package com.devbytes.vixplayer.app.ui.common

import com.devbytes.vixplayer.app.R

/**
 * Compact time units ("9m", "2h", "1h 05m", "3d", "45s"), from string resources so each
 * language uses its own abbreviations. Values are passed as text so callers can pad them.
 */
object DurationText {
    fun days(n: Any): String = AppText.get(R.string.unit_d, n.toString())
    fun hours(n: Any): String = AppText.get(R.string.unit_h, n.toString())
    fun minutes(n: Any): String = AppText.get(R.string.unit_m, n.toString())
    fun seconds(n: Any): String = AppText.get(R.string.unit_s, n.toString())
    fun hoursMinutes(h: Any, m: Any): String = AppText.get(R.string.unit_h_m, h.toString(), m.toString())
}
