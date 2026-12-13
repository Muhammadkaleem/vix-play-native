package com.devbytes.vixplayer.app.player.lyrics

import com.devbytes.vixplayer.app.ui.common.AppText
import com.devbytes.vixplayer.app.R
import androidx.annotation.StringRes
import kotlin.math.abs

/** One line of synced lyrics. [text] is empty for an instrumental break. */
data class LyricLine(val timeMs: Long, val text: String)

sealed interface Lyrics {

    /** Lines sorted by time. At least one has text. */
    data class Synced(val lines: List<LyricLine>) : Lyrics {

        /**
         * Index of the line on screen at [positionMs], or -1 before the first line.
         * [offsetMs] moves every line: positive shows the lyrics later, negative sooner.
         */
        fun indexAt(positionMs: Long, offsetMs: Long = 0L): Int {
            val target = positionMs - offsetMs
            var lo = 0
            var hi = lines.lastIndex
            var found = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (lines[mid].timeMs <= target) {
                    found = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            return found
        }
    }

    /** Lyrics without timings: shown as a page of text. */
    data class Plain(val text: String) : Lyrics
}

/** Where the lyrics were found, in the order they are looked for. */
enum class LyricsSource(@StringRes private val labelRes: Int) {
    CHOSEN(R.string.chosen_file),
    NEXT_TO_SONG(R.string.file_next_to_the_song),
    LYRICS_FOLDER(R.string.lyrics_folder),
    EMBEDDED(R.string.saved_in_the_song),
    ;

    val label: String get() = AppText.get(labelRes)
}

data class FoundLyrics(val lyrics: Lyrics, val source: LyricsSource)

/**
 * A file the user chose for the song always wins. Otherwise synced lyrics beat plain text
 * wherever they come from (a song often carries plain lyrics in its tags while a `.lrc`
 * beside it has the timings), and among equals the earlier source wins.
 */
fun pickLyrics(found: List<FoundLyrics>): FoundLyrics? {
    val ordered = found.sortedBy { it.source.ordinal }
    ordered.firstOrNull { it.source == LyricsSource.CHOSEN }?.let { return it }
    return ordered.firstOrNull { it.lyrics is Lyrics.Synced } ?: ordered.firstOrNull()
}

/** Timing step in the player: one tap moves the lyrics this far, a long press [LYRICS_OFFSET_STEP_COARSE_MS]. */
const val LYRICS_OFFSET_STEP_MS = 100L
const val LYRICS_OFFSET_STEP_COARSE_MS = 1_000L
const val LYRICS_OFFSET_LIMIT_MS = 30_000L

/** "In sync", "+0.3 s later", "1.2 s sooner". */
fun formatLyricsOffset(offsetMs: Long): String {
    if (offsetMs == 0L) return AppText.get(R.string.in_sync)
    val seconds = abs(offsetMs) / 1000.0
    val amount = if (seconds % 1.0 == 0.0) "${seconds.toLong()} s" else "%.1f s".format(java.util.Locale.US, seconds)
    return if (offsetMs > 0) AppText.get(R.string.later, amount) else AppText.get(R.string.sooner, amount)
}

/** Lyric text size in the player. */
enum class LyricsTextSize(@StringRes private val labelRes: Int, val sp: Int) {
    SMALL(R.string.small, 18),
    MEDIUM(R.string.medium, 22),
    LARGE(R.string.large, 28),
    ;

    val label: String get() = AppText.get(labelRes)
}

/** The Lyrics settings, read together. */
data class LyricsSettings(
    /** Adds the lyrics button to the music player and looks lyrics up. */
    val enabled: Boolean = true,
    /** Open the lyrics view by itself when a song has synced lyrics. */
    val autoOpen: Boolean = false,
    val textSize: LyricsTextSize = LyricsTextSize.MEDIUM,
    /** Keep the screen on while lyrics are on screen and the music plays. */
    val keepScreenOn: Boolean = true,
    /** A folder of `.lrc` files the user picked (a storage-access tree URI), or null. */
    val folderUri: String? = null,
    val folderName: String? = null,
)
