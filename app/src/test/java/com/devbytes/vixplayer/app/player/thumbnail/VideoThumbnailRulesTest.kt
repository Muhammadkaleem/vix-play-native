package com.devbytes.vixplayer.app.player.thumbnail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class VideoThumbnailRulesTest {

    @Test
    fun `thumbnails are stored at one of three sizes`() {
        assertEquals(640, thumbnailLongEdge(null))
        assertEquals(320, thumbnailLongEdge(200))
        assertEquals(320, thumbnailLongEdge(320))
        assertEquals(640, thumbnailLongEdge(321))
        assertEquals(640, thumbnailLongEdge(640))
        assertEquals(1280, thumbnailLongEdge(1440))
    }

    @Test
    fun `frames shrink to the long edge and never grow`() {
        assertEquals(640 to 360, fitLongEdge(1920, 1080, 640))
        assertEquals(360 to 640, fitLongEdge(1080, 1920, 640))
        assertEquals(320 to 180, fitLongEdge(320, 180, 640))
        assertEquals(1 to 640, fitLongEdge(2, 4000, 640))
    }

    @Test
    fun `a changed file or another frame gets its own cache entry`() {
        val uri = "content://media/external/video/media/94"
        val base = thumbnailCacheKey(uri, "1000:17", 0.1, null, 640)
        assertEquals(base, thumbnailCacheKey(uri, "1000:17", 0.1, null, 640))
        assertNotEquals(base, thumbnailCacheKey(uri, "1001:18", 0.1, null, 640))
        assertNotEquals(base, thumbnailCacheKey(uri, "1000:17", 0.3, null, 640))
        assertNotEquals(base, thumbnailCacheKey(uri, "1000:17", 0.1, null, 1280))
        assertNotEquals(base, thumbnailCacheKey("content://media/external/video/media/95", "1000:17", 0.1, null, 640))
    }
}
