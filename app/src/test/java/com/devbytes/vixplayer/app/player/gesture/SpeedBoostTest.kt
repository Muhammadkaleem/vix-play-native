package com.devbytes.vixplayer.app.player.gesture

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedBoostTest {

    private val step = BOOST_STEP_DP

    @Test
    fun startsAtTwoTimesUnlessAlreadyThatFast() {
        assertEquals(2f, BOOST_SPEEDS[boostStartIndex(1f)])
        assertEquals(2f, BOOST_SPEEDS[boostStartIndex(0.5f)])
        assertEquals(2f, BOOST_SPEEDS[boostStartIndex(1.5f)])
        assertEquals(2.5f, BOOST_SPEEDS[boostStartIndex(2f)])
        assertEquals(4f, BOOST_SPEEDS[boostStartIndex(3f)])
        // Nothing faster than 4×: stay on the fastest.
        assertEquals(4f, BOOST_SPEEDS[boostStartIndex(4f)])
    }

    @Test
    fun aStepOfTravelSelectsTheNextSpeed() {
        val s = SpeedBoostSelector(boostStartIndex(1f))
        assertEquals(BoostMove.CHANGED, s.move(step))
        assertEquals(2.5f, s.speed)
        assertEquals(BoostMove.CHANGED, s.move(-2 * step))
        assertEquals(1.5f, s.speed)
    }

    @Test
    fun smallMovesKeepTheSpeed() {
        val s = SpeedBoostSelector(boostStartIndex(1f))
        // Half a step either way is not enough.
        s.move(step * 0.5f)
        assertEquals(2f, s.speed)
        s.move(-step)
        assertEquals(2f, s.speed)
    }

    @Test
    fun theBoundaryDoesNotFlicker() {
        val s = SpeedBoostSelector(boostStartIndex(1f))
        s.move(step * 0.65f) // just past the switch point → 2.5×
        assertEquals(2.5f, s.speed)
        // Wobbling back across the midpoint keeps 2.5×.
        s.move(-step * 0.15f)
        assertEquals(2.5f, s.speed)
        s.move(step * 0.1f)
        assertEquals(2.5f, s.speed)
    }

    @Test
    fun overshootDoesNotBuildUp() {
        val s = SpeedBoostSelector(boostStartIndex(1f))
        s.move(step * 20) // far past 4×
        assertEquals(4f, s.speed)
        // One step back is enough to leave 4×.
        assertEquals(BoostMove.CHANGED, s.move(-step))
        assertEquals(3f, s.speed)
        s.move(-step * 20)
        assertEquals(1.5f, s.speed)
        assertEquals(BoostMove.CHANGED, s.move(step))
        assertEquals(2f, s.speed)
    }

    @Test
    fun tremorIsNotASwipeButRealTravelIs() {
        val s = SpeedBoostSelector(boostStartIndex(1f))
        // A resting finger: hundreds of tiny back-and-forth moves.
        repeat(300) { i ->
            assertEquals(BoostMove.NONE, s.move(if (i % 2 == 0) 1.5f else -1.5f))
        }
        // A quarter of a step in one direction is a swipe, without changing the speed.
        assertEquals(BoostMove.NONE, s.move(step * 0.2f))
        assertEquals(BoostMove.MOVED, s.move(step * 0.1f))
        assertEquals(2f, s.speed)
    }

    @Test
    fun pushingAgainstTheEndStillCountsAsSwiping() {
        val s = SpeedBoostSelector(BOOST_SPEEDS.lastIndex)
        assertEquals(BoostMove.MOVED, s.move(step * 0.3f))
        assertEquals(4f, s.speed)
    }
}
