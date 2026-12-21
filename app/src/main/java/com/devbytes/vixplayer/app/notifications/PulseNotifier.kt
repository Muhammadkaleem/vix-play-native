package com.devbytes.vixplayer.app.notifications

import com.devbytes.vixplayer.app.ui.common.AppText
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.devbytes.vixplayer.app.MainActivity
import com.devbytes.vixplayer.app.R
import com.devbytes.vixplayer.app.analytics.Analytics
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Owns the `pulse` channel and turns a resolved [PulseNotification] into a posted notification. */
@Singleton
class PulseNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Whether the app may post at all (system-level toggle / channel not blocked). */
    fun notificationsEnabled(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, AppText.get(R.string.library_updates), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = AppText.get(R.string.reminders_to_resume_new_videos_and_your_weekly_r)
                },
            )
        }
    }

    /**
     * Posts [notification]; call off the main thread (a resume reminder decodes a video frame).
     * Logs `pulse_notification` action=posted; the tap, Resume button, dismissal and Turn off
     * are logged where they arrive (MainActivity, [PulseActionReceiver]).
     */
    fun post(notification: PulseNotification) {
        if (!notificationsEnabled()) return
        ensureChannel()
        val trigger = notification.trigger.name.lowercase()
        // The video's frame where it was left: what the user was watching, not just its name.
        val frame = notification.playUri?.let { uri ->
            notification.framePositionMs?.let { frameAt(Uri.parse(uri), it) }
        }

        // Content tap → MainActivity. A play URI deep-links into the player (auto-resumes);
        // otherwise it opens the library home. FROM_PULSE tells the graph to keep home beneath.
        fun openIntent(via: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_FROM_PULSE, true)
                putExtra(EXTRA_TRIGGER, trigger)
                putExtra(EXTRA_VIA, via)
                putExtra(EXTRA_HAS_IMAGE, frame != null)
                notification.playUri?.let { putExtra(EXTRA_PLAY_URI, it) }
            }
            return PendingIntent.getActivity(
                context, requestCode, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val contentPi = openIntent("tap", notification.trigger.ordinal)

        // Swiped away: logged, nothing else.
        val dismissIntent = Intent(context, PulseActionReceiver::class.java).apply {
            action = ACTION_DISMISSED
            putExtra(EXTRA_TRIGGER, trigger)
        }
        val dismissPi = PendingIntent.getBroadcast(
            context, 1, dismissIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        // "Turn off" → flips the master toggle off and cancels the schedule.
        val offIntent = Intent(context, PulseActionReceiver::class.java).apply {
            action = ACTION_TURN_OFF
            putExtra(EXTRA_TRIGGER, trigger)
        }
        val offPi = PendingIntent.getBroadcast(
            context, 0, offIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(notification.title)
            .setContentText(notification.text)
            .setContentIntent(contentPi)
            .setDeleteIntent(dismissPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        if (frame != null) {
            // Collapsed: the frame as a thumbnail beside the text. Expanded: the frame large.
            builder.setLargeIcon(frame)
                .setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(frame)
                        .bigLargeIcon(null as Bitmap?)
                        .setSummaryText(notification.text),
                )
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(notification.text))
        }
        if (notification.playUri != null) {
            builder.addAction(0, AppText.get(R.string.resume), openIntent("resume_button", 10 + notification.trigger.ordinal))
        }
        val built = builder.addAction(0, AppText.get(R.string.turn_off), offPi).build()

        // One live Pulse notification at a time — a new one replaces the old.
        val posted = runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, built) }.isSuccess
        if (posted) {
            Analytics.log(
                context,
                Analytics.PULSE_NOTIFICATION,
                "action" to "posted",
                "trigger" to trigger,
                "has_image" to (frame != null).toString(),
            )
        }
    }

    /** The frame at [positionMs], about 640 px wide, or null when the file can't be read. */
    private fun frameAt(uri: Uri, positionMs: Long): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val us = positionMs * 1000
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 640, 640)
            } else {
                retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } finally {
            retriever.release()
        }
    }.getOrNull()

    companion object {
        const val CHANNEL_ID = "pulse"
        const val NOTIFICATION_ID = 4201
        const val ACTION_TURN_OFF = "com.devbytes.vixplayer.app.PULSE_TURN_OFF"
        const val EXTRA_PLAY_URI = "com.devbytes.vixplayer.app.EXTRA_PLAY_URI"
        const val EXTRA_FROM_PULSE = "com.devbytes.vixplayer.app.EXTRA_FROM_PULSE"
        const val ACTION_DISMISSED = "com.devbytes.vixplayer.app.PULSE_DISMISSED"
        const val EXTRA_TRIGGER = "com.devbytes.vixplayer.app.EXTRA_PULSE_TRIGGER"
        const val EXTRA_VIA = "com.devbytes.vixplayer.app.EXTRA_PULSE_VIA"
        const val EXTRA_HAS_IMAGE = "com.devbytes.vixplayer.app.EXTRA_PULSE_HAS_IMAGE"
    }
}
