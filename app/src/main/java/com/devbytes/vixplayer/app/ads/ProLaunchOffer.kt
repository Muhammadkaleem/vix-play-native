package com.devbytes.vixplayer.app.ads

import com.devbytes.vixplayer.app.data.repository.ProRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides when the "VixPlay Pro" sheet opens by itself on Home: at most once per session, when
 * [AdFrequencyPolicy.offersProSheet] allows it, never to Pro and only where a rewarded ad can
 * actually be requested (consent resolved, not TV, not the Amazon build).
 */
@Singleton
class ProLaunchOffer @Inject constructor(
    private val config: AdConfigProvider,
    private val store: AdFrequencyStore,
    private val ads: AdsController,
    private val pro: ProRepository,
) {
    /** The session last decided for, so coming back to Home in the same session never asks again. */
    @Volatile private var decidedSession = -1

    /** Called when Home is on screen. True means: open the sheet now (and it's recorded as shown). */
    suspend fun shouldOffer(now: Long): Boolean {
        val state = store.proSheetState()
        if (state.sessionCount == decidedSession) return false
        decidedSession = state.sessionCount
        if (!AdFrequencyPolicy.offersProSheet(now, state, config.current())) return false
        if (pro.isProActive.first()) return false
        // Consent is resolved shortly after launch; an offer whose ad can't load would only annoy.
        withTimeoutOrNull(CONSENT_WAIT_MS) { ads.adsAllowed.first { it } } ?: return false
        store.recordProSheetShown(now)
        return true
    }

    /** The sheet closed: [watched] when the viewer tapped Watch ad, false when they dismissed it. */
    suspend fun onClosed(watched: Boolean) = store.recordProSheetResult(watched)

    private companion object {
        const val CONSENT_WAIT_MS = 7_000L
    }
}
