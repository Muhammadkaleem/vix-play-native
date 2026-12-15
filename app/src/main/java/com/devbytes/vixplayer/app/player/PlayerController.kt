package com.devbytes.vixplayer.app.player

import com.devbytes.vixplayer.app.data.repository.isPrivateUri
import com.devbytes.vixplayer.app.ui.common.AppText
import com.devbytes.vixplayer.app.R
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.devbytes.vixplayer.app.player.datasource.NetworkDataSource
import com.devbytes.vixplayer.app.player.subtitle.AssSupport
import com.devbytes.vixplayer.app.player.subtitle.OffsetSubtitleParserFactory
import com.devbytes.vixplayer.app.player.subtitle.SubtitleOffsetHolder
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the shared player currently holds. Video and audio use the same [ExoPlayer], and
 * `stop()` keeps the playlist, so "something is loaded" alone can't tell them apart —
 * the mini-player would otherwise advertise a video the user just exited.
 */
enum class PlaybackKind { NONE, VIDEO, AUDIO }

/** One queued track plus the metadata the session, notification and UI all read back. */
data class QueueItem(
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: Uri?,
)

/**
 * A video screen showing the file the player has loaded, in the task [taskId]. An "open
 * with" from another app starts a second player screen; when it (or any audio) replaces
 * the file, [onTakenOver] tells the first one while the player still holds its position —
 * with the new screen's task, or null for audio — so it can save its place and get out of
 * the way (close its PiP window, leave the player screen).
 */
class PlayerOwner(val taskId: Int) {
    var onTakenOver: (byTaskId: Int?) -> Unit = {}
}

/**
 * Owns the one [ExoPlayer] instance for the whole app.
 *
 * Background playback requires the player to outlive the Activity, so it can no longer be
 * created inside `PlayerScreen`'s composition — this supersedes the earlier
 * `@ActivityRetainedScoped` plan recorded in CLAUDE.md.
 *
 * The app is single-process, so `PlaybackService` and the UI hold this *same* object and
 * the UI keeps calling ExoPlayer directly. That deliberately skips `MediaController`:
 * the `MediaSession` alone already publishes to the notification, lock screen, Bluetooth
 * and media buttons, while a controller would cost an async-null connection window and
 * hide ExoPlayer-only APIs the File Info sheet depends on (`videoFormat`/`audioFormat`).
 *
 * The tradeoff is that per-file state no longer resets implicitly when the screen leaves
 * composition — [prepareFor] is the single entry point that resets it explicitly.
 */
