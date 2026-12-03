package com.devbytes.vixplayer.app.ui.player.components

import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which screen orientation the player asks for. */
class OrientationModeTest {

    @Test fun autoFollowsTheVideosShape() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, OrientationMode.AUTO.requestFor(1920, 1080))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, OrientationMode.AUTO.requestFor(1080, 1920))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, OrientationMode.AUTO.requestFor(1080, 1080))
    }

    // Between episodes the size is 0×0 for a moment; asking for the device default then turned a
    // phone with auto-rotate off to portrait and back.
    @Test fun autoLeavesTheScreenAloneWhileTheSizeIsUnknown() {
        assertNull(OrientationMode.AUTO.requestFor(0, 0))
        assertNull(OrientationMode.AUTO.requestFor(1920, 0))
    }

    @Test fun manualModesPinTheScreenWhateverTheSize() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, OrientationMode.LANDSCAPE.requestFor(0, 0))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, OrientationMode.LANDSCAPE.requestFor(1080, 1920))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, OrientationMode.PORTRAIT.requestFor(1920, 1080))
    }
}
