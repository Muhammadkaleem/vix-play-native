package com.devbytes.vixplayer.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.devbytes.vixplayer.app.data.db.AppDatabase
import com.devbytes.vixplayer.app.data.db.entity.Favorite
import com.devbytes.vixplayer.app.data.db.entity.PlaybackPosition
import com.devbytes.vixplayer.app.data.db.entity.Playlist
import com.devbytes.vixplayer.app.data.db.entity.PlaylistItem
import com.tencent.mmkv.MMKV
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * After a restore onto another phone, everything stored under a MediaStore id moves to the
 * file's new id — Room rows, MMKV keys, chosen lyrics — and what isn't there any more goes.
 * Ids that swap places mustn't overwrite each other.
 */
@RunWith(AndroidJUnit4::class)
class MediaIdRemapperTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: AppDatabase
    private lateinit var mmkv: MMKV
    private lateinit var lyricsDir: File

    @Before fun setUp() {
        MMKV.initialize(context)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        mmkv = MMKV.mmkvWithID("remap-test-${System.nanoTime()}")
        lyricsDir = File(context.cacheDir, "remap-test-lyrics-${System.nanoTime()}").apply { mkdirs() }
    }

    @After fun tearDown() {
        db.close()
        mmkv.clearAll()
        lyricsDir.deleteRecursively()
    }

    @Test fun everythingMovesToTheNewIds() = runBlocking {
        // Old ids 5 and 9 swap; 7 moves to 70; 8 is gone; 100 isn't in the plan and stays.
        val plan = mapOf(5L to 9L, 9L to 5L, 7L to 70L, 8L to null)
        db.playbackPositionDao().upsertAll(
            listOf(
                PlaybackPosition(5L, 5_000L, 1L),
                PlaybackPosition(9L, 9_000L, 2L),
                PlaybackPosition(8L, 8_000L, 3L),
                PlaybackPosition(100L, 100L, 4L),
            ),
        )
        db.favoriteDao().insertAll(listOf(Favorite(7L, 1L), Favorite(8L, 2L)))
        val playlistId = db.playlistDao().insertPlaylist(Playlist(name = "Mix", createdAt = 1L))
        db.playlistDao().insertItem(PlaylistItem(playlistId = playlistId, mediaStoreId = 7L, uri = "content://media/external/audio/media/7", title = "Seven", artist = "", position = 0))
        db.playlistDao().insertItem(PlaylistItem(playlistId = playlistId, mediaStoreId = 8L, uri = "content://media/external/audio/media/8", title = "Eight", artist = "", position = 1))
        mmkv.encode("pos_5", 5_000L)
        mmkv.encode("pos_9", 9_000L)
        mmkv.encode("suboff_7", 250L)
        mmkv.encode("extsubs_5", "[\"subs-five\"]")
        mmkv.encode("introauto_v2_8", "none")
        mmkv.encode("introscan_v4_Show|1", "5,7,9")
        mmkv.encode("creditsscan_v1_Show|1", "5,8")
        mmkv.encode("posurl_abc", 42L)
        File(lyricsDir, "5.lrc").writeText("five")
        File(lyricsDir, "9.lrc").writeText("nine")
        File(lyricsDir, "8.lrc").writeText("eight")

        val remapper = MediaIdRemapper(db, mmkv, lyricsDir)
        assertEquals(setOf(5L, 9L, 7L, 8L, 100L), remapper.collectRefs())
        val result = remapper.apply(plan)
        assertEquals(3, result.moved)
        assertEquals(1, result.dropped)

        val positions = db.playbackPositionDao().getAll().associateBy { it.mediaStoreId }
        assertEquals(5_000L, positions[9L]?.positionMs)
        assertEquals(9_000L, positions[5L]?.positionMs)
        assertEquals(100L, positions[100L]?.positionMs)
        assertNull(positions[8L])
        assertEquals(listOf(70L), db.favoriteDao().getAll().map { it.mediaStoreId })
        val items = db.playlistDao().itemsFor(playlistId)
        assertEquals(70L, items[0].mediaStoreId)
        assertEquals("content://media/external/audio/media/70", items[0].uri)
        assertEquals(-1L, items[1].mediaStoreId)
        assertEquals("Eight", items[1].title)

        assertEquals(5_000L, mmkv.decodeLong("pos_9", 0L))
        assertEquals(9_000L, mmkv.decodeLong("pos_5", 0L))
        assertEquals(250L, mmkv.decodeLong("suboff_70", 0L))
        assertFalse(mmkv.containsKey("suboff_7"))
        assertEquals("[\"subs-five\"]", mmkv.decodeString("extsubs_9"))
        assertFalse(mmkv.containsKey("extsubs_5"))
        assertFalse(mmkv.containsKey("introauto_v2_8"))
        assertEquals("9,70,5".split(',').map { it.toLong() }.sorted().joinToString(","), mmkv.decodeString("introscan_v4_Show|1"))
        assertFalse(mmkv.containsKey("creditsscan_v1_Show|1"))
        assertEquals(42L, mmkv.decodeLong("posurl_abc", 0L))

        assertEquals("five", File(lyricsDir, "9.lrc").readText())
        assertEquals("nine", File(lyricsDir, "5.lrc").readText())
        assertFalse(File(lyricsDir, "8.lrc").exists())
        assertTrue(lyricsDir.listFiles()!!.none { it.name.endsWith(".moving") })
    }

    @Test fun nothingChangesWhenEveryIdStays() = runBlocking {
        db.playbackPositionDao().upsertAll(listOf(PlaybackPosition(5L, 5_000L, 1L)))
        mmkv.encode("pos_5", 5_000L)
        val result = MediaIdRemapper(db, mmkv, lyricsDir).apply(mapOf(5L to 5L))
        assertEquals(0, result.moved)
        assertEquals(0, result.dropped)
        assertEquals(5_000L, db.playbackPositionDao().getAll().single().positionMs)
        assertEquals(5_000L, mmkv.decodeLong("pos_5", 0L))
    }
}
