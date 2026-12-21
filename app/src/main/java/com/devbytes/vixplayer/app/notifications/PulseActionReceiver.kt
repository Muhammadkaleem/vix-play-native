package com.devbytes.vixplayer.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.devbytes.vixplayer.app.analytics.Analytics
import com.devbytes.vixplayer.app.data.repository.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The notification's "Turn off" action (master toggle off, work cancelled) and its dismissal (logged). */
@AndroidEntryPoint
class PulseActionReceiver : BroadcastReceiver() {

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var scheduler: PulseScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val trigger = intent.getStringExtra(PulseNotifier.EXTRA_TRIGGER)
        if (intent.action == PulseNotifier.ACTION_DISMISSED) {
            Analytics.log(context, Analytics.PULSE_NOTIFICATION, "action" to "dismissed", "trigger" to trigger)
            return
        }
        if (intent.action != PulseNotifier.ACTION_TURN_OFF) return
        Analytics.log(context, Analytics.PULSE_NOTIFICATION, "action" to "turned_off", "trigger" to trigger)
        // Dismiss the notification the user acted on right away.
        NotificationManagerCompat.from(context).cancel(PulseNotifier.NOTIFICATION_ID)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                settings.setPulseMaster(false)
                scheduler.cancel()
            } finally {
                pending.finish()
            }
        }
    }
}
