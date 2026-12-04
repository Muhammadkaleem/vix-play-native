package com.devbytes.vixplayer.app.player.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** ID3 lyric frames built by hand, as Media3 hands them over (the frame body, no header). */
class EmbeddedLyricsTest {

    private fun ByteArrayOutputStream.text(s: String, encoding: Int) {
        when (encoding) {
            0 -> { write(s.toByteArray(Charsets.ISO_8859_1)); write(0) }
            1 -> { write(byteArrayOf(0xFF.toByte(), 0xFE.toByte())); write(s.toByteArray(Charsets.UTF_16LE)); write(0); write(0) }
            2 -> { write(s.toByteArray(Charsets.UTF_16BE)); write(0); write(0) }
            else -> { write(s.toByteArray(Charsets.UTF_8)); write(0) }
        }
    }

    private fun ByteArrayOutputStream.time(ms: Long) {
        write(((ms shr 24) and 0xFF).toInt()); write(((ms shr 16) and 0xFF).toInt())
        write(((ms shr 8) and 0xFF).toInt()); write((ms and 0xFF).toInt())
    }

    private fun uslt(text: String, encoding: Int, terminated: Boolean = false): ByteArray =
        ByteArrayOutputStream().apply {
            write(encoding)
            write("eng".toByteArray())
            text("", encoding) // empty descriptor
            if (terminated) text(text, encoding) else {
                when (encoding) {
                    1 -> { write(byteArrayOf(0xFF.toByte(), 0xFE.toByte())); write(text.toByteArray(Charsets.UTF_16LE)) }
                    2 -> write(text.toByteArray(Charsets.UTF_16BE))
                    3 -> write(text.toByteArray(Charsets.UTF_8))
                    else -> write(text.toByteArray(Charsets.ISO_8859_1))
                }
            }
        }.toByteArray()

    private fun sylt(entries: List<Pair<String, Long>>, encoding: Int = 3, timeFormat: Int = 2): ByteArray =
        ByteArrayOutputStream().apply {
            write(encoding)
            write("eng".toByteArray())
            write(timeFormat)
            write(1) // content type: lyrics
            text("desc", encoding)
            for ((t, ms) in entries) { text(t, encoding); time(ms) }
        }.toByteArray()

    @Test
    fun usltInEveryEncoding() {
        val words = "First line\nSecond — line"
        assertEquals(words, EmbeddedLyrics.parseUslt(uslt(words, 3)))
        assertEquals(words, EmbeddedLyrics.parseUslt(uslt(words, 1)))
        assertEquals(words, EmbeddedLyrics.parseUslt(uslt(words, 2)))
        assertEquals("Café", EmbeddedLyrics.parseUslt(uslt("Café", 0)))
        assertEquals(words, EmbeddedLyrics.parseUslt(uslt(words, 1, terminated = true)))
    }

    @Test
    fun usltHoldingLrcIsSynced() {
        val lyrics = EmbeddedLyrics.pick(listOf(EmbeddedCandidate.Uslt(uslt("[00:01.00]One\n[00:02.00]Two", 3))))
        assertEquals(Lyrics.Synced(listOf(LyricLine(1_000, "One"), LyricLine(2_000, "Two"))), lyrics)
    }

    @Test
    fun syltLinesInMilliseconds() {
        val lines = EmbeddedLyrics.parseSylt(sylt(listOf("Hello" to 1_200L, "World" to 3_400L), encoding = 1))
        assertEquals(listOf(LyricLine(1_200, "Hello"), LyricLine(3_400, "World")), lines)
    }

    @Test
    fun syltSyllablesJoinIntoLines() {
        val lines = EmbeddedLyrics.parseSylt(
            sylt(listOf("Hel" to 1_000L, "lo " to 1_300L, "you" to 1_600L, "\nNext" to 4_000L, " line" to 4_500L)),
        )
        assertEquals(listOf(LyricLine(1_000, "Hello you"), LyricLine(4_000, "Next line")), lines)
    }

    @Test
    fun syltInMpegFramesIsSkipped() {
        assertNull(EmbeddedLyrics.parseSylt(sylt(listOf("Hello" to 10L), timeFormat = 1)))
    }

    @Test
    fun brokenFramesAreNull() {
        assertNull(EmbeddedLyrics.parseUslt(byteArrayOf(3, 'e'.code.toByte())))
        assertNull(EmbeddedLyrics.parseSylt(byteArrayOf(3, 1, 2, 3, 2, 1)))
        assertNull(EmbeddedLyrics.pick(emptyList()))
    }

    @Test
    fun syncedBeatsPlainWhicheverTagComesFirst() {
        val picked = EmbeddedLyrics.pick(
            listOf(
                EmbeddedCandidate.Uslt(uslt("Just words", 3)),
                EmbeddedCandidate.Sylt(sylt(listOf("Timed" to 500L))),
            ),
        )
        assertEquals(Lyrics.Synced(listOf(LyricLine(500, "Timed"))), picked)

        val plain = EmbeddedLyrics.pick(listOf(EmbeddedCandidate.Text("Vorbis words")))
        assertTrue(plain is Lyrics.Plain)
    }
}
