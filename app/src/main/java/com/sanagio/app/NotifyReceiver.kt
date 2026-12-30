package com.sanagio.app

import android.app.job.JobParameters
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * What wakes the app for its notifications (Notifier): its own alarm at
 * the next moment something may be due, the phone's start (alarms do not
 * outlive a restart), a new version of the app, a clock or time zone that
 * was changed, and Android's word that the app may or may no longer ring
 * on the minute. Each asks the server and sets the next alarm.
 */
class NotifyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (!Notifier.on(app)) return
        // The alarm first, from what is kept: it stands whatever comes of asking.
        if (intent.action != Notifier.ACTION_WAKE) Notifier.schedule(app)
        val again = intent.getBooleanExtra(Notifier.EXTRA_AGAIN, false)
        val pending = goAsync()
        Thread {
            try {
                Notifier.sync(app, again)
            } finally {
                pending.finish()
            }
        }.start()
    }
}

/** Asks once there is a connection again, after an alarm found none. */
class NotifyJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        Thread {
            val outcome = Notifier.sync(app)
            jobFinished(params, outcome == Notifier.Outcome.UNREACHABLE)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true
}
