package com.devbytes.vixplayer.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

/**
 * Debug builds only: runs the Library Pulse check once, now, instead of waiting for the daily job
 * (WorkManager won't run a periodic job early, even when JobScheduler forces it).
 *
 * adb shell am broadcast -n com.devbytes.vixplayer.app/.notifications.PulseDebugReceiver
 */
class PulseDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<PulseWorker>().build())
    }
}
