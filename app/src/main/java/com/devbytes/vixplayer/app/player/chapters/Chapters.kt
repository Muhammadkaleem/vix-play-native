package com.devbytes.vixplayer.app.player.chapters

import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.ui.common.AppText

/**
 * A chapter mark read from the video file itself (MKV `Chapters`, MP4 chapter track or Nero
 * `chpl`). Media3 1.6.1 exposes chapters only for MP3 (ID3 `CHAP`), so [ChapterReader] reads
 * them from the container directly.
 */
data class Chapter(val startMs: Long, val title: String)

/** More than this is a broken file, not a table of contents. */
internal const val MAX_CHAPTERS = 1_000

/**
 * Cleans what a parser found: sorted by start, one chapter per start time (the first title
 * wins), negative starts treated as 0, and a "Chapter N" title where the file has none.
 * A single chapter is no table of contents, so fewer than two give an empty list — the player
 * then shows nothing chapter-related at all.
 */
fun normalizeChapters(raw: List<Chapter>): List<Chapter> {
    val sorted = raw
        .take(MAX_CHAPTERS)
        .map { it.copy(startMs = it.startMs.coerceAtLeast(0L), title = it.title.trim()) }
        .sortedBy { it.startMs }
        .distinctBy { it.startMs }
    if (sorted.size < 2) return emptyList()
    return sorted.mapIndexed { i, c -> if (c.title.isEmpty()) c.copy(title = AppText.get(R.string.chapter, i + 1)) else c }
}

/** The chapters that start inside a [durationMs]-long video; all of them while it's unknown. */
fun List<Chapter>.within(durationMs: Long): List<Chapter> =
    if (durationMs <= 0L) this else filter { it.startMs < durationMs }

/**
 * The chapter playing at [positionMs]: the last one that has started. Before the first chapter
 * (a file whose first mark isn't at 0:00) there is none, so -1.
 */
fun List<Chapter>.indexAt(positionMs: Long): Int {
    var lo = 0
    var hi = size - 1
    var found = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (this[mid].startMs <= positionMs) {
            found = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return found
}

/** The title of the chapter at [positionMs], or null outside any chapter. */
fun List<Chapter>.titleAt(positionMs: Long): String? = getOrNull(indexAt(positionMs))?.title

/**
 * Where to take a chapter's thumbnail from: a few seconds in, since chapters often open on a
 * fade from black, but never inside the next chapter.
 */
fun List<Chapter>.thumbnailTimeMs(index: Int): Long {
    val start = this[index].startMs
    val next = getOrNull(index + 1)?.startMs ?: Long.MAX_VALUE
    return minOf(start + THUMBNAIL_LEAD_MS, (next - 1).coerceAtLeast(start))
}

private const val THUMBNAIL_LEAD_MS = 3_000L
