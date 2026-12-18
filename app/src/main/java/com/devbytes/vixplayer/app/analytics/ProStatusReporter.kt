package com.devbytes.vixplayer.app.analytics

import android.content.Context
import com.devbytes.vixplayer.app.BuildConfig
import com.devbytes.vixplayer.app.TvDevice
import com.devbytes.vixplayer.app.data.repository.ProRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What [ProStatusReporter] sends as the `pro_status` user property. */
enum class ProStatus(val value: String) {
    ACTIVE("active"), ENDED("ended"), NEVER("never"), NOT_OFFERED("not_offered");

    companion object {
        /** Pure, so it can be unit-tested: Pro until [proUntil], [rewardsEarned] ads watched so far. */
        fun of(offered: Boolean, proUntil: Long, rewardsEarned: Int, now: Long): ProStatus = when {
            !offered -> NOT_OFFERED
            proUntil > now -> ACTIVE
            rewardsEarned > 0 || proUntil > 0 -> ENDED
            else -> NEVER
        }
    }
}

/**
 * Keeps the Analytics user property `pro_status` in step with the Pro time bank, so reports can
 * compare Pro users with everyone else. Set at launch, whenever a reward is credited, and again
 * the moment Pro runs out while the app is open.
 */
@Singleton
class ProStatusReporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pro: ProRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false
    private var lastSent: ProStatus? = null

    fun start() {
        if (started) return
        started = true
        val offered = BuildConfig.HAS_ADS && !TvDevice.isTv(context)
        scope.launch {
            combine(pro.proUntil, pro.totalEarned) { until, earned -> until to earned }
                .collectLatest { (until, earned) ->
                    while (true) {
                        val now = System.currentTimeMillis()
                        val status = ProStatus.of(offered, until, earned, now)
                        if (status != lastSent) {
                            Analytics.setUserProperty(context, Analytics.PROP_PRO_STATUS, status.value)
                            lastSent = status
                        }
                        if (status != ProStatus.ACTIVE) break
                        delay(until - now + 1_000) // re-check just after it runs out
                    }
                }
        }
    }
}
