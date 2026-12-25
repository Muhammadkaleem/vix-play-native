package com.devbytes.vixplayer.app.defaultplayer

import com.devbytes.vixplayer.app.BuildConfig

/** How often Home may ask the user to make VixPlay their video player. */
data class DefaultPlayerPromptConfig(
    /** Not in the first session: let people try the app before asking. */
    val minSessions: Int,
    /** Days between asks. */
    val gapMs: Long,
    /** Asks ever: after this many "Not now"s it stops. */
    val maxAsks: Int,
) {
    companion object {
        private const val MINUTE = 60_000L
        private const val DAY = 24 * 60 * MINUTE

        val Release = DefaultPlayerPromptConfig(minSessions = 2, gapMs = 7 * DAY, maxAsks = 3)

        /** Debug builds: short enough to try on an emulator. */
        val Debug = DefaultPlayerPromptConfig(minSessions = 1, gapMs = 2 * MINUTE, maxAsks = 100)

        val current: DefaultPlayerPromptConfig get() = if (BuildConfig.DEBUG) Debug else Release
    }
}

/** What Home knows when it could ask. */
data class DefaultPlayerPromptState(
    val now: Long,
    val defaultState: DefaultPlayerState,
    val isTv: Boolean,
    /** Any video has been started in VixPlay. */
    val hasPlayed: Boolean,
    val sessionCount: Int,
    val lastAskedAt: Long,
    val askCount: Int,
    /** Already asked since the app started (one ask per run at most). */
    val askedThisRun: Boolean,
)

sealed interface DefaultPlayerDecision {
    data object Ask : DefaultPlayerDecision
    data class Skip(val reason: String) : DefaultPlayerDecision
}

/**
 * The prompt is worth showing to someone who has watched something in VixPlay and come back:
 * videos opened from WhatsApp, Files or a browser then land in VixPlay without the chooser. It
 * never shows on TV, never once VixPlay is the default, and gives up after [maxAsks].
 */
object DefaultPlayerPromptPolicy {
    fun decide(s: DefaultPlayerPromptState, c: DefaultPlayerPromptConfig): DefaultPlayerDecision = when {
        s.isTv -> DefaultPlayerDecision.Skip("tv")
        s.defaultState == DefaultPlayerState.VIXPLAY -> DefaultPlayerDecision.Skip("already_default")
        !s.hasPlayed -> DefaultPlayerDecision.Skip("no_video_yet")
        s.sessionCount < c.minSessions -> DefaultPlayerDecision.Skip("first_session")
        s.askedThisRun -> DefaultPlayerDecision.Skip("asked_this_run")
        s.askCount >= c.maxAsks -> DefaultPlayerDecision.Skip("max_asks")
        s.lastAskedAt > 0 && s.now - s.lastAskedAt < c.gapMs -> DefaultPlayerDecision.Skip("recently_asked")
        else -> DefaultPlayerDecision.Ask
    }
}