@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioEffects: AudioEffects,
) {
    /**
     * The app generates and owns its audio session, rather than letting ExoPlayer pick
     * one per track. Audio effects bind to this id once and stay bound: a session we own
     * cannot be invalidated by a track change or queue transition, which removes the
     * rebind problem entirely instead of handling it.
     */
    private val audioSessionId: Int =
        (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
            .generateAudioSessionId()

    /** Read by the subtitle parser at parse time; see [OffsetSubtitleParserFactory]. */
    val subtitleOffset = SubtitleOffsetHolder()

    /** libass for styled SSA inside MKV; see [AssSupport]. */
    val assSupport = AssSupport()

    private val _kind = MutableStateFlow(PlaybackKind.NONE)

    /** Drives mini-player visibility: audio should surface a bar, video should not. */
    val kind: StateFlow<PlaybackKind> = _kind.asStateFlow()

    /** True while the loaded item is a file from the private folder. */
    fun isPlayingPrivate(): Boolean =
        isPrivateUri(context, player.currentMediaItem?.localConfiguration?.uri?.toString())

    /**
     * What the notification and lock screen show for a private file: "Private video" and nothing
     * else. Empty strings (not nulls) so the file's own tags can't fill the fields back in —
     * Media3 lets item metadata override the file's, field by field, only where it's set.
     * Artwork is held back by the session's bitmap loader (PlaybackService).
     */
    private fun privateMetadata(): MediaMetadata {
        val title = AppText.get(R.string.private_video)
        return MediaMetadata.Builder()
            .setTitle(title)
            .setDisplayTitle(title)
            .setArtist("")
            .setAlbumTitle("")
            .setAlbumArtist("")
            .setSubtitle("")
            .setDescription("")
            .setComposer("")
            .setWriter("")
            .setGenre("")
            .build()
    }

    /** Single mutation point for [_kind] — also mirrors it to Crashlytics as a crash breadcrumb
     *  (a background-audio crash reads very differently from a video-player one). */
    private fun updateKind(kind: PlaybackKind) {
        val previous = _kind.value
        _kind.value = kind
        FirebaseCrashlytics.getInstance().setCustomKey("playback_kind", kind.name)
        // Tell the system what kind of sound this is: music for the audio player, film otherwise
        // (affects ducking and some devices' sound profiles). Only when it changes.
        if (kind != previous && kind != PlaybackKind.NONE) {
            player.setAudioAttributes(audioAttributes(music = kind == PlaybackKind.AUDIO), /* handleAudioFocus = */ true)
        }
    }

    private fun audioAttributes(music: Boolean): AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(if (music) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    private val _audioDecoder = MutableStateFlow<String?>(null)
    private val _videoDecoder = MutableStateFlow<String?>(null)

    /** Name of the decoder currently handling audio ("ffmpeg", "c2.android.aac.decoder", …).
     *  Null until a decoder initialises for the current item. Shown in File Info. */
    val audioDecoder: StateFlow<String?> = _audioDecoder.asStateFlow()
    val videoDecoder: StateFlow<String?> = _videoDecoder.asStateFlow()

    val player: ExoPlayer = ExoPlayer.Builder(
        context,
        // EXTENSION_RENDERER_MODE_ON appends the FFmpeg audio renderer *after* the
        // MediaCodec one, so the platform decoder is used whenever it reports support and
        // FFmpeg only engages for codecs the device has no decoder for (MP2, WMA, ALAC, …).
        // Not PREFER: that would route every file's audio through software for no gain.
        // Decoder fallback lets MediaCodec try the next matching decoder when one fails
        // to initialise, instead of surfacing a "works on one phone, not another" error.
        DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true),
    )
        .setMediaSourceFactory(
            // NetworkDataSource adds smb:// and ftp:// on top of the default schemes
            // (file/content/http/https/…) so network shares play on the same path.
            DefaultMediaSourceFactory(NetworkDataSource.Factory(context), assSupport.extractorsFactory)
                .setSubtitleParserFactory(OffsetSubtitleParserFactory(subtitleOffset, assSupport.parserFactory))
        )
        // handleAudioFocus = true gives pause-on-transient-loss, ducking, and resume,
        // which is what the PRD's "audio focus behavior matches Android guidelines" means.
        .setAudioAttributes(audioAttributes(music = false), /* handleAudioFocus = */ true)
        // Pause when headphones are unplugged rather than blasting the speaker.
        .setHandleAudioBecomingNoisy(true)
        // Hold a wake lock (and a Wi-Fi lock for streams and shares) while playing, so audio
        // and background video don't stall when the screen is off and the CPU would sleep.
        // Released whenever playback pauses or stops.
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()
        .apply {
            setAudioSessionId(this@PlayerController.audioSessionId)
            assSupport.attach(this)
            // Decoder names are the only way to see which path (platform vs FFmpeg) a
            // file actually took — surfaced in File Info and used to verify the extension.
            addAnalyticsListener(object : AnalyticsListener {
                override fun onAudioDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long,
                ) {
                    _audioDecoder.value = decoderName
                    Log.i(TAG, "Audio decoder: $decoderName")
                }

                override fun onVideoDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long,
                ) {
                    _videoDecoder.value = decoderName
                    Log.i(TAG, "Video decoder: $decoderName")
                }
            })
        }

    private companion object {
        const val TAG = "PlayerController"
    }

    /** A new item may have no audio/video at all, so a stale decoder name must not linger. */
    private fun resetDecoderNames() {
        _audioDecoder.value = null
        _videoDecoder.value = null
    }

    init {
        // Safe on unsupported hardware: attach() swallows the failure and reports
        // isSupported = false, which the UI renders as an explicit disabled state.
        audioEffects.attach(audioSessionId)
    }

    /**
     * Opens [uri], resetting every piece of per-file state in one place.
     *
     * Everything reset here used to be discarded implicitly when the composable's
     * `remember` went out of scope; with an app-scoped player it must be explicit, or a
     * previous video's subtitle offset silently applies to the next one.
     */
    fun prepareFor(
        uri: String,
        subtitleOffsetMs: Long,
        title: String? = null,
        owner: PlayerOwner? = null,
        subtitles: List<MediaItem.SubtitleConfiguration> = emptyList(),
    ) {
        handOver(owner)
        ensureServiceRunning()
        resetDecoderNames()
        subtitleOffset.offsetUs = subtitleOffsetMs * 1_000L
        // Metadata matters beyond the UI: the notification and lock screen read it, and
        // a bare MediaItem leaves them blank.
        player.setMediaItem(
            MediaItem.Builder()
                .setUri(uri)
                .setMediaMetadata(
                    if (isPrivateUri(context, uri)) privateMetadata()
                    else MediaMetadata.Builder().setTitle(title).build()
                )
                .setSubtitleConfigurations(subtitles)
                .build()
        )
        player.prepare()
        player.playWhenReady = true
        updateKind(PlaybackKind.VIDEO)
    }

    /**
     * Re-stamps the loaded item's title once the real display name resolves.
     *
     * The name comes from a MediaStore query, which can't run synchronously at prepare
     * time; replacing the item updates the notification without disturbing playback.
     */
    fun setCurrentTitle(title: String) {
        val index = player.currentMediaItemIndex
        val current = player.currentMediaItem ?: return
        // A private file keeps its neutral title (see privateMetadata).
        if (isPlayingPrivate()) return
        val updated = current.buildUpon()
            .setMediaMetadata(
                current.mediaMetadata.buildUpon().setTitle(title).build()
            )
            .build()
        runCatching { player.replaceMediaItem(index, updated) }
    }

    /**
     * Opens a queue of [uris] starting at [startIndex].
     *
     * ExoPlayer's own playlist *is* the queue — shuffle order, repeat modes and
     * prev/next transitions come from the engine rather than a parallel list that would
     * have to be reconciled with it on every event.
     *
     * Replaces whatever was playing. There is one player, so starting audio stops any
     * video — in practice `PlayerScreen` has already persisted its resume position when
     * it left composition, so the interrupted video keeps its place in Continue Watching.
     */
    fun prepareQueue(items: List<QueueItem>, startIndex: Int) {
        if (items.isEmpty()) return
        handOver(null)
        ensureServiceRunning()
        resetDecoderNames()
        subtitleOffset.offsetUs = 0L
        player.setMediaItems(
            items.map { it.toMediaItem() },
            startIndex.coerceIn(0, items.lastIndex),
            /* startPositionMs = */ 0L,
        )
        player.prepare()
        player.playWhenReady = true
        updateKind(PlaybackKind.AUDIO)
    }

    /**
     * Metadata travels on the [MediaItem] rather than in a map beside the queue, so the
     * player stays the single source of truth: the mini-player and the now-playing screen
     * read it back with no library lookup, and the MediaSession notification and lock
     * screen pick up title/artist/artwork automatically.
     */
    private fun QueueItem.toMediaItem(): MediaItem = MediaItem.Builder()
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(artworkUri)
                .build()
        )
        .build()

    /**
     * Appends to the end of the current queue without disturbing what is playing.
     * If nothing is loaded this behaves as [prepareQueue].
     */
    fun enqueue(items: List<QueueItem>) {
        if (items.isEmpty()) return
        if (player.mediaItemCount == 0) {
            prepareQueue(items, 0)
            return
        }
        player.addMediaItems(items.map { it.toMediaItem() })
        updateKind(PlaybackKind.AUDIO)
    }

    /**
     * Drops [uris] from the active queue, skipping onward if one of them is playing.
     *
     * Without this, deleting the current track leaves the player holding a dead URI and
     * surfaces as a playback error — which reads as a crash rather than a consequence of
     * what the user just did.
     */
    fun removeFromQueue(uris: Set<String>) {
        if (uris.isEmpty() || player.mediaItemCount == 0) return
        // Walk backwards so removals don't shift the indices still to be checked.
        for (index in player.mediaItemCount - 1 downTo 0) {
            val itemUri = player.getMediaItemAt(index).localConfiguration?.uri?.toString()
            if (itemUri != null && itemUri in uris) {
                player.removeMediaItem(index)
            }
        }
        if (player.mediaItemCount == 0) {
            player.stop()
            player.clearMediaItems()
            updateKind(PlaybackKind.NONE)
        }
    }

    /**
     * Starts [PlaybackService] so a `MediaSession` exists for whatever is about to play.
     *
     * Deliberately tied to **playback**, not to a screen: it was originally started from
     * `PlayerScreen`, which meant audio started from the library never got a session at
     * all — no notification, no lock-screen or Bluetooth controls. Both entry points into
     * playback go through this class, so this is the one place that sees every start.
     */
    private fun ensureServiceRunning() {
        runCatching {
            context.startService(Intent(context, PlaybackService::class.java))
        }
    }

    /**
     * Frees decoders without destroying the instance. Used when the task is dismissed and
     * nothing is playing — the player must stay usable for when the user comes back, since
     * a released one would leave this singleton holding a dead object.
     */
    private var owner: PlayerOwner? = null

    /** Runs before a new file is set, so the previous owner can still read its position. */
    private fun handOver(next: PlayerOwner?) {
        val previous = owner
        owner = next
        if (previous != null && previous !== next) previous.onTakenOver(next?.taskId)
    }

    /** A player screen that leaves stops being told about takeovers. */
    fun releaseOwner(owner: PlayerOwner) {
        if (this.owner === owner) this.owner = null
    }

    fun stop() {
        player.stop()
        player.clearMediaItems()
        updateKind(PlaybackKind.NONE)
    }

    /** What [stop] discards — enough to put a dismissed audio queue back exactly as it was. */
    class QueueSnapshot internal constructor(
        internal val items: List<MediaItem>,
        internal val index: Int,
        internal val positionMs: Long,
        internal val playWhenReady: Boolean,
    )

    /** Captures the current queue so an undoable [stop] can be reversed; null when empty. */
    fun snapshotQueue(): QueueSnapshot? {
        val count = player.mediaItemCount
        if (count == 0) return null
        return QueueSnapshot(
            items = List(count) { player.getMediaItemAt(it) },
            index = player.currentMediaItemIndex,
            positionMs = player.currentPosition,
            playWhenReady = player.playWhenReady,
        )
    }

    /** Re-opens a [snapshotQueue] as audio, at the same track, position and play state. */
    fun restoreQueue(snapshot: QueueSnapshot) {
        handOver(null)
        ensureServiceRunning()
        resetDecoderNames()
        subtitleOffset.offsetUs = 0L
        player.setMediaItems(snapshot.items, snapshot.index, snapshot.positionMs)
        player.prepare()
        player.playWhenReady = snapshot.playWhenReady
        updateKind(PlaybackKind.AUDIO)
    }
}
