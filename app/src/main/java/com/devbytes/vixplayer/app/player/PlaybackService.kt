package com.devbytes.vixplayer.app.player

import android.app.PendingIntent
import android.graphics.Bitmap
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.CacheBitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import android.content.Intent
import androidx.media3.session.MediaSession
import com.devbytes.vixplayer.app.MainActivity
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Hosts the [MediaSession] so playback survives the Activity: rich notification,
 * lock-screen controls, Bluetooth and hardware media buttons.
 *
 * The session wraps the app-scoped [PlayerController.player] rather than creating its own,
 * so there is exactly one player and no state to synchronise between service and UI.
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject
    lateinit var controller: PlayerController

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val built = MediaSession.Builder(this, controller.player)
            // What a tap on the playback notification or lock-screen controls opens.
            .setSessionActivity(openNowPlayingIntent())
            // No artwork for a private file in the notification or on the lock screen.
            .setBitmapLoader(PrivateAwareBitmapLoader(CacheBitmapLoader(DataSourceBitmapLoader(this)), controller))
            .build()
        session = built
        // Register explicitly. The service's notification manager only observes sessions
        // that have been *added*, and `onGetSession` — which adds one implicitly — fires
        // only when a MediaController connects. This app deliberately connects none, so
        // without this the session existed but nothing ever posted a notification: no
        // lock-screen or Bluetooth surface either. Found on the first device run.
        addSession(built)
    }

    /** Brings VixPlay forward on what's playing (MainActivity → the nav graph decides where). */
    private fun openNowPlayingIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java)
            .setAction(ACTION_OPEN_NOW_PLAYING)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * The task was swiped away. If nothing is playing there's no reason to stay alive, so
     * free the decoders and stop — otherwise keep running so audio continues.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = controller.player
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            controller.stop()
            stopSelf()
        }
    }

    /** Loads artwork as usual, except while a private file plays: then there's none to show. */
    private class PrivateAwareBitmapLoader(
        private val delegate: BitmapLoader,
        private val controller: PlayerController,
    ) : BitmapLoader by delegate {
        override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? =
            if (controller.isPlayingPrivate()) {
                Futures.immediateFailedFuture(IllegalStateException("No artwork for private files"))
            } else {
                delegate.loadBitmapFromMetadata(metadata)
            }
    }

    companion object {
        /** Intent action for a tap on the playback notification. */
        const val ACTION_OPEN_NOW_PLAYING = "com.devbytes.vixplayer.app.action.OPEN_NOW_PLAYING"
    }

    override fun onDestroy() {
        // Release the session only. The player is an app-scoped singleton and must stay
        // usable if the user returns; the process going away is what actually frees it.
        session?.let {
            if (isSessionAdded(it)) removeSession(it)
            it.release()
        }
        session = null
        super.onDestroy()
    }
}
