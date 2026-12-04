package com.devbytes.vixplayer.app.player.lyrics

/**
 * Reads LRC lyrics (and plain lyric text).
 *
 * - `[mm:ss.xx]`, `[mm:ss.x]`, `[mm:ss.xxx]`, `[mm:ss]` and `[mm:ss:xx]`; minutes may pass 59.
 * - Several time tags on one line repeat the line (a chorus written once).
 * - `[offset:+500]` shows every line 500 ms sooner (negative: later), as the format defines.
 * - Word timings of "enhanced" LRC (`<mm:ss.xx>`) are dropped; lines stay line-synced.
 * - Lines sharing a time (a translation under the original) become one two-line entry.
 * - ID tags (`[ar:]`, `[ti:]`, `[al:]`, `[by:]`, `[length:]`, …) are skipped.
 * - A timed line with no text is an instrumental break.
 *
 * Text with no time tags at all comes back as [Lyrics.Plain]; nothing usable → null.
 */
object LrcParser {

    /** More lines than any song has; a cap so a stray huge file can't flood the list. */
    const val MAX_LINES = 5_000

    private val TIME_TAG = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TAG = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
    private val OFFSET_TAG = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val ID_TAG = Regex(
        """^\[(ar|al|ti|au|by|length|re|ve|tool|la|lang|lr|id|#)\s*:.*]$""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(text: String): Lyrics? {
        val rows = text.removePrefix("﻿").split("\r\n", "\n", "\r")
        var offsetMs = 0L
        val timed = ArrayList<LyricLine>()
        val plain = ArrayList<String>()

        for (row in rows) {
            val line = row.trim()
            OFFSET_TAG.matchEntire(line)?.let { m ->
                offsetMs = m.groupValues[1].toLongOrNull() ?: 0L
                continue
            }
            var rest = line
            val times = ArrayList<Long>(1)
            while (true) {
                val m = TIME_TAG.find(rest) ?: break
                times += toMs(m)
                rest = rest.substring(m.range.last + 1).trimStart()
            }
            if (times.isNotEmpty()) {
                val words = rest.replace(WORD_TAG, "").replace(Regex("""\s{2,}"""), " ").trim()
                times.forEach { timed += LyricLine(it, words) }
                continue
            }
            if (ID_TAG.matches(line)) continue
            plain += row.trimEnd()
        }

        if (timed.any { it.text.isNotEmpty() }) {
            val shifted = timed
                .map { it.copy(timeMs = (it.timeMs - offsetMs).coerceAtLeast(0L)) }
                .sortedBy { it.timeMs } // stable: a translation stays under its original
            return Lyrics.Synced(mergeSameTime(shifted).take(MAX_LINES))
        }

        val body = plain.joinToString("\n").trim('\n', ' ', '\t')
        return if (body.isNotBlank()) Lyrics.Plain(body) else null
    }

    private fun toMs(m: MatchResult): Long {
        val minutes = m.groupValues[1].toLong()
        val seconds = m.groupValues[2].toLong()
        val fraction = m.groupValues[3]
        val fractionMs = when (fraction.length) {
            0 -> 0L
            1 -> fraction.toLong() * 100
            2 -> fraction.toLong() * 10
            else -> fraction.toLong()
        }
        return minutes * 60_000 + seconds * 1_000 + fractionMs
    }

    /** Joins lines with the same time; a break at the same time as words is dropped. */
    private fun mergeSameTime(lines: List<LyricLine>): List<LyricLine> {
        val out = ArrayList<LyricLine>(lines.size)
        for (line in lines) {
            val last = out.lastOrNull()
            if (last != null && last.timeMs == line.timeMs) {
                val text = listOf(last.text, line.text).filter { it.isNotEmpty() }.joinToString("\n")
                out[out.lastIndex] = last.copy(text = text)
            } else {
                out += line
            }
        }
        // Two breaks in a row say nothing more than one.
        return out.filterIndexed { i, line ->
            !(line.text.isEmpty() && i > 0 && out[i - 1].text.isEmpty())
        }
    }
}
