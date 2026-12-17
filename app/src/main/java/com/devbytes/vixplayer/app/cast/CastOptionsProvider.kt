package com.devbytes.vixplayer.app.cast

import android.content.Context
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.google.android.gms.cast.framework.media.NotificationOptions
import com.devbytes.vixplayer.app.MainActivity

/**
 * Referenced from the manifest (`OPTIONS_PROVIDER_CLASS_NAME`). Uses Google's Default Media
 * Receiver, which needs no developer-console registration and plays the formats a Chromecast
 * decodes natively (H.264/VP8/VP9 + AAC/MP3/Opus/Vorbis/FLAC; HEVC/AV1 on newer devices).
 *
 * The Cast SDK's own notification and lock-screen controls are on: they run as a foreground
 * service while a session plays, which also keeps the app (and the phone's media server, for
 * files served from the phone) alive with the screen off. A tap opens the app.
 */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder()
            .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            // Session resume lets the SDK rejoin a running session after an app restart.
            .setResumeSavedSession(true)
            // Ending the session also stops the receiver app on the TV.
            .setStopReceiverApplicationWhenEndingSession(true)
            .setCastMediaOptions(
                CastMediaOptions.Builder()
                    .setNotificationOptions(
                        NotificationOptions.Builder()
                            .setTargetActivityClassName(MainActivity::class.java.name)
                            .build(),
                    )
                    .build(),
            )
            .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}
