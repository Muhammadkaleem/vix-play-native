package com.devbytes.vixplayer.app.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepFadeTest {
    @Test
    fun `full volume until the last ten seconds, then down to silence`() {
        assertEquals(1f, sleepFadeVolume(15 * 60_000L), 0f)
        assertEquals(1f, sleepFadeVolume(SLEEP_FADE_MS), 0f)
        assertEquals(0.5f, sleepFadeVolume(SLEEP_FADE_MS / 2), 0.001f)
        assertEquals(0.1f, sleepFadeVolume(1_000L), 0.001f)
        assertEquals(0f, sleepFadeVolume(0L), 0f)
        assertEquals(0f, sleepFadeVolume(-500L), 0f)
    }
}
