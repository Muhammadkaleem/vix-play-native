package com.devbytes.vixplayer.app.review

import com.devbytes.vixplayer.app.BuildConfig

/** When the Google Play review card may be asked for. */
data class ReviewPromptConfig(
    /** Real watching in the player visit that just ended. */
    val minWatchMs: Long,
    /** Not in the first session: someone who comes back has formed an opinion. */
    val minSessions: Int,
    /** Time since install. */
    val minInstallAgeMs: Long,
    /** Our own gap between asks. Play also limits how often the card shows, and never says. */
    val gapMs: Long,
    /** Asks ever, so a user who never reviews isn't asked forever. */
    val maxAsks: Int,
    /** No ask right after a full-screen ad. */
    val afterAdMs: Long,
) {
    companion object {
        private const val MINUTE = 60_000L
        private const val DAY = 24 * 60 * MINUTE

        val Release = ReviewPromptConfig(
            minWatchMs = 3 * MINUTE,
            minSessions = 2,
            minInstallAgeMs = DAY,
            gapMs = 30 * DAY,
            maxAsks = 5,
            afterAdMs = 10 * MINUTE,
        )

        /** Debug builds: short enough to try on an emulator. */
        val Debug = ReviewPromptConfig(
            minWatchMs = 20_000,
            minSessions = 1,
            minInstallAgeMs = 0,
            gapMs = 2 * MINUTE,
            maxAsks = 100,
            afterAdMs = 0,
        )

        val current: ReviewPromptConfig get() = if (BuildConfig.DEBUG) Debug else Release
    }
}

/** What the prompter knows when the user leaves the player. */
data class ReviewPromptState(
    val now: Long,
    val watchedMs: Long,
    val sessionCount: Int,
    val installedAt: Long,
    val lastAskedAt: Long,
    val askCount: Int,
    val lastFullScreenAdAt: Long,
    val externalOpen: Boolean,
)

sealed interface ReviewDecision {
    data object Ask : ReviewDecision
    data class Skip(val reason: String) : ReviewDecision
}

/**
 * Leaving the player after a good stretch of watching is the moment to ask: the user has just
 * enjoyed something and is between tasks. Google forbids asking "do you like the app?" first, so
 * the rules only pick the moment; the card itself is Play's.
 */
object ReviewPromptPolicy {
    fun decide(s: ReviewPromptState, c: ReviewPromptConfig): ReviewDecision = when {
        s.externalOpen -> ReviewDecision.Skip("external_open")
        s.watchedMs < c.minWatchMs -> ReviewDecision.Skip("short_watch")
        s.sessionCount < c.minSessions -> ReviewDecision.Skip("first_session")
        s.now - s.installedAt < c.minInstallAgeMs -> ReviewDecision.Skip("too_new")
        s.askCount >= c.maxAsks -> ReviewDecision.Skip("max_asks")
        s.lastAskedAt > 0 && s.now - s.lastAskedAt < c.gapMs -> ReviewDecision.Skip("recently_asked")
        s.lastFullScreenAdAt > 0 && s.now - s.lastFullScreenAdAt < c.afterAdMs -> ReviewDecision.Skip("after_ad")
        else -> ReviewDecision.Ask
    }
}
