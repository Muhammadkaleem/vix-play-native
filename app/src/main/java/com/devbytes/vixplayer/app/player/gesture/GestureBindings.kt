package com.devbytes.vixplayer.app.player.gesture

import com.devbytes.vixplayer.app.ui.common.AppText
import com.devbytes.vixplayer.app.R
import androidx.annotation.StringRes

/**
 * What a vertical drag on one half of the surface does. Seek is deliberately absent —
 * it's a horizontal gesture, and mapping a vertical drag to it would be incoherent.
 */
enum class DragAction(@StringRes private val labelRes: Int) {
    BRIGHTNESS(R.string.brightness),
    VOLUME(R.string.volume),
    NONE(R.string.none),
    ;

    val label: String get() = AppText.get(labelRes)
}

/** What a double-tap on one side does. The side already sets the direction. */
enum class TapAction(@StringRes private val labelRes: Int, val skipMs: Long) {
    SKIP_10(R.string.skip_10s, 10_000L),
    SKIP_30(R.string.skip_30s, 30_000L),
    NONE(R.string.none, 0L),
    ;

    val label: String get() = AppText.get(labelRes)
}

/**
 * User-remappable gesture assignments for the four configurable slots. The horizontal
 * scrub (seek), long-press speed-hold and pinch-zoom are fixed and not represented here.
 *
 * Defaults reproduce the app's original hardcoded behaviour, so an untouched install
 * behaves exactly as before remapping existed.
 */
data class GestureBindings(
    val leftDrag: DragAction = DragAction.BRIGHTNESS,
    val rightDrag: DragAction = DragAction.VOLUME,
    val leftTap: TapAction = TapAction.SKIP_10,
    val rightTap: TapAction = TapAction.SKIP_10,
) {
    fun dragFor(side: SeekSide): DragAction =
        if (side == SeekSide.LEFT) leftDrag else rightDrag

    fun tapFor(side: SeekSide): TapAction =
        if (side == SeekSide.LEFT) leftTap else rightTap

    companion object {
        val DEFAULT = GestureBindings()
    }
}
