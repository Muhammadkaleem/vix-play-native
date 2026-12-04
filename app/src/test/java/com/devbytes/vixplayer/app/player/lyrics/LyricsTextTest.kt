package com.devbytes.vixplayer.app.player.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsTextTest {

    private val text = "[00:01.00]Café — naïve"

    @Test
    fun utf8WithAndWithoutBom() {
        assertEquals(text, LyricsText.decode(text.toByteArray(Charsets.UTF_8)))
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertEquals(text, LyricsText.decode(bom + text.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun utf16WithBom() {
        val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)
        assertEquals(text, LyricsText.decode(le))
        assertEquals(text, LyricsText.decode(be))
    }

    @Test
    fun utf16WithoutBom() {
        val plain = "[00:01.00]Hello there\n[00:02.00]General"
        assertEquals(plain, LyricsText.decode(plain.toByteArray(Charsets.UTF_16LE)))
        assertEquals(plain, LyricsText.decode(plain.toByteArray(Charsets.UTF_16BE)))
    }

    @Test
    fun olderWesternFilesAreWindows1252() {
        val latin = "[00:01.00]Café “quoted”"
        val bytes = latin.toByteArray(charset("windows-1252"))
        assertEquals(latin, LyricsText.decode(bytes))
    }

    @Test
    fun binaryFilesAreNotLyrics() {
        val random = java.util.Random(7)
        val noise = ByteArray(8_000).also { random.nextBytes(it) }
        // An MP3-ish file: an ID3 header, padding, then noise.
        val mp3 = "ID3".toByteArray() + ByteArray(200) + noise
        assertEquals(null, LyricsText.parseFile(noise))
        assertEquals(null, LyricsText.parseFile(mp3))
        assertEquals(
            Lyrics.Synced(listOf(LyricLine(1_000, "Café — naïve"))),
            LyricsText.parseFile(text.toByteArray(Charsets.UTF_8)),
        )
    }
}
