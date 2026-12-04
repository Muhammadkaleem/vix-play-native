package com.devbytes.vixplayer.app.player.lyrics

import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.Tracks
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.flac.VorbisComment

/**
 * Collects the lyric tags Media3 found in the playing song's audio track:
 * - MP3 (ID3): `SYLT` and `USLT` arrive undecoded as `BinaryFrame`s; a `TXXX` frame
 *   described "LYRICS" as text.
 * - FLAC / Ogg / Opus: Vorbis comments `LYRICS`, `UNSYNCEDLYRICS`, `SYNCEDLYRICS`.
 * - MP4 / M4A: `©lyr`, which Media3 reports as a text frame with id `USLT`.
 *
 * Media3 itself shows none of these: `MediaMetadata` has no lyrics field.
 */
object EmbeddedLyricsReader {

    private val TEXT_KEYS = setOf("LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCEDLYRICS", "SYNCED LYRICS")

    fun candidates(tracks: Tracks): List<EmbeddedCandidate> {
        val out = ArrayList<EmbeddedCandidate>()
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (i in 0 until group.length) {
                group.getTrackFormat(i).metadata?.let { out += candidates(it) }
            }
            if (out.isNotEmpty()) break
        }
        return out
    }

    fun candidates(metadata: Metadata): List<EmbeddedCandidate> {
        val out = ArrayList<EmbeddedCandidate>()
        for (i in 0 until metadata.length()) {
            when (val entry = metadata[i]) {
                is BinaryFrame -> when (entry.id) {
                    "SYLT" -> out += EmbeddedCandidate.Sylt(entry.data)
                    "USLT" -> out += EmbeddedCandidate.Uslt(entry.data)
                }
                is TextInformationFrame -> {
                    val isLyrics = entry.id == "USLT" ||
                        (entry.id == "TXXX" && entry.description?.uppercase() in TEXT_KEYS)
                    if (isLyrics) {
                        entry.values.joinToString("\n").takeIf { it.isNotBlank() }
                            ?.let { out += EmbeddedCandidate.Text(it) }
                    }
                }
                is VorbisComment -> if (entry.key.uppercase() in TEXT_KEYS && entry.value.isNotBlank()) {
                    out += EmbeddedCandidate.Text(entry.value)
                }
            }
        }
        return out
    }
}
