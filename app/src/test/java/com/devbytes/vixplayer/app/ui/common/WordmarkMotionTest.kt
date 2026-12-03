package com.devbytes.vixplayer.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The wave that runs along the VixPlay header. */
class WordmarkMotionTest {

    @Test fun eachLetterRisesAndSettlesInTurn() {
        val crest = WordmarkMotion.RISE_MS / 2
        assertEquals(1f, WordmarkMotion.lift(crest, 0), 0.001f)
        // The next letter is one stagger behind.
        assertEquals(1f, WordmarkMotion.lift(crest + WordmarkMotion.STAGGER_MS, 1), 0.001f)
        assertTrue(WordmarkMotion.lift(crest, 1) < 1f)
        assertEquals(0f, WordmarkMotion.lift(0f, 3), 0f)
    }

    @Test fun theWordRestsForMostOfTheCycle() {
        val lastLetterDone = WordmarkMotion.RISE_MS + 6 * WordmarkMotion.STAGGER_MS
        assertTrue(lastLetterDone < WordmarkMotion.CYCLE_MS / 4)
        for (i in 0..6) assertEquals(0f, WordmarkMotion.lift(lastLetterDone, i), 0f)
        for (i in 0..6) assertEquals(0f, WordmarkMotion.lift(WordmarkMotion.CYCLE_MS - 1f, i), 0f)
    }
}
