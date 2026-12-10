package com.devbytes.vixplayer.app.player.gesture

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The player's touch handling, driven with injected touches on a device. The clock is moved by
 * hand, so "held past the long-press time" and "second finger before it" are exact.
 *
 * Mostly about pinch-to-zoom and the long-press speed booster staying apart: a boost never
 * starts while two fingers are down, a boost that a second finger joins is cancelled (undone)
 * rather than ended, and once every finger lifts the next gesture is read afresh. The rest
 * guards the gestures around them (tap, double-tap, hold-and-slide, drags, zoomed).
 */
@RunWith(AndroidJUnit4::class)
class PlayerGesturesTest {

    @get:Rule
    val rule = createComposeRule()

    private val events = mutableListOf<GestureEvent>()
    private var longPressMs = 0L
    private var doubleTapMs = 0L

    private fun start(zoomed: Boolean = false) {
        rule.setContent {
            val config = LocalViewConfiguration.current
            longPressMs = config.longPressTimeoutMillis
            doubleTapMs = config.doubleTapTimeoutMillis
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag(SURFACE)
                    .playerGestures(enabled = true, zoomed = zoomed) { events += it },
            )
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag(SURFACE).performTouchInput(block)
    }

    private fun advance(ms: Long) = rule.mainClock.advanceTimeBy(ms)

    /** Lets any pending tap be decided (a single tap waits out the double-tap time). */
    private fun settle() = advance(doubleTapMs + 100)

    private fun holdEvents() = events.filter {
        it == GestureEvent.SpeedHoldStart || it == GestureEvent.SpeedHoldEnd ||
            it == GestureEvent.SpeedHoldCancel || it is GestureEvent.SpeedHoldChange
    }

    private fun TouchInjectionScope.left() = percentOffset(0.40f, 0.5f)
    private fun TouchInjectionScope.right() = percentOffset(0.60f, 0.5f)

    // --- Pinch vs long-press ---

    @Test
    fun pinchWithBothFingersDown_neverBoosts() {
        start()
        touch {
            down(0, left())
            down(1, right())
        }
        advance(longPressMs * 2)
        touch {
            moveBy(0, Offset(-60f, 0f))
            moveBy(1, Offset(60f, 0f))
        }
        advance(longPressMs * 2)
        touch {
            up(0)
            up(1)
        }
        settle()
        assertEquals(emptyList<GestureEvent>(), holdEvents())
        assertTrue("pinch zooms", events.any { it is GestureEvent.Zoom })
        assertFalse("a pinch is not a tap", GestureEvent.ToggleControls in events)
    }

    @Test
    fun secondFingerBeforeTheLongPressTime_isAPinchNotAHold() {
        start()
        touch { down(0, left()) }
        advance(longPressMs / 2)
        touch { down(1, right()) }
        // Both fingers rest past the long-press time: still a pinch.
        advance(longPressMs * 3)
        touch {
            moveBy(0, Offset(-60f, 0f))
            moveBy(1, Offset(60f, 0f))
            up(0)
            up(1)
        }
        settle()
        assertEquals(emptyList<GestureEvent>(), holdEvents())
        assertTrue(events.any { it is GestureEvent.Zoom })
        assertFalse(GestureEvent.ToggleControls in events)
    }

    @Test
    fun secondFingerJoiningAHold_cancelsTheBoostInsteadOfEndingIt() {
        start()
        touch { down(0, left()) }
        advance(longPressMs + 50)
        assertEquals(listOf(GestureEvent.SpeedHoldStart), holdEvents())

        touch { down(1, right()) }
        assertEquals(listOf(GestureEvent.SpeedHoldStart, GestureEvent.SpeedHoldCancel), holdEvents())

        touch {
            moveBy(0, Offset(-60f, 0f))
            moveBy(1, Offset(60f, 0f))
        }
        advance(longPressMs * 2)
        touch {
            up(1)
            up(0)
        }
        settle()
        // Cancelled once, never also ended, and the pinch still zooms.
        assertEquals(listOf(GestureEvent.SpeedHoldStart, GestureEvent.SpeedHoldCancel), holdEvents())
        assertTrue(events.any { it is GestureEvent.Zoom })
        assertFalse(GestureEvent.ToggleControls in events)
    }

