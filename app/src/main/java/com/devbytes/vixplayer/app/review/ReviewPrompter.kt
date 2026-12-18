package com.devbytes.vixplayer.app.review

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Player
import com.devbytes.vixplayer.app.ads.AdFrequencyStore
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.player.PlaybackKind
import com.devbytes.vixplayer.app.player.PlayerController
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks Google Play for its in-app review card when the user leaves the video player after a
 * good stretch of watching ([ReviewPromptPolicy]). Play decides whether the card actually shows
 * and never says; the events record that we asked.
 */
@Singleton
class ReviewPrompter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playerController: PlayerController,
    private val frequency: AdFrequencyStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    // ── Watch time of the current player visit ──────────────────────────────
    private var watchedMs = 0L
    private var playingSince = 0L
    private var externalVisit = false
    private var listening = false

    private val playListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying && playerController.kind.value == PlaybackKind.VIDEO) {
                playingSince = SystemClock.elapsedRealtime()
            } else {
                flushPlaying()
            }
        }
    }

    private fun flushPlaying() {
        if (playingSince > 0) {
            watchedMs += SystemClock.elapsedRealtime() - playingSince
            playingSince = 0
        }
    }

    fun onPlayerEntered() {
        if (!listening) {
            playerController.player.addListener(playListener)
            listening = true
        }
        watchedMs = 0
        playingSince = if (playerController.player.isPlaying) SystemClock.elapsedRealtime() else 0
    }

    /** The next player visit was opened by another app: its exit isn't our moment. */
    fun markExternalVisit() {
        externalVisit = true
    }

    // The visit that just ended, kept until the ad rules have had their say.
    private var leftWatchedMs = 0L
    private var leftExternal = false

    /** The video player was left for a library screen: note how long this visit watched. */
    fun onPlayerLeft() {
        flushPlaying()
        leftWatchedMs = watchedMs
        leftExternal = externalVisit
        watchedMs = 0
        externalVisit = false
    }

    /**
     * The ad rules decided this exit shows no interstitial. Asks for a review if the rules allow
     * and nothing else is on top of VixPlay by then: Home's Pro sheet (it opens 1.2 s after Home
     * appears), the notification question, another app. One thing at a time, never over an ad.
     */
    fun onBreakFree(activity: ComponentActivity) {
        val watched = leftWatchedMs
        val external = leftExternal
        leftWatchedMs = 0
        leftExternal = false
        scope.launch {
            delay(SETTLE_MS)
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                Log.i(TAG, "skip: not_in_front")
                return@launch
            }
            // A sheet or dialog takes the window's focus; asking now would stack two prompts.
            if (!activity.hasWindowFocus()) {
                Log.i(TAG, "skip: something_on_top")
                return@launch
            }
            val ads = frequency.snapshot()
            val state = ReviewPromptState(
                now = System.currentTimeMillis(),
                watchedMs = watched,
                sessionCount = ads.sessionCount,
                installedAt = ads.installedAt,
                lastAskedAt = prefs.getLong(K_LAST_ASKED, 0L),
                askCount = prefs.getInt(K_ASKS, 0),
                lastFullScreenAdAt = ads.lastFullScreenAt,
                externalOpen = external,
            )
            when (val d = ReviewPromptPolicy.decide(state, ReviewPromptConfig.current)) {
                is ReviewDecision.Skip -> Log.i(TAG, "skip: ${d.reason}")
                ReviewDecision.Ask -> ask(activity, state)
            }
        }
    }

    private suspend fun ask(activity: ComponentActivity, state: ReviewPromptState) {
        val askNumber = state.askCount + 1
        prefs.edit().putLong(K_LAST_ASKED, state.now).putInt(K_ASKS, askNumber).apply()
        Analytics.log(
            context,
            Analytics.REVIEW_PROMPT_REQUESTED,
            "trigger" to "player_exit",
            "watched_min" to (state.watchedMs / 60_000L),
            "ask_number" to askNumber,
        )
        val manager = ReviewManagerFactory.create(activity)
        val outcome = runCatching { manager.launchReview(activity, manager.requestReview()) }
        outcome.exceptionOrNull()?.let { Log.w(TAG, "review flow failed", it) }
        Analytics.log(
            context,
            Analytics.REVIEW_FLOW_FINISHED,
            "outcome" to if (outcome.isSuccess) "completed" else "failed",
        )
    }

    private companion object {
        const val TAG = "ReviewPrompter"
        const val PREFS = "vixplay_review"
        const val K_LAST_ASKED = "last_asked_at"
        const val K_ASKS = "ask_count"
        /** Longer than Home's Pro-sheet delay (1.2 s), so a sheet that opens is seen first. */
        const val SETTLE_MS = 2_000L
    }
}
