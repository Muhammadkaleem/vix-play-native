package com.devbytes.vixplayer.app.player.lyrics

import com.devbytes.vixplayer.app.testing.EnglishStrings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Line lookup, which source wins, file-name matching and the timing label. */
class LyricsRulesTest {
    init {
        EnglishStrings.install()
    }


    private val song = Lyrics.Synced(
        listOf(LyricLine(1_000, "a"), LyricLine(5_000, "b"), LyricLine(9_000, "c")),
    )

    @Test
    fun lineAtPosition() {
        assertEquals(-1, song.indexAt(999))
        assertEquals(0, song.indexAt(1_000))
        assertEquals(0, song.indexAt(4_999))
        assertEquals(1, song.indexAt(5_000))
        assertEquals(2, song.indexAt(60_000))
    }

    @Test
    fun offsetMovesTheLines() {
        // +500: lines show half a second later.
        assertEquals(0, song.indexAt(5_400, offsetMs = 500))
        assertEquals(1, song.indexAt(5_500, offsetMs = 500))
        // -500: sooner.
        assertEquals(1, song.indexAt(4_500, offsetMs = -500))
    }

    @Test
    fun chosenFileAlwaysWinsThenSyncedThenOrder() {
        val plain = Lyrics.Plain("words")
        val chosenPlain = FoundLyrics(plain, LyricsSource.CHOSEN)
        val besideSynced = FoundLyrics(song, LyricsSource.NEXT_TO_SONG)
        val embeddedSynced = FoundLyrics(song, LyricsSource.EMBEDDED)
        val besidePlain = FoundLyrics(plain, LyricsSource.NEXT_TO_SONG)
        val folderPlain = FoundLyrics(plain, LyricsSource.LYRICS_FOLDER)

        assertEquals(chosenPlain, pickLyrics(listOf(besideSynced, chosenPlain)))
        assertEquals(embeddedSynced, pickLyrics(listOf(besidePlain, embeddedSynced)))
        assertEquals(besidePlain, pickLyrics(listOf(folderPlain, besidePlain)))
        assertNull(pickLyrics(emptyList()))
    }

    @Test
    fun keysForASong() {
        assertEquals(
            listOf("01 digital love", "daft punk - digital love"),
            LyricsMatch.keysFor("01 Digital Love.mp3", "Daft Punk", "Digital Love"),
        )
        // MediaStore's "<unknown>" artist isn't a name.
        assertEquals(listOf("track"), LyricsMatch.keysFor("track.flac", "<unknown>", "Track"))
        assertEquals(listOf("a - b"), LyricsMatch.keysFor(null, "A", "B"))
    }

    @Test
    fun matchingIgnoresCaseSpacesAndDashKind() {
        val keys = LyricsMatch.keysFor("Song.mp3", "Daft Punk", "Digital Love")
        assertEquals("Daft  Punk – Digital Love.LRC", LyricsMatch.best(keys, listOf("Daft  Punk – Digital Love.LRC", "other.lrc")))
        assertNull(LyricsMatch.best(keys, listOf("Song.srt", "Song.mp3", "notes.txt")))
        assertNull(LyricsMatch.keyOf("Song"))
    }

    @Test
    fun songNameBeatsTagsAndLrcBeatsTxt() {
        val keys = LyricsMatch.keysFor("Song.mp3", "Artist", "Title")
        assertEquals("song.lrc", LyricsMatch.best(keys, listOf("Artist - Title.lrc", "song.txt", "song.lrc")))
        assertEquals("song.txt", LyricsMatch.best(keys, listOf("Artist - Title.lrc", "song.txt")))
    }

    @Test
    fun timingLabel() {
        assertEquals("In sync", formatLyricsOffset(0))
        assertEquals("0.3 s later", formatLyricsOffset(300))
        assertEquals("1.2 s sooner", formatLyricsOffset(-1_200))
        assertEquals("2 s later", formatLyricsOffset(2_000))
    }
}
