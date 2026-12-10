package com.devbytes.vixplayer.app.ui.player

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import android.content.res.Configuration.ORIENTATION_UNDEFINED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerOrientationTest {

    @Test
    fun videoShape_fromStoredSizeAndRotation() {
        assertEquals(ORIENTATION_LANDSCAPE, orientationOfVideo(1920, 1080, 0))
        assertEquals(ORIENTATION_PORTRAIT, orientationOfVideo(1080, 1920, 0))
        // A phone recording stored sideways with a rotation tag is shown upright.
        assertEquals(ORIENTATION_PORTRAIT, orientationOfVideo(1920, 1080, 90))
        assertEquals(ORIENTATION_PORTRAIT, orientationOfVideo(1920, 1080, 270))
        assertEquals(ORIENTATION_LANDSCAPE, orientationOfVideo(1920, 1080, 180))
        // Unknown size or square: nothing to ask for up front.
        assertNull(orientationOfVideo(0, 0, 0))
        assertNull(orientationOfVideo(1080, 1080, 0))
    }

    @Test
    fun tilt_toQuarterTurns() {
        assertNull(quadrantOf(-1)) // flat
        assertEquals(0, quadrantOf(0))
        assertEquals(0, quadrantOf(30))
        assertEquals(0, quadrantOf(340))
        assertEquals(1, quadrantOf(90))
        assertEquals(2, quadrantOf(180))
        assertEquals(3, quadrantOf(270))
    }

    @Test
    fun autoRotateOff_followsTheLockedRotation() {
        // A phone locked upright returns to portrait, however it is held.
        assertEquals(
            ORIENTATION_PORTRAIT,
            orientationAfterRelease(false, heldQuadrant = 1, userRotation = 0, naturalPortrait = true, fallback = ORIENTATION_UNDEFINED),
        )
        // Locked sideways (the rotation button) stays landscape.
        assertEquals(
            ORIENTATION_LANDSCAPE,
            orientationAfterRelease(false, heldQuadrant = 0, userRotation = 1, naturalPortrait = true, fallback = ORIENTATION_UNDEFINED),
        )
    }

    @Test
    fun autoRotateOn_followsHowThePhoneIsHeld() {
        assertEquals(
            ORIENTATION_LANDSCAPE,
            orientationAfterRelease(true, heldQuadrant = 3, userRotation = 0, naturalPortrait = true, fallback = ORIENTATION_PORTRAIT),
        )
        assertEquals(
            ORIENTATION_PORTRAIT,
            orientationAfterRelease(true, heldQuadrant = 0, userRotation = 1, naturalPortrait = true, fallback = ORIENTATION_LANDSCAPE),
        )
        // Flat on a table: back to where the player was opened from.
        assertEquals(
            ORIENTATION_PORTRAIT,
            orientationAfterRelease(true, heldQuadrant = null, userRotation = 0, naturalPortrait = true, fallback = ORIENTATION_PORTRAIT),
        )
    }

    @Test
    fun landscapeNaturalDevices_turnTheOtherWay() {
        // A tablet whose natural orientation is landscape.
        assertEquals(
            ORIENTATION_LANDSCAPE,
            orientationAfterRelease(false, heldQuadrant = null, userRotation = 0, naturalPortrait = false, fallback = ORIENTATION_UNDEFINED),
        )
        assertEquals(
            ORIENTATION_PORTRAIT,
            orientationAfterRelease(true, heldQuadrant = 1, userRotation = 0, naturalPortrait = false, fallback = ORIENTATION_UNDEFINED),
        )
    }
}
