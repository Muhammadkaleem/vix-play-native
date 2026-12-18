package com.devbytes.vixplayer.app.review

import org.junit.Assert.assertEquals
import org.junit.Test

/** The review-prompt rules, against the release values. */
class ReviewPromptPolicyTest {

    private val min = 60_000L
    private val day = 24 * 60 * min
    private val now = 1_000 * day
    private val cfg = ReviewPromptConfig.Release

    /** A returning user leaving the player after 5 minutes, never asked, no recent ad. */
    private val good = ReviewPromptState(
        now = now,
        watchedMs = 5 * min,
        sessionCount = 3,
        installedAt = now - 3 * day,
        lastAskedAt = 0,
        askCount = 0,
        lastFullScreenAdAt = 0,
        externalOpen = false,
    )

    private fun reason(s: ReviewPromptState) = (ReviewPromptPolicy.decide(s, cfg) as? ReviewDecision.Skip)?.reason

    @Test fun asksAReturningUserAfterAGoodWatch() =
        assertEquals(ReviewDecision.Ask, ReviewPromptPolicy.decide(good, cfg))

    @Test fun shortWatchIsNotTheMoment() =
        assertEquals("short_watch", reason(good.copy(watchedMs = 2 * min)))

    @Test fun neverInTheFirstSession() =
        assertEquals("first_session", reason(good.copy(sessionCount = 1)))

    @Test fun notOnInstallDay() =
        assertEquals("too_new", reason(good.copy(installedAt = now - 3 * 60 * min)))

    @Test fun waitsAMonthBetweenAsks() {
        assertEquals("recently_asked", reason(good.copy(lastAskedAt = now - 10 * day, askCount = 1)))
        assertEquals(ReviewDecision.Ask, ReviewPromptPolicy.decide(good.copy(lastAskedAt = now - 31 * day, askCount = 1), cfg))
    }

    @Test fun stopsAfterFiveAsks() =
        assertEquals("max_asks", reason(good.copy(lastAskedAt = now - 60 * day, askCount = 5)))

    @Test fun notRightAfterAFullScreenAd() {
        assertEquals("after_ad", reason(good.copy(lastFullScreenAdAt = now - 2 * min)))
        assertEquals(ReviewDecision.Ask, ReviewPromptPolicy.decide(good.copy(lastFullScreenAdAt = now - 30 * min), cfg))
    }

    @Test fun notWhenAnotherAppOpenedTheVideo() =
        assertEquals("external_open", reason(good.copy(externalOpen = true)))
}
