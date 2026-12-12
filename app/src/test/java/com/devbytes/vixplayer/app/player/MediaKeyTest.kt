package com.devbytes.vixplayer.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaKeyTest {

    @Test fun onlyMediaStoreUrisHaveAnId() {
        assertEquals(1000000072L, MediaKey.mediaStoreIdOf("content://media/external/video/media/1000000072"))
        assertEquals(42L, MediaKey.mediaStoreIdOf("content://media/external_primary/audio/media/42"))
    }

    @Test fun aStreamEndingInANumberIsNotALocalVideo() {
        assertNull(MediaKey.mediaStoreIdOf("https://cdn.example.com/videos/1234"))
        assertNull(MediaKey.mediaStoreIdOf("content://com.android.providers.downloads.documents/document/1234"))
        assertNull(MediaKey.mediaStoreIdOf("smb://nas/share/Movies/1917"))
        assertNull(MediaKey.mediaStoreIdOf("file:///sdcard/Movies/42"))
        assertNull(MediaKey.mediaStoreIdOf("not a uri at all"))
    }

    @Test fun streamKeysAreStableDistinctAndHideCredentials() {
        val a = MediaKey.streamKeyOf("smb://user:secret@nas/share/a.mkv")
        assertEquals(a, MediaKey.streamKeyOf("smb://user:secret@nas/share/a.mkv"))
        assertNotEquals(a, MediaKey.streamKeyOf("smb://user:secret@nas/share/b.mkv"))
        assertEquals(32, a.length)
        assertTrue(!a.contains("secret"))
    }
}
