package com.devbytes.vixplayer.app.player.lyrics

import java.nio.charset.Charset

/** Lyrics found in a song's tags, before they are read. Plain data so the rules test on the JVM. */
sealed interface EmbeddedCandidate {
    /** An ID3 `SYLT` frame's bytes (synced lyrics). */
    class Sylt(val data: ByteArray) : EmbeddedCandidate

    /** An ID3 `USLT` frame's bytes (lyrics text — often LRC pasted in by a tagger). */
    class Uslt(val data: ByteArray) : EmbeddedCandidate

    /** Text tags: Vorbis/FLAC/Opus `LYRICS`, MP4 `©lyr`, an ID3 `TXXX:LYRICS`. */
    class Text(val text: String) : EmbeddedCandidate
}

/**
 * Lyrics saved inside a song. Media3 hands the ID3 lyric frames over undecoded
 * (`BinaryFrame`), so their layout is read here:
 *
 * - `USLT`: encoding (1) · language (3) · descriptor, terminated · text.
 * - `SYLT`: encoding (1) · language (3) · time format (1) · content type (1) ·
 *   descriptor, terminated · then (text, terminated · time, 4 bytes big-endian) repeated.
 *   Only millisecond times (format 2) are used; MPEG-frame times need the frame rate.
 *
 * Encodings: 0 ISO-8859-1, 1 UTF-16 with BOM, 2 UTF-16BE, 3 UTF-8; the terminator is two
 * zero bytes for the UTF-16 ones.
 */
object EmbeddedLyrics {

    /** Synced lyrics beat plain ones; otherwise the tag order wins. */
    fun pick(candidates: List<EmbeddedCandidate>): Lyrics? {
        val read = candidates.mapNotNull { c ->
            when (c) {
                is EmbeddedCandidate.Sylt -> parseSylt(c.data)?.let { Lyrics.Synced(it) }
                is EmbeddedCandidate.Uslt -> parseUslt(c.data)?.let { LrcParser.parse(it) }
                is EmbeddedCandidate.Text -> LrcParser.parse(c.text)
            }
        }
        return read.firstOrNull { it is Lyrics.Synced } ?: read.firstOrNull()
    }

    fun parseUslt(data: ByteArray): String? {
        if (data.size < 5) return null
        val encoding = data[0].toInt()
        val descEnd = terminator(data, 4, encoding)
        if (descEnd < 0) return null
        val start = descEnd + terminatorSize(encoding)
        if (start > data.size) return null
        var end = data.size
        // Some taggers end the text with a terminator too.
        if (terminator(data, start, encoding) >= 0) end = terminator(data, start, encoding)
        return decode(data, start, end, encoding).takeIf { it.isNotBlank() }
    }

    fun parseSylt(data: ByteArray): List<LyricLine>? {
        if (data.size < 7) return null
        val encoding = data[0].toInt()
        val timeFormat = data[4].toInt()
        if (timeFormat != 2) return null
        val term = terminatorSize(encoding)
        val descEnd = terminator(data, 6, encoding)
        if (descEnd < 0) return null
        var pos = descEnd + term

        class Entry(val text: String, val timeMs: Long)
        val entries = ArrayList<Entry>()
        while (pos < data.size) {
            val end = terminator(data, pos, encoding)
            if (end < 0 || end + term + 4 > data.size) break
            val text = decode(data, pos, end, encoding)
            val t = end + term
            val time = ((data[t].toLong() and 0xFF) shl 24) or
                ((data[t + 1].toLong() and 0xFF) shl 16) or
                ((data[t + 2].toLong() and 0xFF) shl 8) or
                (data[t + 3].toLong() and 0xFF)
            entries += Entry(text, time)
            pos = t + 4
        }
        if (entries.isEmpty()) return null

        // Per-syllable SYLT marks each new line with a leading line break; join the rest.
        val syllables = entries.drop(1).any { it.text.startsWith("\n") || it.text.startsWith("\r") }
        val lines = ArrayList<LyricLine>()
        for (e in entries) {
            val startsLine = e.text.startsWith("\n") || e.text.startsWith("\r")
            val clean = e.text.trim('\n', '\r')
            if (syllables && !startsLine && lines.isNotEmpty()) {
                val last = lines.last()
                lines[lines.lastIndex] = last.copy(text = last.text + clean)
            } else {
                lines += LyricLine(e.timeMs, clean)
            }
        }
        val tidy = lines.map { it.copy(text = it.text.trim()) }.sortedBy { it.timeMs }
        return tidy.takeIf { l -> l.any { it.text.isNotEmpty() } }?.take(LrcParser.MAX_LINES)
    }

    private fun terminatorSize(encoding: Int) = if (encoding == 1 || encoding == 2) 2 else 1

    /** Index of the next terminator at or after [from], or -1. UTF-16 ones sit on even steps. */
    private fun terminator(data: ByteArray, from: Int, encoding: Int): Int {
        if (encoding == 1 || encoding == 2) {
            var i = from
            while (i + 1 < data.size) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
                i += 2
            }
            return -1
        }
        for (i in from until data.size) if (data[i] == 0.toByte()) return i
        return -1
    }

    private fun decode(data: ByteArray, from: Int, to: Int, encoding: Int): String {
        if (to <= from) return ""
        val charset: Charset = when (encoding) {
            1 -> Charsets.UTF_16 // reads the BOM; big-endian without one
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        return String(data, from, to - from, charset).removePrefix("﻿")
    }
}
