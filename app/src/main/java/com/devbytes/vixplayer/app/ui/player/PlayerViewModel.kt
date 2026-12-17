package com.devbytes.vixplayer.app.ui.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devbytes.vixplayer.app.data.repository.MediaRepository
import com.devbytes.vixplayer.app.data.repository.PlaybackRepository
import com.devbytes.vixplayer.app.data.repository.RememberedSubtitle
import com.devbytes.vixplayer.app.data.db.entity.ShowPreference
import com.devbytes.vixplayer.app.data.repository.SettingsRepository
import com.devbytes.vixplayer.app.data.repository.ShowRepository
import com.devbytes.vixplayer.app.data.repository.SubtitleStyle
import com.devbytes.vixplayer.app.data.repository.UpNext
import com.devbytes.vixplayer.app.data.repository.VideoFile
import com.devbytes.vixplayer.app.player.MediaKey
import com.devbytes.vixplayer.app.player.CreditsSource
import com.devbytes.vixplayer.app.player.CreditsWindow
import com.devbytes.vixplayer.app.player.DetectedCredits
import com.devbytes.vixplayer.app.player.DetectedIntro
import com.devbytes.vixplayer.app.player.IntroSettings
import com.devbytes.vixplayer.app.player.IntroSource
import com.devbytes.vixplayer.app.player.IntroWindow
import com.devbytes.vixplayer.app.player.PlayerController
import com.devbytes.vixplayer.app.player.PlayerOwner
import com.devbytes.vixplayer.app.player.RememberedTracks
import com.devbytes.vixplayer.app.player.SubtitleChoice
import com.devbytes.vixplayer.app.player.gesture.GestureBindings
import com.devbytes.vixplayer.app.player.intro.IntroDetection
import com.devbytes.vixplayer.app.player.resolveCredits
import com.devbytes.vixplayer.app.player.resolveIntro
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val playbackRepository: PlaybackRepository,
    private val mediaRepository: MediaRepository,
    private val settingsRepository: SettingsRepository,
    private val favoritesRepository: com.devbytes.vixplayer.app.data.repository.FavoritesRepository,
    private val playerController: PlayerController,
    private val showRepository: ShowRepository,
    private val introDetection: IntroDetection,
    /** The app-wide sleep timer, shared with the music player. */
    val sleepTimer: com.devbytes.vixplayer.app.player.SleepTimer,
    /** Keeps the home-screen widget and the "Resume" shortcut on the video just watched. */
    private val continueWatching: com.devbytes.vixplayer.app.widget.ContinueWatchingPublisher,
    /** Chromecast (app-wide): the player sends its file to a TV while a session is connected. */
    val cast: com.devbytes.vixplayer.app.cast.CastController,
) : ViewModel() {

    private var currentMediaStoreId: Long? = null
    /** Set instead of [currentMediaStoreId] for a URI that isn't in MediaStore; see [MediaKey]. */
    private var currentStreamKey: String? = null

    /** The current video's id, driving the favourite state. Null for non-MediaStore URIs. */
    private val _favoriteId = kotlinx.coroutines.flow.MutableStateFlow<Long?>(null)

    /** Whether the current video is favourited (false for external/non-MediaStore URIs). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val isFavorite: StateFlow<Boolean> = _favoriteId
        .flatMapLatest { id ->
            if (id != null) favoritesRepository.observeIsFavorite(id)
            else kotlinx.coroutines.flow.flowOf(false)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Favouriting needs a MediaStore id; external/network URIs can't be favourited. */
    val canFavorite: StateFlow<Boolean> = _favoriteId
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun toggleFavorite() {
        val id = _favoriteId.value ?: return
        viewModelScope.launch { favoritesRepository.toggle(id) }
    }

    /** The app-scoped player. Owned by [PlayerController], never released by the screen. */
    val player = playerController.player

    /** Active decoder names (platform vs FFmpeg) — shown in File Info. */
    val audioDecoder = playerController.audioDecoder
    val videoDecoder = playerController.videoDecoder

    /** Mutable subtitle-offset carrier read by the parser during extraction. */
    val subtitleOffset = playerController.subtitleOffset

    /**
     * Chooses who draws SSA subtitles inside MKV: libass with the file's styling, or Media3 with
     * the user's (when they override embedded styles). Read while the file is extracted, so a
     * change only reaches a loaded file through a reload. Returns whether it changed.
     */
    fun setAssOverride(override: Boolean): Boolean {
        val ass = playerController.assSupport
        if (ass.overrideEmbeddedStyles == override) return false
        ass.overrideEmbeddedStyles = override
        return true
    }

    /**
     * The video's display name. Resolved from MediaStore rather than sliced off the URI —
     * a `content://` URI's last path segment is the numeric id, which was being shown as
     * the player's title and left the notification blank.
     */
    private val _displayTitle = MutableStateFlow("")
    val displayTitle: StateFlow<String> = _displayTitle.asStateFlow()

    /** Opens a video, resetting per-file state. See [PlayerController.prepareFor]. */
    fun prepareFor(
        uri: String,
        subtitleOffsetMs: Long,
        resolvedName: String? = null,
        owner: PlayerOwner? = null,
        subtitles: List<MediaItem.SubtitleConfiguration> = emptyList(),
    ) {
        // Prefer a name the caller already resolved (external content:// URIs, via
        // OpenableColumns); otherwise fall back to the URI's own tail, skipping the numeric
        // id that a MediaStore URI exposes there.
        val fallback = resolvedName?.takeIf { it.isNotBlank() }
            ?: Uri.parse(uri).lastPathSegment
                ?.substringBeforeLast('.')
                ?.takeIf { it.toLongOrNull() == null }
                .orEmpty()
        _displayTitle.value = fallback
        playerController.prepareFor(uri, subtitleOffsetMs, fallback.ifBlank { null }, owner, subtitles)

        viewModelScope.launch {
            val name = currentMediaStoreId
                ?.let { runCatching { mediaRepository.queryVideoById(it) }.getOrNull() }
                ?.name
                ?.substringBeforeLast('.')
            if (!name.isNullOrBlank()) {
                _displayTitle.value = name
                // Re-stamp the loaded item so the notification picks the real name up.
                playerController.setCurrentTitle(name)
            }
        }
    }

    /** Persisted subtitle appearance, shared with the Settings screen. */
    val subtitleStyle: StateFlow<SubtitleStyle> = settingsRepository.subtitleStyle
        .stateIn(viewModelScope, SharingStarted.Eagerly, SubtitleStyle.DEFAULT)

    fun setSubtitleStyle(style: SubtitleStyle) {
        viewModelScope.launch { settingsRepository.setSubtitleStyle(style) }
    }

    /** Remappable player gestures, persisted. */
    val gestureBindings: StateFlow<GestureBindings> = settingsRepository.gestureBindings
        .stateIn(viewModelScope, SharingStarted.Eagerly, GestureBindings.DEFAULT)

    /** Whether audio should keep playing once the app is backgrounded. */
    val backgroundPlayback: StateFlow<Boolean> = settingsRepository.backgroundPlayback
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setBackgroundPlayback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBackgroundPlayback(enabled) }
    }

    /** Autoplay the next video at end-of-video (single source of truth, shared with Settings). */
    val autoplayNext: StateFlow<Boolean> = settingsRepository.autoplayNext
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** What was last picked while watching [showKey], applied to its other episodes. */
    suspend fun rememberedTracks(showKey: String): RememberedTracks? =
        runCatching { showRepository.preference(showKey) }.getOrNull()?.let { preference ->
            RememberedTracks(
                audioLanguage = preference.audioLanguage,
                subtitles = when (preference.subtitleMode) {
                    ShowPreference.SUBTITLES_ON -> SubtitleChoice.On(preference.subtitleLanguage)
                    ShowPreference.SUBTITLES_OFF -> SubtitleChoice.Off
                    else -> null
                },
            )
        }

    fun rememberAudio(showKey: String, language: String) {
        viewModelScope.launch { runCatching { showRepository.rememberAudio(showKey, language) } }
    }

    fun rememberSubtitles(showKey: String, on: Boolean, language: String?) {
        viewModelScope.launch { runCatching { showRepository.rememberSubtitles(showKey, on, language) } }
    }

    /** The current episode's intro: its own override, else its show's (Series Mode phase 3a). */
    suspend fun loadIntro(showKey: String, durationMs: Long): IntroSettings {
        val preference = runCatching { showRepository.preference(showKey) }.getOrNull()
        val start = preference?.introStartMs
        val end = preference?.introEndMs
        val showWindow = if (start != null && end != null) IntroWindow(start, end) else null
        val episodeWindow = currentMediaStoreId?.let { playbackRepository.getIntroOverride(it) }
        val detected = currentMediaStoreId?.let { playbackRepository.getDetectedIntro(it) as? DetectedIntro.Found }?.window
        val resolved = resolveIntro(episodeWindow, showWindow, durationMs, detected)
        return IntroSettings(resolved?.first, resolved?.second, autoSkip = preference?.introAutoSkip == true)
    }

    /**
     * Saves a marked intro for the whole show, or for this episode only. Saving for the show
     * also drops this episode's own override, so what was just marked is what applies here.
     */
    suspend fun saveIntro(showKey: String, window: IntroWindow, episodeOnly: Boolean) {
        val id = currentMediaStoreId
        runCatching {
            if (episodeOnly) {
                id?.let { playbackRepository.saveIntroOverride(it, window) }
            } else {
                showRepository.rememberIntro(showKey, window)
                id?.let { playbackRepository.saveIntroOverride(it, null) }
            }
        }
    }

    /** Removes the window in use: this episode's override (back to the show's), or the show's. */
    suspend fun removeIntro(showKey: String, source: IntroSource) {
        runCatching {
            when (source) {
                IntroSource.EPISODE -> currentMediaStoreId?.let { playbackRepository.saveIntroOverride(it, null) }
                IntroSource.SHOW -> showRepository.rememberIntro(showKey, null)
                // "That's not the intro" — never offered again for this file, even after a rescan.
                IntroSource.DETECTED -> currentMediaStoreId?.let { playbackRepository.saveDetectedIntro(it, DetectedIntro.Rejected) }
            }
        }
    }

    /**
     * The current episode's end credits (Series Mode phase 4) and where they came from: marked
     * for this episode, found in its audio, or marked for the show. Null when there are none.
     */
    fun loadCredits(showKey: String, durationMs: Long): Pair<CreditsWindow, CreditsSource>? {
        val id = currentMediaStoreId ?: return null
        val detected = (playbackRepository.getDetectedCredits(id) as? DetectedCredits.Found)?.window
        return resolveCredits(playbackRepository.getCreditsOverride(id), detected, playbackRepository.getShowCredits(showKey), durationMs)
    }

    /**
     * Saves a hand-marked credits start for the whole show — as time before the end, so it
     * fits episodes of other lengths — or for this episode only. Saving for the show also
     * drops this episode's own mark, so what was just marked is what applies here.
     */
    fun saveCredits(showKey: String, startMs: Long, durationMs: Long, episodeOnly: Boolean) {
        val id = currentMediaStoreId
        if (episodeOnly) {
            id?.let { playbackRepository.saveCreditsOverride(it, startMs) }
        } else if (durationMs > 0) {
            playbackRepository.saveShowCredits(showKey, durationMs - startMs)
            id?.let { playbackRepository.saveCreditsOverride(it, null) }
        }
    }

    /** Whether [showKey]'s episodes play their credits through instead of offering the next one. */
    fun alwaysWatchCredits(showKey: String): Boolean = playbackRepository.alwaysWatchCredits(showKey)

    fun setAlwaysWatchCredits(showKey: String, on: Boolean) = playbackRepository.setAlwaysWatchCredits(showKey, on)

    /** Removes the credits in use: this episode's mark, the show's, or what was found ("Not the credits"). */
    fun removeCredits(showKey: String, source: CreditsSource) {
        when (source) {
            CreditsSource.EPISODE -> currentMediaStoreId?.let { playbackRepository.saveCreditsOverride(it, null) }
            CreditsSource.SHOW -> playbackRepository.saveShowCredits(showKey, null)
            CreditsSource.DETECTED -> currentMediaStoreId?.let { playbackRepository.saveDetectedCredits(it, DetectedCredits.Rejected) }
        }
    }

    /**
     * Records the current episode as watched to the end — moving on at its credits leaves the
     * playhead short of the "watched" mark, and Your Shows would otherwise offer to resume it.
     */
    suspend fun finishEpisode(durationMs: Long) {
        val id = currentMediaStoreId ?: return
        if (durationMs <= 0) return
        runCatching { playbackRepository.persistPosition(id, durationMs) }
        // The fast store last: a 5 s save tick can land while Room writes, and the caller
        // moves on to the next episode straight after this returns.
        playbackRepository.savePositionFast(id, durationMs)
    }

    /** Scans this episode's season for its intro and end credits in the background, unless already done. */
    suspend fun startIntroDetection(showKey: String) {
        val id = currentMediaStoreId ?: return
        runCatching {
            val show = showRepository.show(showKey)?.show ?: return
            val season = show.episodes.firstOrNull { it.file.id == id }?.info?.season ?: return
            introDetection.ensureScanned(showKey, season, show.episodes.filter { it.info.season == season }.map { it.file.id }, id)
        }
    }

    /** True while a scan of [showKey] is queued or running. */
    fun introDetecting(showKey: String) = introDetection.running(showKey)

    /** Ticks when the episode being watched has its scan result, ahead of the rest of the season. */
    fun introEpisodeReady(showKey: String) = introDetection.episodeReady(showKey)

    suspend fun setIntroAutoSkip(showKey: String, on: Boolean) {
        runCatching { showRepository.setIntroAutoSkip(showKey, on) }
    }

    /** "Turn on subtitles automatically" (Settings › Subtitles). */
    val autoSubtitles: StateFlow<Boolean> = settingsRepository.showSubtitlesByDefault
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** When autoplay is off, whether to show the end-of-video "Play next?" confirmation. */
    val askBeforePlayingNext: StateFlow<Boolean> = settingsRepository.askBeforePlayingNext
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setAutoplayNext(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoplayNext(enabled) }
    }

    fun setAskBeforePlayingNext(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAskBeforePlayingNext(enabled) }
    }

    /** Persisted global playback speed — applied to every video, updated from the player. */
    val playbackSpeed: StateFlow<Float> = settingsRepository.playbackSpeed
        .stateIn(viewModelScope, SharingStarted.Eagerly, 1.0f)

    fun setPlaybackSpeed(speed: Float) {
        viewModelScope.launch { settingsRepository.setPlaybackSpeed(speed) }
    }

    /**
     * Call once per media item. Extracts the MediaStore ID from the URI and returns
     * the last saved position (fast MMKV path), or 0 if none / not a MediaStore URI.
     */
    fun initMedia(uri: String): Long {
        currentMediaStoreId = MediaKey.mediaStoreIdOf(uri)
        // Streams, shares and other apps' files remember their place too, under a hash of the URI.
        currentStreamKey = if (currentMediaStoreId == null) MediaKey.streamKeyOf(uri) else null
        _favoriteId.value = currentMediaStoreId
        return currentMediaStoreId?.let { playbackRepository.getPositionFast(it) }
            ?: currentStreamKey?.let { playbackRepository.getStreamPositionFast(it) }
            ?: 0L
    }

    fun savePositionFast(positionMs: Long) {
        currentMediaStoreId?.let { playbackRepository.savePositionFast(it, positionMs) }
        currentStreamKey?.let { playbackRepository.saveStreamPositionFast(it, positionMs) }
    }

    /**
     * Per-file subtitle offset in ms. Returns 0 for non-MediaStore URIs (external
     * ACTION_VIEW intents have no id) — the offset still works, it just isn't remembered.
     */
    fun getSubtitleOffsetMs(): Long =
        currentMediaStoreId?.let { playbackRepository.getSubtitleOffsetFast(it) } ?: 0L

    /**
     * Subtitles the viewer added to this file before, ready to attach; the most recent one is
     * flagged default so it's the one showing. Files that have since gone are dropped.
     */
    fun rememberedSubtitles(): List<MediaItem.SubtitleConfiguration> {
        val id = currentMediaStoreId ?: return emptyList()
        val remembered = playbackRepository.rememberedSubtitles(id).filter { sub ->
            val uri = Uri.parse(sub.uri)
            uri.scheme != "file" || uri.path?.let { java.io.File(it).exists() } == true
        }
        return remembered.mapIndexed { i, sub ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.uri))
                .setMimeType(sub.mime)
                .setLabel(sub.label)
                .setSelectionFlags(if (i == remembered.lastIndex) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }
    }

    fun rememberSubtitle(uri: Uri, label: String, mime: String) {
        currentMediaStoreId?.let { playbackRepository.rememberSubtitle(it, RememberedSubtitle(uri.toString(), label, mime)) }
    }

    fun saveSubtitleOffsetMs(offsetMs: Long) {
        currentMediaStoreId?.let { playbackRepository.saveSubtitleOffsetFast(it, offsetMs) }
    }

    fun releaseOwner(owner: PlayerOwner) = playerController.releaseOwner(owner)

    /** Saves both stores and returns once Room has the row — for a screen about to leave. */
    suspend fun persistPositionNow(positionMs: Long) {
        currentStreamKey?.let { playbackRepository.saveStreamPositionFast(it, positionMs) }
        val id = currentMediaStoreId ?: return
        playbackRepository.savePositionFast(id, positionMs)
        playbackRepository.persistPosition(id, positionMs)
        continueWatching.refresh()
    }

    fun persistPosition(positionMs: Long) {
        currentStreamKey?.let { playbackRepository.saveStreamPositionFast(it, positionMs) }
        val id = currentMediaStoreId ?: return
        viewModelScope.launch {
            playbackRepository.persistPosition(id, positionMs)
            continueWatching.refresh()
        }
    }

    /** Records "played now" at playback start/resume (stamps history without moving the
     *  saved position) so the floating resume button targets this video immediately. */
    fun markPlayed() {
        val id = currentMediaStoreId ?: return
        viewModelScope.launch { playbackRepository.markPlayed(id) }
    }

    /** File metadata (name/path/size/duration) for the File Info sheet, or null if not a MediaStore item. */
    suspend fun loadFileInfo(): VideoFile? =
        currentMediaStoreId?.let { mediaRepository.queryVideoById(it) }

    /**
     * What plays after the current item (the next episode of its show, or the next file in its
     * folder in natural name order) and the end-of-video row. [UpNext.NONE] for non-MediaStore
     * items, or if the lookup fails.
     */
    suspend fun resolveUpNext(limit: Int): UpNext =
        currentMediaStoreId?.let { id ->
            runCatching { mediaRepository.upNextFor(id, limit) }.getOrNull()
        } ?: UpNext.NONE

    /**
     * Records a watched-to-completion and reports whether the Play review prompt should be
     * offered now (≥ [REVIEW_PROMPT_THRESHOLD] completions). The API itself enforces
     * frequency/quotas, so we only supply the "they've enjoyed enough" signal.
     */
    suspend fun recordCompletionAndShouldAskReview(): Boolean =
        settingsRepository.recordCompletedPlaybackAndGet() >= REVIEW_PROMPT_THRESHOLD

    private companion object {
        const val REVIEW_PROMPT_THRESHOLD = 3
    }
}
