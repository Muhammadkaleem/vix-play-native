package com.devbytes.vixplayer.app.player

import android.os.SystemClock
import androidx.media3.common.Player
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the sleep timer is set to. [Off] cancels; [Minutes] pauses when the time runs out
 * (fading the sound out over the last [SLEEP_FADE_MS]); [EndOfItem] pauses when the playing
 * video or track ends.
 */
sealed interface SleepTimerMode {
    data object Off : SleepTimerMode
    data class Minutes(val value: Int) : SleepTimerMode
    data object EndOfItem : SleepTimerMode
}

/** The offered minute presets — the conventional pod-player set. */
val SLEEP_TIMER_MINUTES: List<Int> = listOf(15, 30, 45, 60)

data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.Off,
    /** Time left for [SleepTimerMode.Minutes]; 0 otherwise. */
    val remainingMs: Long = 0L,
)

/** How long the sound fades out before a minutes timer pauses. */
internal const val SLEEP_FADE_MS = 10_000L

/** Player volume [leftMs] before the pause: full until the fade starts, then down to silence. */
internal fun sleepFadeVolume(leftMs: Long): Float =
    if (leftMs >= SLEEP_FADE_MS) 1f else (leftMs.toFloat() / SLEEP_FADE_MS).coerceIn(0f, 1f)

/** "12m left" / "40s left", for labels. */
fun formatSleepRemaining(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return if (totalSec >= 60) AppText.get(R.string.m_left, (totalSec + 59) / 60) else AppText.get(R.string.s_left, totalSec)
}

/**
 * One sleep timer for the whole app, beside the one player: the video and the audio player
 * both show and set it, and it keeps running when their screens go away. It switches itself
 * off when playback stops, so a timer never outlives what it was set for.
 */
@Singleton
class SleepTimer @Inject constructor(
    private val controller: PlayerController,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val player get() = controller.player

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    private val _fired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits each time the timer pauses playback. */
    val fired: SharedFlow<Unit> = _fired.asSharedFlow()

    private var countdown: Job? = null
    private var fading = false

    init {
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady &&
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                    _state.value.mode == SleepTimerMode.EndOfItem
                ) {
                    fire(pause = false)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (_state.value.mode == SleepTimerMode.Off) return
                when (playbackState) {
                    // Some items end instead of pausing at their end: same result.
                    Player.STATE_ENDED -> if (_state.value.mode == SleepTimerMode.EndOfItem) fire(pause = false)
                    // Stopped (the player screen closed, the queue was dismissed): nothing left to time.
                    Player.STATE_IDLE -> set(SleepTimerMode.Off)
                    else -> Unit
                }
            }
        })
        scope.launch {
            controller.kind.collect { if (it == PlaybackKind.NONE) set(SleepTimerMode.Off) }
        }
    }

    fun set(mode: SleepTimerMode) {
        countdown?.cancel()
        countdown = null
        restoreVolume()
        player.pauseAtEndOfMediaItems = mode == SleepTimerMode.EndOfItem
        when (mode) {
            is SleepTimerMode.Minutes -> {
                val total = mode.value * 60_000L
                val deadline = SystemClock.elapsedRealtime() + total
                _state.value = SleepTimerState(mode, total)
                countdown = scope.launch { countDown(deadline) }
            }
            else -> _state.value = SleepTimerState(mode, 0L)
        }
    }

    /** Ticks the time left (also while paused, like a bedside timer), fades, then pauses. */
    private suspend fun countDown(deadline: Long) {
        while (true) {
            val left = deadline - SystemClock.elapsedRealtime()
            _state.value = _state.value.copy(remainingMs = left.coerceAtLeast(0L))
            if (left <= 0L) {
                fire(pause = true)
                return
            }
            if (left < SLEEP_FADE_MS) {
                fading = true
                player.volume = sleepFadeVolume(left)
            }
            delay(if (left <= SLEEP_FADE_MS + 1_000L) 200L else 1_000L)
        }
    }

    private fun fire(pause: Boolean) {
        if (pause) player.pause()
        restoreVolume()
        player.pauseAtEndOfMediaItems = false
        _state.value = SleepTimerState()
        _fired.tryEmit(Unit)
    }

    private fun restoreVolume() {
        if (fading) {
            player.volume = 1f
            fading = false
        }
    }
}
