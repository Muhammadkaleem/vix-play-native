package com.devbytes.vixplayer.app.player

import com.devbytes.vixplayer.app.testing.EnglishStrings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AbRepeatTest {
    init {
        EnglishStrings.install()
    }


    @Test fun threeTapsSetAThenBThenTurnItOff() {
        val a = AbRepeat.OFF.next(61_000)
        assertEquals(AbRepeat(startMs = 61_000), a)
        assertFalse(a.looping)
        val ab = a.next(75_500)
        assertTrue(ab.looping)
        assertEquals("1:01–1:15", ab.label())
        assertEquals(AbRepeat.OFF, ab.next(80_000))
    }

    @Test fun aBTooCloseToAMovesAInstead() {
        assertEquals(AbRepeat(startMs = 60_500), AbRepeat(startMs = 60_000).next(60_500))
        assertEquals(AbRepeat(startMs = 50_000), AbRepeat(startMs = 60_000).next(50_000))
    }

    @Test fun itJumpsBackOnlyAtOrPastB() {
        val ab = AbRepeat(10_000, 20_000)
        assertNull(ab.jumpFrom(19_900))
        assertEquals(10_000L, ab.jumpFrom(20_000))
        assertEquals(10_000L, ab.jumpFrom(25_000))
        assertNull(AbRepeat(startMs = 10_000).jumpFrom(99_000))
    }

    @Test fun labels() {
        assertEquals("Off", AbRepeat.OFF.label())
        assertEquals("A 0:42 · tap for B", AbRepeat(startMs = 42_000).label())
    }
}
