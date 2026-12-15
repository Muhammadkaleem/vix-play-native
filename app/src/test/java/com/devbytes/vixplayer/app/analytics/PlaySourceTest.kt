package com.devbytes.vixplayer.app.analytics

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaySourceTest {

    @Test fun libraryFilesAreLibrary() {
        assertEquals("library", playSource("content://media/external/video/media/42", fromAnotherApp = false))
        assertEquals("library", playSource("file:///storage/emulated/0/Movies/a.mp4", fromAnotherApp = false))
    }

    @Test fun anythingAnotherAppOpenedIsOtherApp() {
        assertEquals("other_app", playSource("content://com.whatsapp.provider.media/item/1", fromAnotherApp = true))
        assertEquals("other_app", playSource("content://media/external/video/media/42", fromAnotherApp = true))
        assertEquals("other_app", playSource("https://example.com/v.mp4", fromAnotherApp = true))
    }

    @Test fun streamsAndSharesByScheme() {
        assertEquals("stream", playSource("https://example.com/live.m3u8", fromAnotherApp = false))
        assertEquals("stream", playSource("HTTP://example.com/a.mp4", fromAnotherApp = false))
        assertEquals("stream", playSource("rtsp://cam.local/stream", fromAnotherApp = false))
        assertEquals("network_share", playSource("smb://user:pass@nas/share/a.mkv", fromAnotherApp = false))
        assertEquals("network_share", playSource("ftp://nas/a.mkv", fromAnotherApp = false))
    }

    @Test fun oddInputFallsBackToLibrary() {
        assertEquals("library", playSource("", fromAnotherApp = false))
        assertEquals("library", playSource("/sdcard/a.mp4", fromAnotherApp = false))
    }
}
