package com.devbytes.vixplayer.app.ads

import android.app.Activity
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Exposes ad readiness and the interstitial hooks to the Compose tree. */
@HiltViewModel
class AdsViewModel @Inject constructor(
    private val controller: AdsController,
    private val interstitials: InterstitialAdManager,
    private val config: AdConfigProvider,
    private val events: AdEvents,
) : ViewModel() {
    /**
     * Ads are shown only when the user is NOT currently Pro (and not remotely disabled).
     * A rewarded-ad grant flips Pro on, which drops this to false live — every banner/native
     * host reads it, so ads vanish at once (and return at expiry).
     */
    val adsEnabled: StateFlow<Boolean> = controller.adsEnabled

    val canRequestAds: StateFlow<Boolean> = controller.canRequestAds

    fun adConfig(): AdConfig = config.current()

    /** Whether Settings must offer "Privacy & ad choices" (EEA/UK/CH consent regions). */
    val privacyOptionsRequired: StateFlow<Boolean> = controller.privacyOptionsRequired

    fun showPrivacyOptions(activity: Activity) = controller.showPrivacyOptions(activity)

    /** The video player route was entered. */
    fun onPlayerEntered() = interstitials.onPlayerEntered()

    /** The next player visit was opened by another app (its exit must not show an ad). */
    fun markExternalPlayerVisit() = interstitials.markExternalVisit()

    /** The video player route was left for a library screen — a natural break. [onNoAd] runs
     *  once it's clear no interstitial is on screen for this exit. */
    fun onPlayerExited(activity: Activity, onNoAd: () -> Unit = {}) = interstitials.onPlayerExit(activity, onNoAd)

    /** Fires when an interstitial just closed and "go ad-free" should be offered. */
    val adFreeOffers: Flow<Unit> = interstitials.adFreeOffers

    /** The user's answer to that offer, for the funnel. */
    fun onAdFreeOffer(accepted: Boolean) = events.adFreePrompt(if (accepted) "accepted" else "dismissed")

    /** Warm an interstitial while browsing, so a later break never waits. */
    fun preloadInterstitial() = interstitials.preloadIfEligible()
}
