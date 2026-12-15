package com.devbytes.vixplayer.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateVaultLockoutTest {

    @Test
    fun `the first four wrong tries cost nothing, then the wait grows`() {
        for (n in 0..4) assertEquals(0L, pinLockoutMs(n))
        assertEquals(30_000L, pinLockoutMs(5))
        assertEquals(60_000L, pinLockoutMs(6))
        assertEquals(5 * 60_000L, pinLockoutMs(7))
        assertEquals(15 * 60_000L, pinLockoutMs(8))
        assertEquals(60 * 60_000L, pinLockoutMs(9))
        assertEquals(60 * 60_000L, pinLockoutMs(40))
    }

    @Test
    fun `a lockout runs out`() {
        val failedAt = 1_000_000L
        val until = failedAt + pinLockoutMs(5)
        assertEquals(30_000L, lockoutRemaining(failedAt, until, failedAt, 5))
        assertEquals(10_000L, lockoutRemaining(failedAt + 20_000, until, failedAt, 5))
        assertEquals(0L, lockoutRemaining(failedAt + 31_000, until, failedAt, 5))
    }

    @Test
    fun `setting the clock back restarts the wait`() {
        val failedAt = 1_000_000L
        val until = failedAt + pinLockoutMs(6)
        assertEquals(60_000L, lockoutRemaining(failedAt - 3_600_000, until, failedAt, 6))
    }

    @Test
    fun `no lockout below the free tries`() {
        assertEquals(0L, lockoutRemaining(5, 999_999, 0, 4))
    }

    @Test
    fun `only files inside the vault count as private`() {
        val dir = "/data/user/0/com.devbytes.vixplayer.app/files/private"
        assertTrue(isInsideDir("file://$dir/1700000000000_Holiday.mp4", dir))
        assertTrue(isInsideDir("file:$dir/clip%20one.mkv", dir))
        assertFalse(isInsideDir("file://$dir", dir))
        assertFalse(isInsideDir("file://$dir-other/a.mp4", dir))
        assertFalse(isInsideDir("file://$dir/../cache/a.mp4", dir))
        assertFalse(isInsideDir("content://media/external/video/media/12", dir))
        assertFalse(isInsideDir("https://example.com$dir/a.mp4", dir))
        assertFalse(isInsideDir(null, dir))
    }
}
