package com.devbytes.vixplayer.app.defaultplayer

import android.content.Context
import com.devbytes.vixplayer.app.ads.AdFrequencyStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides when Home asks "Play every video in VixPlay?" ([DefaultPlayerPromptPolicy]) and keeps
 * what that needs: asks so far, the last ask, and a request in flight, so the outcome can be
 * logged when the user comes back from Android's chooser or settings.
 */
@Singleton
class DefaultPlayerPrompter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val frequency: AdFrequencyStore,
) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    /** Asked since the app started; Home then skips the launch Pro sheet for this run. */
    var askedThisRun = false
        private set

    /** Where the last "set as default" came from, until its outcome is logged. */
    var pendingFrom: String? = null
        private set

    val askCount: Int get() = prefs.getInt(ASK_COUNT, 0)

    suspend fun shouldAsk(hasPlayed: Boolean, isTv: Boolean): Boolean {
        val decision = DefaultPlayerPromptPolicy.decide(
            DefaultPlayerPromptState(
                now = System.currentTimeMillis(),
                defaultState = DefaultPlayer.state(context),
                isTv = isTv,
                hasPlayed = hasPlayed,
                sessionCount = frequency.snapshot().sessionCount,
                lastAskedAt = prefs.getLong(LAST_ASKED_AT, 0L),
                askCount = askCount,
                askedThisRun = askedThisRun,
            ),
            DefaultPlayerPromptConfig.current,
        )
        return decision == DefaultPlayerDecision.Ask
    }

    fun recordShown() {
        askedThisRun = true
        prefs.edit()
            .putLong(LAST_ASKED_AT, System.currentTimeMillis())
            .putInt(ASK_COUNT, askCount + 1)
            .apply()
    }

    fun markPending(from: String) {
        pendingFrom = from
    }

    /** The request's source, once: the caller logs the outcome. */
    fun takePending(): String? = pendingFrom.also { pendingFrom = null }

    private companion object {
        const val PREFS = "vixplay_default_player"
        const val LAST_ASKED_AT = "last_asked_at"
        const val ASK_COUNT = "ask_count"
    }
}
