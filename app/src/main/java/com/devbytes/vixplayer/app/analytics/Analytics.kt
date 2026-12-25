package com.devbytes.vixplayer.app.analytics

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.devbytes.vixplayer.app.BuildConfig
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Product-funnel events (playback, update prompt, review prompt, Pro offer). Ad-network events
 * live in [com.devbytes.vixplayer.app.ads.AdEvents]. Only store builds send them
 * (`BuildConfig.REPORTING_ENABLED`); every other build writes them to logcat instead (tag
 * `VixAnalytics`), so they can be checked on an emulator. A missing Play Services can never
 * crash a caller.
 */
object Analytics {

    fun log(context: Context, event: String, vararg params: Pair<String, Any?>) {
        if (!BuildConfig.REPORTING_ENABLED) Log.d(TAG, "$event ${params.joinToString { "${it.first}=${it.second}" }}")
        runCatching {
            FirebaseAnalytics.getInstance(context.applicationContext).logEvent(
                event,
                Bundle().apply {
                    params.forEach { (k, v) ->
                        when (v) {
                            is String -> putString(k, v)
                            is Int -> putLong(k, v.toLong())
                            is Long -> putLong(k, v)
                            is Boolean -> putString(k, v.toString())
                            null -> Unit
                            else -> putString(k, v.toString())
                        }
                    }
                },
            )
        }
    }

    /**
     * Sets an Analytics user property (sent with every later event, so reports can split users
     * by it). Same rules as [log]: only store builds send it; others write it to logcat.
     */
    fun setUserProperty(context: Context, name: String, value: String?) {
        if (!BuildConfig.REPORTING_ENABLED) Log.d(TAG, "user_property $name=$value")
        runCatching { FirebaseAnalytics.getInstance(context.applicationContext).setUserProperty(name, value) }
    }

    private const val TAG = "VixAnalytics"

    // ── Playback (PlaybackAnalytics) ────────────────────────────────────────
    /** A video file starts playing (once per file). source: library / other_app / stream / network_share; up_next: true/false. */
    const val VIDEO_START = "video_start"
    /** A video is watched to the end. source as above; via: end (the file ended) / credits (Next episode at the credits). */
    const val VIDEO_COMPLETE = "video_complete"

    // ── In-app update prompt ────────────────────────────────────────────────
    const val UPDATE_PROMPT_SHOWN = "update_prompt_shown"
    const val UPDATE_PROMPT_RESULT = "update_prompt_result"
    const val UPDATE_DOWNLOADED = "update_downloaded"
    const val UPDATE_INSTALL_STARTED = "update_install_started"

    // ── In-app review prompt ────────────────────────────────────────────────
    const val REVIEW_PROMPT_REQUESTED = "review_prompt_requested"
    const val REVIEW_FLOW_FINISHED = "review_flow_finished"
    /** "Rate VixPlay" in Settings opened the store listing. store: play / amazon; opened: true/false. */
    const val RATE_APP_TAPPED = "rate_app_tapped"

    // ── End-of-video Up Next ────────────────────────────────────────────────
    /** result: autoplay / play_next / pick / replay / cancel / not_now / close; episodic: true/false. */
    const val UP_NEXT_RESULT = "up_next_result"

    // ── Shows (Home shelf + Show screen) ────────────────────────────────────
    /** source: hero / episode; kind: start / resume / next / rewatch (the show's main action). */
    const val SHOW_PLAY = "show_play"
    /** source: button / auto. */
    const val INTRO_SKIP = "intro_skip"
    /** scope: show / episode / removed. */
    const val INTRO_MARKED = "intro_marked"
    const val CREDITS_MARKED = "credits_marked"
    const val SUBTITLE_DOWNLOADED = "subtitle_downloaded"
    /** source: list (the chapter list); chapters: how many the file has. */
    const val CHAPTER_JUMP = "chapter_jump"
    /** Lyrics view opened on a song with lyrics. type: synced / plain; source: chosen / next_to_song / lyrics_folder / embedded. */
    const val LYRICS_SHOWN = "lyrics_shown"
    /** action: chosen / removed / folder_set / folder_removed / line_tap. */
    const val LYRICS_ACTION = "lyrics_action"

    // ── Pro (rewarded ad-free) offer ────────────────────────────────────────
    const val PRO_CARD_VIEWED = "pro_card_viewed"
    /** The "VixPlay Pro" sheet that opens by itself on Home. action: shown / watch / dismissed. */
    const val PRO_LAUNCH_SHEET = "pro_launch_sheet"
    const val PRO_SUCCESS_SHOWN = "pro_success_shown"

    // ── First run and access (ui/common/MediaAccess) ─────────────────────────
    /** The first-launch "Find your videos" screen. action: shown / allow / not_now. */
    const val FIRST_RUN_INTRO = "first_run_intro"
    /** A media permission answer. type: video / audio; result: granted / limited / denied / settings; from: splash / home / video_tab / audio_tab. */
    const val MEDIA_ACCESS_RESULT = "media_access_result"
    /** Home had no videos to show. reason: no_access / limited / no_videos. */
    const val HOME_EMPTY = "home_empty"
    /** A button on the empty-state card (Home, or the Video tab with from=video_tab). reason: no_access / limited / no_videos; action: allow / settings / play_link / default_player. */
    const val HOME_GET_STARTED = "home_get_started"
    /** Home's "Play every video in VixPlay?" dialog. action: shown / set / not_now / dismissed; ask_number. */
    const val DEFAULT_PLAYER_PROMPT = "default_player_prompt"
    /**
     * Outcome of a "Set as default player" tap, logged when the user is back. result: default /
     * not_set / other_app / other_app_settings / already_default / chooser_failed; from: prompt /
     * settings / home_card / video_tab.
     */
    const val DEFAULT_PLAYER_RESULT = "default_player_result"
    /**
     * A Library Pulse notification. action: posted / opened / dismissed / turned_off; trigger:
     * resume / new_videos / digest; has_image (posted, opened); via: tap / resume_button (opened).
     */
    const val PULSE_NOTIFICATION = "pulse_notification"
    /** The notification permission answer. result: granted / denied; from: home / audio_player / background_setting. */
    const val NOTIFICATION_PERMISSION = "notification_permission"

    // ── User properties (register each in Analytics → Admin → Custom definitions) ─
    /** active (Pro now) / ended (had Pro, ran out) / never (never finished a rewarded ad) /
     *  not_offered (Amazon build or TV: no Pro). Kept current by ProStatusReporter. */
    const val PROP_PRO_STATUS = "pro_status"
}
