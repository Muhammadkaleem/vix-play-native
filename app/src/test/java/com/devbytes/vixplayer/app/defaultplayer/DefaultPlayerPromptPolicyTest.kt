package com.devbytes.vixplayer.app.defaultplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultPlayerPromptPolicyTest {
    private val day = 24 * 60 * 60_000L
    private val config = DefaultPlayerPromptConfig.Release
    private val base = DefaultPlayerPromptState(
        now = 100 * day,
        defaultState = DefaultPlayerState.NONE,
        isTv = false,
        hasPlayed = true,
        sessionCount = 2,
        lastAskedAt = 0,
        askCount = 0,
        askedThisRun = false,
    )

    private fun decide(s: DefaultPlayerPromptState) = DefaultPlayerPromptPolicy.decide(s, config)

    @Test fun asksAReturningUserWhoHasWatchedSomething() =
        assertEquals(DefaultPlayerDecision.Ask, decide(base))

    @Test fun asksWhenAnotherPlayerIsTheDefault() =
        assertEquals(DefaultPlayerDecision.Ask, decide(base.copy(defaultState = DefaultPlayerState.OTHER)))

    @Test fun neverOnceVixPlayIsTheDefault() =
        assertEquals(DefaultPlayerDecision.Skip("already_default"), decide(base.copy(defaultState = DefaultPlayerState.VIXPLAY)))

    @Test fun neverOnTv() = assertEquals(DefaultPlayerDecision.Skip("tv"), decide(base.copy(isTv = true)))

    @Test fun waitsForAVideo() =
        assertEquals(DefaultPlayerDecision.Skip("no_video_yet"), decide(base.copy(hasPlayed = false)))

    @Test fun notInTheFirstSession() =
        assertEquals(DefaultPlayerDecision.Skip("first_session"), decide(base.copy(sessionCount = 1)))

    @Test fun oncePerRun() =
        assertEquals(DefaultPlayerDecision.Skip("asked_this_run"), decide(base.copy(askedThisRun = true)))

    @Test fun aWeekBetweenAsks() {
        val asked = base.copy(askCount = 1, lastAskedAt = base.now - 6 * day)
        assertEquals(DefaultPlayerDecision.Skip("recently_asked"), decide(asked))
        assertEquals(DefaultPlayerDecision.Ask, decide(asked.copy(lastAskedAt = base.now - 7 * day)))
    }

    @Test fun stopsAfterThreeAsks() =
        assertEquals(DefaultPlayerDecision.Skip("max_asks"), decide(base.copy(askCount = 3, lastAskedAt = 1)))
}
