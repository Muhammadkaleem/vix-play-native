package com.devbytes.vixplayer.app.cast

import org.junit.Assert.assertEquals
import org.junit.Test

class CastMediaTest {

    @Test
    fun `web links go to the receiver as they are`() {
        assertEquals(
            CastPlan.Direct("https://example.com/live/master.m3u8", "application/x-mpegURL"),
            CastMedia.plan("https://example.com/live/master.m3u8", null, isPrivate = false),
        )
        assertEquals(
            CastPlan.Direct("http://nas.local/films/movie.mp4?token=1", "video/mp4"),
            CastMedia.plan("http://nas.local/films/movie.mp4?token=1", null, isPrivate = false),
        )
    }

    @Test
    fun `files only the phone can read are served by the phone`() {
        assertEquals(
            CastPlan.Served("content://media/external/video/media/42", "video/x-matroska"),
            CastMedia.plan("content://media/external/video/media/42", "video/x-matroska", isPrivate = false),
        )
        assertEquals(
            CastPlan.Served("smb://192.168.1.5/share/Show/S01E01.mkv", "video/x-matroska"),
            CastMedia.plan("smb://192.168.1.5/share/Show/S01E01.mkv", null, isPrivate = false),
        )
        assertEquals(CastPlan.Served("ftp://box/a.webm", "video/webm"), CastMedia.plan("ftp://box/a.webm", null, false))
        assertEquals(CastPlan.Served("file:///sdcard/Movies/a.mp4", "video/mp4"), CastMedia.plan("file:///sdcard/Movies/a.mp4", null, false))
    }

    @Test
    fun `private videos and rtsp are refused`() {
        assertEquals(
            CastPlan.Refused(CastPlan.Reason.PRIVATE),
            CastMedia.plan("file:///data/user/0/app/files/private/a.mp4", null, isPrivate = true),
        )
        assertEquals(
            CastPlan.Refused(CastPlan.Reason.UNSUPPORTED_SCHEME),
            CastMedia.plan("rtsp://camera.local/stream", null, isPrivate = false),
        )
    }

    @Test
    fun `the system's type wins, then the extension, then mp4`() {
        assertEquals("video/webm", CastMedia.mimeFor("content://x/1", "video/webm"))
        // A vague or non-media type from a provider is ignored.
        assertEquals("video/x-matroska", CastMedia.mimeFor("content://x/Film.MKV", "application/octet-stream"))
        assertEquals("video/mp4", CastMedia.mimeFor("content://x/1", "video/*"))
        assertEquals("video/mp4", CastMedia.mimeFor("content://media/external/video/media/7", null))
        assertEquals("application/dash+xml", CastMedia.mimeFor("https://cdn/x/manifest.mpd#t=10", null))
        assertEquals("video/x-msvideo", CastMedia.mimeFor("smb://h/s/old.avi", null))
    }

    @Test
    fun `extension ignores query, fragment and dots in folders`() {
        assertEquals("mp4", CastMedia.extensionOf("https://a.b/c.d/movie.MP4?x=y.z#t"))
        assertEquals("", CastMedia.extensionOf("https://a.b/c.d/stream"))
    }
}
