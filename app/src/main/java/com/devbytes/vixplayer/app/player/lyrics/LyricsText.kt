package com.devbytes.vixplayer.app.player.lyrics

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Turns a lyrics file's bytes into text. LRC files carry no declared encoding: newer ones
 * are UTF-8 (sometimes with a BOM), Windows tools wrote UTF-16 with a BOM, and older
 * Western files are Windows-1252. A byte-order mark decides; otherwise UTF-8 if the bytes
 * are valid UTF-8, UTF-16 if every other byte is zero, else Windows-1252.
 */
object LyricsText {

    /** Lyrics files are a few kilobytes; anything bigger isn't one. */
    const val MAX_BYTES = 512 * 1024

    fun decode(bytes: ByteArray): String {
        val b = bytes
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) {
            return String(b, 3, b.size - 3, Charsets.UTF_8)
        }
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) {
            return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        }
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) {
            return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        }
        utf16WithoutBom(b)?.let { return String(b, it) }
        val strict = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            strict.decode(ByteBuffer.wrap(b)).toString()
        } catch (_: CharacterCodingException) {
            String(b, windows1252())
        }
    }

    /**
     * Reads a lyrics file: decodes it and parses it, or null if it isn't text (a song,
     * a picture) or holds no lyrics.
     */
    fun parseFile(bytes: ByteArray): Lyrics? {
        val text = decode(bytes)
        return if (isText(text)) LrcParser.parse(text) else null
    }

    /** Binary data decodes to control characters and replacement marks; text has almost none. */
    fun isText(text: String): Boolean {
        if (text.isEmpty()) return false
        val sample = text.take(4_000)
        val odd = sample.count { c ->
            c == '\uFFFD' || (c.isISOControl() && c != '\n' && c != '\r' && c != '\t')
        }
        return odd <= sample.length / 50
    }

    /** Latin text in UTF-16 has a zero in every other byte; ASCII or UTF-8 never does. */
    private fun utf16WithoutBom(b: ByteArray): Charset? {
        if (b.size < 8) return null
        val sample = minOf(b.size, 400) and 1.inv()
        var evenZeros = 0
        var oddZeros = 0
        for (i in 0 until sample) {
            if (b[i] == 0.toByte()) if (i % 2 == 0) evenZeros++ else oddZeros++
        }
        val pairs = sample / 2
        return when {
            oddZeros > pairs * 0.4 && evenZeros < pairs * 0.1 -> Charsets.UTF_16LE
            evenZeros > pairs * 0.4 && oddZeros < pairs * 0.1 -> Charsets.UTF_16BE
            else -> null
        }
    }

    private fun windows1252(): Charset =
        runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)
}
