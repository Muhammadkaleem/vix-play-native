package com.devbytes.vixplayer.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaIdRemapTest {
    private val video = 3
    private val audio = 2

    private fun print(folder: String, name: String, size: Long, type: Int = video) = MediaPrint(type, folder, name, size)

    @Test
    fun `files are found again by folder, name and size`() {
        val prints = mapOf(
            10L to print("Movies/Shows", "E01.mkv", 1000),
            11L to print("Movies/Shows", "E02.mkv", 2000),
            12L to print("Music", "song.mp3", 300, audio),
        )
        val device = listOf(
            7L to print("Movies/Shows", "E02.mkv", 2000),
            10L to print("Music", "song.mp3", 300, audio),
            44L to print("Movies/Shows", "E01.mkv", 1000),
        )
        val plan = planRemap(listOf(10L, 11L, 12L), prints, device)
        assertEquals(44L, plan[10L])
        assertEquals(7L, plan[11L])
        assertEquals(10L, plan[12L])
    }

    @Test
    fun `a file in another folder is found by name and size if it is the only one`() {
        val prints = mapOf(1L to print("DCIM/Camera", "clip.mp4", 555))
        assertEquals(9L, planRemap(listOf(1L), prints, listOf(9L to print("Movies", "clip.mp4", 555)))[1L])
        // Two candidates: can't tell which, so neither.
        val two = listOf(9L to print("Movies", "clip.mp4", 555), 8L to print("Download", "clip.mp4", 555))
        assertNull(planRemap(listOf(1L), prints, two)[1L])
    }

    @Test
    fun `missing files, unknown prints and other types map to nothing`() {
        val prints = mapOf(1L to print("Movies", "a.mp4", 1), 2L to print("Music", "a.mp4", 1, audio))
        val device = listOf(5L to print("Movies", "b.mp4", 1))
        val plan = planRemap(listOf(1L, 2L, 3L), prints, device)
        assertNull(plan[1L])
        assertNull(plan[2L])
        assertNull(plan[3L])
        assertEquals(setOf(1L, 2L, 3L), plan.keys)
    }

    @Test
    fun `a new id is handed out once, exact matches first`() {
        val prints = mapOf(
            1L to print("Old", "x.mp4", 10),
            2L to print("Movies", "x.mp4", 10),
        )
        val device = listOf(30L to print("Movies", "x.mp4", 10))
        val plan = planRemap(listOf(1L, 2L), prints, device)
        assertEquals(30L, plan[2L])
        assertNull(plan[1L])
    }

    @Test
    fun `prints survive encoding, names with bars included`() {
        val p = MediaPrint(3, "Movies/A|B", "x|y.mkv", 123456789L)
        assertEquals(p, MediaPrint.decode(p.encode()))
        val simple = MediaPrint(2, "Music/Album", "Track 01.flac", 42L)
        assertEquals(simple, MediaPrint.decode(simple.encode()))
        assertNull(MediaPrint.decode("garbage"))
    }

    @Test
    fun `scan markers move with their episodes or go`() {
        val mapping = mapOf(3L to 30L, 1L to 10L, 2L to null)
        assertEquals("10,30", remapIdList("1,3", mapping))
        assertNull(remapIdList("1,2,3", mapping))
        assertNull(remapIdList("1,x", mapping))
    }

    @Test
    fun `playlist uris get the new id`() {
        assertEquals("content://media/external/audio/media/77", replaceTrailingId("content://media/external/audio/media/12", 77))
        assertEquals("file:///sdcard/a.mp3", replaceTrailingId("file:///sdcard/a.mp3", 77))
    }

    @Test
    fun `only id keys are read as ids`() {
        assertEquals("pos_" to 12L, MediaIdRemapper.idKeyOf("pos_12"))
        assertEquals("introauto_v2_" to 5L, MediaIdRemapper.idKeyOf("introauto_v2_5"))
        assertNull(MediaIdRemapper.idKeyOf("posurl_ab12"))
        assertNull(MediaIdRemapper.idKeyOf("creditsshow_Harbour Lights"))
        assertEquals(42L, MediaIdRemapper.lyricsIdOf("42.lrc"))
        assertNull(MediaIdRemapper.lyricsIdOf("42.lrc.moving"))
    }
}
