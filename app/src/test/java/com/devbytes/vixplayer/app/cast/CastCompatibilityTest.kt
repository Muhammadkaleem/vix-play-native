package com.devbytes.vixplayer.app.cast

import com.devbytes.vixplayer.app.testing.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Test

class CastCompatibilityTest {
    init {
        EnglishStrings.install()
    }

    @Test
    fun `h264 with aac in mp4 plays`() {
        assertEquals(CastVerdict(CastSupport.OK), CastCompatibility.check("video/avc", "audio/mp4a-latm", "video/mp4"))
    }

    @Test
    fun `hevc and dolby audio warn`() {
        val hevc = CastCompatibility.check("video/hevc", "audio/mp4a-latm", "video/mp4")
        assertEquals(CastSupport.WARN, hevc.support)
        assertEquals("HEVC video needs a newer Chromecast (Ultra / Google TV)", hevc.reason)
        assertEquals(CastSupport.WARN, CastCompatibility.check("video/avc", "audio/eac3", "video/mp4").support)
    }

    @Test
    fun `codecs a chromecast can't decode are refused`() {
        val mpeg2 = CastCompatibility.check("video/mpeg2", "audio/mpeg", "video/mp2t")
        assertEquals(CastSupport.INCOMPATIBLE, mpeg2.support)
        assertEquals("Chromecast can't play MPEG-2 video", mpeg2.reason)
        assertEquals(CastSupport.INCOMPATIBLE, CastCompatibility.check("video/avc", "audio/vnd.dts", null).support)
    }

    @Test
    fun `containers decide too`() {
        val avi = CastCompatibility.check("video/avc", "audio/mpeg", "video/x-msvideo")
        assertEquals(CastSupport.INCOMPATIBLE, avi.support)
        assertEquals("Chromecast can't play AVI files", avi.reason)
        val mkv = CastCompatibility.check("video/avc", "audio/mp4a-latm", "video/x-matroska")
        assertEquals(CastSupport.WARN, mkv.support)
        assertEquals("Some Chromecasts can't open MKV files", mkv.reason)
        // A codec problem is reported before the container's maybe.
        assertEquals(CastSupport.INCOMPATIBLE, CastCompatibility.check("video/wvc1", null, "video/x-matroska").support)
    }

    @Test
    fun `audio only and unknown container are judged by codec`() {
        assertEquals(CastSupport.OK, CastCompatibility.check(null, "audio/flac", null).support)
    }
}
