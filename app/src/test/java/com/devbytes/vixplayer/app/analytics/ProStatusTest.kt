package com.devbytes.vixplayer.app.analytics

import org.junit.Assert.assertEquals
import org.junit.Test

class ProStatusTest {
    private val now = 1_000_000_000L

    @Test fun activeWhileTimeIsLeft() =
        assertEquals(ProStatus.ACTIVE, ProStatus.of(offered = true, proUntil = now + 60_000, rewardsEarned = 1, now = now))

    @Test fun endedOnceItRunsOut() =
        assertEquals(ProStatus.ENDED, ProStatus.of(offered = true, proUntil = now - 1, rewardsEarned = 2, now = now))

    @Test fun neverWithoutARewardedAd() =
        assertEquals(ProStatus.NEVER, ProStatus.of(offered = true, proUntil = 0, rewardsEarned = 0, now = now))

    @Test fun notOfferedOnAmazonOrTv() =
        assertEquals(ProStatus.NOT_OFFERED, ProStatus.of(offered = false, proUntil = now + 60_000, rewardsEarned = 3, now = now))
}
