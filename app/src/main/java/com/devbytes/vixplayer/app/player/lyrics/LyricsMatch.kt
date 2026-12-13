package com.devbytes.vixplayer.app.player.lyrics

import com.devbytes.vixplayer.app.ui.common.AppText
import com.devbytes.vixplayer.app.R
import java.text.Normalizer
import java.util.Locale

/**
 * Which lyrics file belongs to a song. A file matches when its name, without the
 * extension, is the song's file name (`Song.mp3` → `Song.lrc`) or "Artist - Title"
 * (`Daft Punk - Digital Love.lrc`). Case, accents' encoding, repeated spaces and the kind
 * of dash don't matter. `.lrc` beats `.txt` for the same name.
 */
object LyricsMatch {

    val EXTENSIONS = listOf("lrc", "txt")

    /** The names a lyrics file for this song may have, most specific first. */
    fun keysFor(songFileName: String?, artist: String?, title: String?): List<String> {
        val base = songFileName?.let { name ->
            if (name.contains('.')) name.substringBeforeLast('.') else name
        }
        val knownArtist = artist?.takeUnless { it.isBlank() || isUnknown(it) }
        val byTags = if (knownArtist != null && !title.isNullOrBlank()) "$knownArtist - $title" else null
        return listOfNotNull(base, byTags).map(::normalize).filter { it.isNotEmpty() }.distinct()
    }

    /** The key of a lyrics file's name, or null if it isn't a lyrics file. */
    fun keyOf(lyricsFileName: String): String? {
        if (!lyricsFileName.contains('.')) return null
        val ext = lyricsFileName.substringAfterLast('.').lowercase(Locale.ROOT)
        if (ext !in EXTENSIONS) return null
        return normalize(lyricsFileName.substringBeforeLast('.')).takeIf { it.isNotEmpty() }
    }

    /** Lower rank wins: `.lrc` before `.txt`. */
    fun rank(lyricsFileName: String): Int =
        EXTENSIONS.indexOf(lyricsFileName.substringAfterLast('.').lowercase(Locale.ROOT)).let {
            if (it < 0) Int.MAX_VALUE else it
        }

    /**
     * Picks the best file for [keys] out of [names]: the first key with a match, `.lrc`
     * over `.txt`. Returns the chosen name, or null.
     */
    fun best(keys: List<String>, names: Collection<String>): String? {
        val byKey = names.mapNotNull { n -> keyOf(n)?.let { it to n } }.groupBy({ it.first }, { it.second })
        for (key in keys) {
            val hits = byKey[key] ?: continue
            return hits.minByOrNull(::rank)
        }
        return null
    }

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFC)
            .replace('–', '-') // en dash
            .replace('—', '-') // em dash
            .replace('_', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
            .lowercase(Locale.ROOT)

    private fun isUnknown(artist: String) =
        artist.equals("<unknown>", ignoreCase = true) || artist.equals("Unknown artist", ignoreCase = true) ||
            artist == runCatching { AppText.get(R.string.unknown_artist) }.getOrNull()
}
