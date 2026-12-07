package com.devbytes.vixplayer.app.player.gesture

import kotlin.math.abs

// Long-press speed booster (as in MX Player): hold the video to play faster, slide left or
// right to pick another speed while holding, let go to return to the normal speed. Nothing
// here is saved; the persisted speed is the Speed menu's job. Pure Kotlin, so it's JVM-tested.

/** The speeds a hold can pick, slowest to fastest. */
val BOOST_SPEEDS: List<Float> = listOf(1.5f, 2f, 2.5f, 3f, 4f)

/** Where a hold starts, unless the normal speed is already that fast. */
const val BOOST_DEFAULT_SPEED = 2f

/** Finger travel, in dp, between two neighbouring speeds. */
const val BOOST_STEP_DP = 40f

/** With no swiping and no change of speed for this long, the indicator shrinks to a chip. */
const val BOOST_MINIMIZE_AFTER_MS = 2_000L

/**
 * How far past a speed (in steps) the finger must go to select the next one. Above 0.5, so a
 * finger resting on the boundary between two speeds doesn't make the selection flicker.
 */
private const val SWITCH_AT = 0.6f

/** Net travel, in steps, that counts as swiping (and so re-expands the indicator). */
private const val SWIPE_AT = 0.25f

/**
 * The speed a hold starts at: 2×, or the first one faster than [normalSpeed] when the user
 * already watches at 2× or more (a boost should never slow playback down).
 */
fun boostStartIndex(normalSpeed: Float, speeds: List<Float> = BOOST_SPEEDS): Int {
    val default = speeds.indexOf(BOOST_DEFAULT_SPEED).coerceAtLeast(0)
    if (speeds[default] > normalSpeed) return default
    val faster = speeds.indexOfFirst { it > normalSpeed }
    return if (faster >= 0) faster else speeds.lastIndex
}

enum class BoostMove {
    /** Too small to count (a resting finger's tremor). */
    NONE,

    /** The finger is swiping, but the selected speed stayed the same. */
    MOVED,

    /** A different speed is selected. */
    CHANGED,
}

/**
 * Turns horizontal finger travel during a hold into a selected speed. The position is
 * clamped at both ends, so pushing past 4× and coming back responds at once instead of first
 * unwinding the overshoot.
 */
class SpeedBoostSelector(startIndex: Int, private val speeds: List<Float> = BOOST_SPEEDS) {
    var index: Int = startIndex.coerceIn(0, speeds.lastIndex)
        private set
    val speed: Float get() = speeds[index]

    /** Selection position in steps (clamped). */
    private var position = index.toFloat()

    /** Unclamped finger position in steps, and where it was at the last reported swipe. */
    private var finger = 0f
    private var swipeAnchor = 0f

    /** Applies [deltaDp] of horizontal travel (+right = faster). */
    fun move(deltaDp: Float): BoostMove {
        if (deltaDp == 0f) return BoostMove.NONE
        val steps = deltaDp / BOOST_STEP_DP
        position = (position + steps).coerceIn(0f, speeds.lastIndex.toFloat())
        finger += steps
        val before = index
        while (index < speeds.lastIndex && position >= index + SWITCH_AT) index++
        while (index > 0 && position <= index - SWITCH_AT) index--
        // Net travel rather than total, so a resting finger's tremor never adds up to a swipe.
        val swiped = abs(finger - swipeAnchor) >= SWIPE_AT
        if (swiped || index != before) swipeAnchor = finger
        return when {
            index != before -> BoostMove.CHANGED
            swiped -> BoostMove.MOVED
            else -> BoostMove.NONE
        }
    }
}