    @Test
    fun fingerLeftDownAfterAPinch_neverBoosts() {
        start()
        touch {
            down(0, left())
            down(1, right())
            moveBy(1, Offset(60f, 0f))
            up(1)
        }
        // The remaining finger rests well past the long-press time.
        advance(longPressMs * 3)
        touch { up(0) }
        settle()
        assertEquals(emptyList<GestureEvent>(), holdEvents())
        assertFalse(GestureEvent.ToggleControls in events)
    }

    @Test
    fun afterThePinchIsReleased_longPressWorksAgain() {
        start()
        touch {
            down(0, left())
            down(1, right())
            moveBy(0, Offset(-60f, 0f))
            moveBy(1, Offset(60f, 0f))
            up(0)
            up(1)
        }
        settle()
        events.clear()

        touch { down(0, left()) }
        advance(longPressMs + 50)
        touch { up(0) }
        settle()
        assertEquals(listOf(GestureEvent.SpeedHoldStart, GestureEvent.SpeedHoldEnd), holdEvents())
        assertFalse(GestureEvent.ToggleControls in events)
    }

    // --- The gestures around them ---

    @Test
    fun longPress_holdsUntilReleased_slideChangesSpeed_andIsNotATap() {
        start()
        touch { down(left()) }
        advance(longPressMs + 50)
        assertEquals(listOf(GestureEvent.SpeedHoldStart), holdEvents())
        touch { moveBy(Offset(200f, 0f)) }
        touch { up() }
        settle()
        val hold = holdEvents()
        assertEquals(GestureEvent.SpeedHoldStart, hold.first())
        assertTrue(hold.any { it is GestureEvent.SpeedHoldChange && it.deltaDp > 0f })
        assertEquals(GestureEvent.SpeedHoldEnd, hold.last())
        assertFalse(GestureEvent.SpeedHoldCancel in hold)
        assertFalse(GestureEvent.ToggleControls in events)
    }

    @Test
    fun longPressWithoutMoving_isNotATap() {
        start()
        touch { down(left()) }
        advance(longPressMs + 50)
        touch { up() }
        settle()
        assertEquals(listOf(GestureEvent.SpeedHoldStart, GestureEvent.SpeedHoldEnd), holdEvents())
        assertFalse(GestureEvent.ToggleControls in events)
    }

    @Test
    fun tap_togglesTheControls() {
        start()
        touch {
            down(left())
            up()
        }
        settle()
        assertEquals(listOf(GestureEvent.ToggleControls), events)
    }

    @Test
    fun doubleTap_seeksOnItsSide() {
        start()
        touch {
            down(percentOffset(0.75f, 0.5f))
            up()
            advanceEventTime(80)
            down(percentOffset(0.75f, 0.5f))
            up()
        }
        settle()
        assertEquals(listOf(GestureEvent.DoubleTapSeek(SeekSide.RIGHT)), events)
    }

    @Test
    fun quickVerticalDrag_isAVolumeOrBrightnessDrag_notAHold() {
        start()
        touch {
            down(percentOffset(0.75f, 0.5f))
            moveBy(Offset(0f, -80f))
            moveBy(Offset(0f, -80f))
            up()
        }
        settle()
        assertTrue(events.any { it is GestureEvent.VerticalDrag && it.side == SeekSide.RIGHT })
        assertTrue(GestureEvent.DragEnd in events)
        assertEquals(emptyList<GestureEvent>(), holdEvents())
        assertFalse(GestureEvent.ToggleControls in events)
    }

    @Test
    fun zoomed_longPressDoesNothing_andIsNotATap() {
        start(zoomed = true)
        touch { down(left()) }
        advance(longPressMs + 50)
        touch { up() }
        settle()
        assertEquals(emptyList<GestureEvent>(), events)
    }

    @Test
    fun zoomed_pinchStillZooms_andOneFingerPans() {
        start(zoomed = true)
        touch {
            down(0, left())
            down(1, right())
            moveBy(1, Offset(60f, 0f))
            up(0)
            up(1)
        }
        settle()
        assertTrue(events.any { it is GestureEvent.Zoom })
        events.clear()
        touch {
            down(percentOffset(0.5f, 0.5f))
            moveBy(Offset(60f, 40f))
            moveBy(Offset(60f, 40f))
            up()
        }
        settle()
        assertTrue(events.any { it is GestureEvent.Pan })
        assertEquals(emptyList<GestureEvent>(), holdEvents())
    }

    private companion object {
        const val SURFACE = "surface"
    }
}
