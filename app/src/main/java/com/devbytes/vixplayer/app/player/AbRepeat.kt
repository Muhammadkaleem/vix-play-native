package com.devbytes.vixplayer.app.player

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText

/**
 * A–B repeat: loop a stretch of the video — a dance move, a line of dialogue, a sports play.
 * One control steps through it: Off → (tap) A set at the playhead → (tap) B set, looping
 * A→B → (tap) Off. A B at or before A + [MIN_AB_MS] moves A there instead, so a loop is never
 * shorter than a second.
 *
 * Pure (no Android or Media3 types), so it's unit-tested on the JVM.
 */
data class AbRepeat(val startMs: Long? = null, val endMs: Long? = null) {

    /** Both ends set: the player jumps back to A whenever it reaches B. */
    val looping: Boolean get() = startMs != null && endMs != null

    /** The state after a tap with the playhead at [positionMs]. */
    fun next(positionMs: Long): AbRepeat = when {
        startMs == null -> AbRepeat(startMs = positionMs)
        endMs == null -> if (positionMs > startMs + MIN_AB_MS) AbRepeat(startMs, positionMs) else AbRepeat(startMs = positionMs)
        else -> OFF
    }

    /** Where to seek with the playhead at [positionMs], or null to keep playing. */
    fun jumpFrom(positionMs: Long): Long? =
        if (looping && positionMs >= endMs!!) startMs else null

    /** The options tile's value: "Off", "A 1:23 · tap for B", "1:23–1:45". */
    fun label(): String = when {
        startMs == null -> AppText.get(R.string.off)
        endMs == null -> AppText.get(R.string.a_tap_for_b, formatIntroTime(startMs))
        else -> "${formatIntroTime(startMs)}–${formatIntroTime(endMs)}"
    }

    companion object {
        val OFF = AbRepeat()
        const val MIN_AB_MS = 1_000L
    }
}
