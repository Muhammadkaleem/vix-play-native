package com.devbytes.vixplayer.app.widget

import android.content.Context
import com.devbytes.vixplayer.app.data.repository.MediaRepository
import com.devbytes.vixplayer.app.data.repository.PlaybackRepository
import com.devbytes.vixplayer.app.data.series.EpisodeParser
import com.devbytes.vixplayer.app.shortcuts.AppShortcuts
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** The video the home-screen widget and the "Resume" app shortcut offer. */
data class ContinueItem(
    val mediaStoreId: Long,
    val uri: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
) {
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/**
 * Picks the video to continue, by the same rule as Home's Continue Watching: the most recently
 * played library video that is between 2 % and 97 % watched. Only MediaStore videos have a saved
 * position in Room, so streams, shares and private-folder files never show up here.
 */
@Singleton
class ContinueWatchingSource @Inject constructor(
    private val playbackRepository: PlaybackRepository,
    private val mediaRepository: MediaRepository,
) {
    suspend fun current(): ContinueItem? {
        val recent = runCatching { playbackRepository.getRecentPositions(20) }.getOrDefault(emptyList())
        for (pos in recent) {
            val video = runCatching { mediaRepository.queryVideoById(pos.mediaStoreId) }.getOrNull() ?: continue
            if (video.durationMs <= 0) continue
            val fraction = pos.positionMs.toFloat() / video.durationMs
            if (fraction !in 0.02f..0.97f) continue
            return ContinueItem(
                mediaStoreId = video.mediaStoreId,
                uri = video.uri.toString(),
                // An episode reads as "Peaky Blinders · S02E05", like Home, not its file name.
                title = EpisodeParser.parse(video.name, video.path)?.let { "${it.showTitle} · ${it.code}" }
                    ?: video.name.substringBeforeLast('.'),
                positionMs = pos.positionMs,
                durationMs = video.durationMs,
            )
        }
        return null
    }
}

/**
 * Keeps the widget and the dynamic "Resume" shortcut in step with watch history. Called when a
 * player saves its place, when history is cleared, and when the app goes to the background; runs
 * off the caller's scope so a player that is closing doesn't cancel it, one refresh at a time.
 */
@Singleton
class ContinueWatchingPublisher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val source: ContinueWatchingSource,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    fun refresh() {
        scope.launch {
            lock.withLock {
                val item = runCatching { source.current() }.getOrNull()
                runCatching { AppShortcuts.publishResume(context, item) }
                runCatching { ContinueWatchingWidget.updateAll(context) }
            }
        }
    }
}
