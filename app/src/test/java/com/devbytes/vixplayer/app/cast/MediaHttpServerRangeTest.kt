package com.devbytes.vixplayer.app.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaHttpServerRangeTest {
    private fun range(header: String, total: Long) = MediaHttpServer.parseRange(header, total)

    @Test
    fun `open and closed ranges`() {
        assertEquals(0L to 999L, range("bytes=0-", 1000))
        assertEquals(100L to 199L, range("bytes=100-199", 1000))
        // An end past the file is clamped to its last byte.
        assertEquals(900L to 999L, range("bytes=900-5000", 1000))
    }

    @Test
    fun `unknown length needs an end`() {
        assertEquals(10L to 20L, range("bytes=10-20", -1))
        assertNull(range("bytes=10-", -1))
    }

    @Test
    fun `forms the server doesn't serve`() {
        assertNull(range("bytes=0-1,5-6", 1000))
        assertNull(range("bytes=-500", 1000))
        assertNull(range("items=0-1", 1000))
        assertNull(range("bytes=1000-", 1000))
        assertNull(range("bytes=50-10", 1000))
    }
}
