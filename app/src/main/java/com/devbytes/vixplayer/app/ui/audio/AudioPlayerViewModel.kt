package com.devbytes.vixplayer.app.ui.audio

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.devbytes.vixplayer.app.data.repository.AudioRepository
import com.devbytes.vixplayer.app.data.repository.ChooseLyricsResult
import com.devbytes.vixplayer.app.data.repository.LyricsRepository
import com.devbytes.vixplayer.app.data.repository.LyricsSong
import com.devbytes.vixplayer.app.data.repository.SettingsRepository
import com.devbytes.vixplayer.app.player.PlaybackKind
import com.devbytes.vixplayer.app.player.PlayerController
import com.devbytes.vixplayer.app.player.lyrics.EmbeddedLyricsReader
import com.devbytes.vixplayer.app.player.lyrics.FoundLyrics
import com.devbytes.vixplayer.app.player.lyrics.LYRICS_OFFSET_LIMIT_MS
import com.devbytes.vixplayer.app.player.lyrics.LyricsSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the lyrics view shows for the current song. */
sealed interface LyricsState {
    /** Lyrics are turned off in Settings. */
    data object Off : LyricsState
    data object Loading : LyricsState
    /** Nothing found; [songKey] identifies the song so the UI can tell songs apart. */
    data class None(val songKey: String) : LyricsState
    data class Ready(val songKey: String, val found: FoundLyrics, val offsetMs: Long) : LyricsState
}

