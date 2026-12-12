package com.devbytes.vixplayer.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateVaultRulesTest {

    private val mb = 1024L * 1024

    @Test fun aFileFitsOnlyWithRoomToSpare() {
        assertTrue(hasRoomFor(usable = 2_000 * mb, size = 1_000 * mb))
        assertTrue(hasRoomFor(usable = 1_500 * mb, size = 1_000 * mb)) // exactly the spare left
        assertFalse(hasRoomFor(usable = 1_400 * mb, size = 1_000 * mb))
        assertFalse(hasRoomFor(usable = 100 * mb, size = 0))
    }

    @Test fun theFolderIsReadFromThePath() {
        assertEquals("Movies/Trips", relativeFolderOf("/storage/emulated/0/Movies/Trips/a.mp4"))
        assertEquals("DCIM/Camera", relativeFolderOf("/storage/emulated/10/DCIM/Camera/VID_1.mp4"))
        assertEquals("Download", relativeFolderOf("/storage/1A2B-3C4D/Download/b.mkv"))
        assertNull(relativeFolderOf("/storage/emulated/0/c.mp4"))
        assertNull(relativeFolderOf("relative.mp4"))
    }

    @Test fun videosGoBackWhereMediaStoreAllowsElseToMovies() {
        assertEquals("Movies/Trips/", restoreFolder("Movies/Trips"))
        assertEquals("DCIM/Camera/", restoreFolder("DCIM/Camera"))
        assertEquals("Pictures/Screen recordings/", restoreFolder("Pictures/Screen recordings"))
        assertEquals("Movies/", restoreFolder("Download"))
        assertEquals("Movies/", restoreFolder("Android/media/com.whatsapp/WhatsApp/Media"))
        assertEquals("Movies/", restoreFolder(null))
    }

    @Test fun theTypeComesFromTheExtension() {
        assertEquals("video/x-matroska", mimeFromName("Show.S01E01.MKV"))
        assertEquals("video/webm", mimeFromName("clip.webm"))
        assertEquals("video/mp4", mimeFromName("clip.mp4"))
        assertEquals("video/mp4", mimeFromName("no-extension"))
    }
}