@HiltViewModel
class AudioPlayerViewModel @Inject constructor(
    private val audioRepository: AudioRepository,
    private val playerController: PlayerController,
    private val lyricsRepository: LyricsRepository,
    private val settingsRepository: SettingsRepository,
    /** The app-wide sleep timer, shared with the video player. */
    val sleepTimer: com.devbytes.vixplayer.app.player.SleepTimer,
) : ViewModel() {

    /** The shared app-scoped player — the same instance the library queued into. */
    val player = playerController.player

    val lyricsSettings: StateFlow<LyricsSettings> = settingsRepository.lyricsSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, LyricsSettings())

    private val _lyrics = MutableStateFlow<LyricsState>(LyricsState.Loading)
    val lyrics: StateFlow<LyricsState> = _lyrics.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    /** The song + what was known about it when lyrics were last looked up. */
    private var lookupKey: String? = null
    private var lookupJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refreshLyrics()
        override fun onTracksChanged(tracks: Tracks) = refreshLyrics()
    }

    init {
        player.addListener(listener)
        // A change of the switch or the folder looks the lyrics up again.
        viewModelScope.launch {
            lyricsSettings.map { it.enabled to it.folderUri }.distinctUntilChanged().collect {
                refreshLyrics(force = true)
            }
        }
    }

    override fun onCleared() {
        player.removeListener(listener)
    }

    /**
     * Queues [mediaStoreId] (with the whole library, so next/previous work) unless it is
     * already the current audio item — covers reaching this screen without the library
     * having queued first (search, deep link, notification). A no-op in the normal path, so
     * it never restarts what is already playing. Checking the current item rather than "is
     * anything loaded" matters: a stopped video, or another track's queue, stays loaded.
     */
    fun ensureQueued(mediaStoreId: Long) {
        if (mediaStoreId <= 0L) return
        val target = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaStoreId)
        val current = player.currentMediaItem?.localConfiguration?.uri
        if (playerController.kind.value == PlaybackKind.AUDIO && current == target) return
        viewModelScope.launch {
            val tracks = audioRepository.queryAllTracks()
            val index = tracks.indexOfFirst { it.mediaStoreId == mediaStoreId }
            if (index >= 0) {
                playerController.prepareQueue(tracks.map { it.toQueueItem() }, index)
            }
        }
    }

    // ── Lyrics ──────────────────────────────────────────────────────────────

    private fun currentUri(): Uri? = player.currentMediaItem?.localConfiguration?.uri

    private fun currentMediaStoreId(): Long {
        val uri = currentUri() ?: return -1L
        if (uri.authority != MediaStore.AUTHORITY) return -1L
        return runCatching { ContentUris.parseId(uri) }.getOrDefault(-1L)
    }

    /**
     * Looks the current song's lyrics up again when the song changed, or when its tags
     * became known (they arrive with the tracks, after the song starts loading).
     */
    fun refreshLyrics(force: Boolean = false) {
        val settings = lyricsSettings.value
        if (!settings.enabled) {
            lookupJob?.cancel()
            lookupKey = null
            _lyrics.value = LyricsState.Off
            return
        }
        val uri = currentUri()
        if (uri == null) {
            lookupJob?.cancel()
            lookupKey = null
            _lyrics.value = LyricsState.None(songKey = "")
            return
        }
        val songKey = uri.toString()
        val embedded = EmbeddedLyricsReader.candidates(player.currentTracks)
        val key = "$songKey|${embedded.size}|${settings.folderUri}"
        if (!force && key == lookupKey) return
        lookupKey = key

        // Same song, more known (its tags): keep showing what's there until the answer comes.
        val sameSong = when (val s = _lyrics.value) {
            is LyricsState.Ready -> s.songKey == songKey
            is LyricsState.None -> s.songKey == songKey
            else -> false
        }
        if (!sameSong) _lyrics.value = LyricsState.Loading

        val id = currentMediaStoreId()
        val metadata = player.mediaMetadata
        val song = LyricsSong(id, metadata.title?.toString(), metadata.artist?.toString())
        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            val found = runCatching { lyricsRepository.find(song, embedded, settings.folderUri) }.getOrNull()
            _lyrics.value = if (found != null) {
                LyricsState.Ready(songKey, found, lyricsRepository.offsetMs(id))
            } else {
                LyricsState.None(songKey)
            }
        }
    }

    /** Moves the lyrics' timing for this song; remembered per song. */
    fun stepLyricsOffset(deltaMs: Long) {
        val s = _lyrics.value as? LyricsState.Ready ?: return
        setLyricsOffset(s.offsetMs + deltaMs)
    }

    fun setLyricsOffset(offsetMs: Long) {
        val s = _lyrics.value as? LyricsState.Ready ?: return
        val clamped = offsetMs.coerceIn(-LYRICS_OFFSET_LIMIT_MS, LYRICS_OFFSET_LIMIT_MS)
        _lyrics.value = s.copy(offsetMs = clamped)
        lyricsRepository.saveOffsetMs(currentMediaStoreId(), clamped)
    }

    /** True when the song is a library song, so a chosen file can be kept for it. */
    fun canChooseLyrics(): Boolean = currentMediaStoreId() > 0

    fun hasChosenLyrics(): Boolean = lyricsRepository.hasChosen(currentMediaStoreId())

    fun chooseLyricsFile(uri: Uri, onSaved: () -> Unit = {}) {
        val id = currentMediaStoreId()
        viewModelScope.launch {
            when (lyricsRepository.saveChosen(id, uri)) {
                ChooseLyricsResult.SAVED -> {
                    _messages.tryEmit(AppText.get(R.string.lyrics_saved_for_this_song))
                    onSaved()
                    refreshLyrics(force = true)
                }
                ChooseLyricsResult.NOT_LYRICS -> _messages.tryEmit(AppText.get(R.string.that_file_has_no_lyrics_in_it))
                ChooseLyricsResult.TOO_BIG -> _messages.tryEmit(AppText.get(R.string.that_file_is_too_big_to_be_lyrics))
                ChooseLyricsResult.UNREADABLE -> _messages.tryEmit(AppText.get(R.string.couldn_t_open_that_file))
            }
        }
    }

    fun removeChosenLyrics() {
        val id = currentMediaStoreId()
        viewModelScope.launch {
            lyricsRepository.removeChosen(id)
            _messages.tryEmit(AppText.get(R.string.chosen_lyrics_removed))
            refreshLyrics(force = true)
        }
    }
}
