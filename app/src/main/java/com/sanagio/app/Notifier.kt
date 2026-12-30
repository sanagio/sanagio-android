package com.sanagio.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Base64
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/**
 * The app's own notifications. A web view has no push service and the app
 * brings no library for one, so nothing is pushed: the server keeps what
 * it would send to this phone (reminders, the daily routine, a helper's
 * result), and the app asks for it. It asks at the moments the server
 * names, the member's reminder times on this phone's clock, so a reminder
 * shows a minute or two after its time without a connection held open, on
 * a phone with or without Google's services.
 *
 * The app is known to the server by a key made here that never leaves the
 * app but in its own questions; the page that turns the notifications on
 * (the Reminders card, js/420-app-notify.js) posts the key's hash. Between
 * making the key and the server's first answer to it the key is pending.
 *
 * An alarm rings at the next moment (exact when Android lets the app, else
 * within some minutes, also while the phone sleeps); without a connection
 * then, a job waits for one. After a restart of the phone the alarm is set
 * again from what was kept.
 */
object Notifier {
    const val ACTION_WAKE = "com.sanagio.app.WAKE"
    const val EXTRA_AGAIN = "again"
    private const val JOB_ASK = 71

    enum class Outcome { OFF, DONE, GONE, UNREACHABLE }

    /** Whether the app's notifications are on, or about to be. */
    fun on(c: Context): Boolean = Store.notifyKey(c) != null || Store.notifyPending(c) != null

    /** Whether Android lets the app show notifications at all. */
    fun allowed(c: Context): Boolean = manager(c).areNotificationsEnabled()

    /** Whether Android lets the app ring on the minute; without it an alarm may come some minutes late. */
    fun exact(c: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    private fun manager(c: Context): NotificationManager = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /** Makes a key for the page to register and returns its hash. */
    fun newKey(c: Context): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val key = "fdn_" + Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        Store.setNotifyPending(c, key)
        return Wakes.hash(key)
    }

    /** Turns the app's notifications off on this phone: the key goes, and the alarm with it. */
    fun off(c: Context) {
        Store.setNotifyKey(c, null)
        Store.setNotifyPending(c, null)
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(alarm(c, false))
        (c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler).cancel(JOB_ASK)
    }

    private class Answer(val code: Int, val body: String)

    private fun ask(c: Context, key: String): Answer? {
        val server = Store.server(c)
        if (server.isEmpty()) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = URL("$server/api/v1/app/notices").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            // Short: an alarm gives the app some seconds, not more.
            conn.connectTimeout = 4_000
            conn.readTimeout = 4_000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer $key")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "FoodDiaryApp/${BuildConfig.VERSION_NAME} (notices)")
            val body = JSONObject().put("after", if (key == Store.notifyKey(c)) Store.notifyLast(c) else 0L).put("tz", Days.zone())
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val stream = if (code < 400) conn.inputStream else conn.errorStream
            Answer(code, stream?.bufferedReader()?.use { it.readText() } ?: "")
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private val lock = Any()

    /**
     * Asks the server what waits for this phone, shows it, and sets the
     * alarm for the next moment. It blocks: call it off the main thread.
     * again says this question is itself one the server asked to be asked
     * again, so its answer does not ask for another.
     */
    fun sync(c: Context, again: Boolean = false): Outcome = synchronized(lock) {
        val app = c.applicationContext
        // A key the server has not answered to yet is tried first: once it
        // answers, the page has posted it, and it is the app's key.
        Store.notifyPending(app)?.let { pending ->
            val a = ask(app, pending)
            when {
                a == null -> if (Store.notifyKey(app) == null) return@synchronized unreachable(app)
                a.code == 200 -> {
                    Store.setNotifyKey(app, pending)
                    Store.setNotifyPending(app, null)
                    return@synchronized taken(app, a.body, again)
                }
                // Never registered: the form was not sent, or refused.
                System.currentTimeMillis() - Store.notifyPendingAt(app) > 10 * 60_000L -> Store.setNotifyPending(app, null)
            }
        }
        val key = Store.notifyKey(app) ?: return@synchronized Outcome.OFF
        val a = ask(app, key) ?: return@synchronized unreachable(app)
        when (a.code) {
            200 -> taken(app, a.body, again)
            401 -> {
                // The member took this device away, or the server lost it.
                Store.setNotifyKey(app, null)
                if (Store.notifyPending(app) == null) off(app)
                Outcome.GONE
            }
            else -> unreachable(app)
        }
    }

    /** The same on a thread of its own. */
    fun syncSoon(c: Context) {
        val app = c.applicationContext
        if (!on(app)) return
        Thread { sync(app) }.start()
    }

    private fun unreachable(c: Context): Outcome {
        // The alarm for the next moment stands by what was kept, and a job
        // asks as soon as there is a connection.
        schedule(c, 0)
        val job = JobInfo.Builder(JOB_ASK, ComponentName(c, NotifyJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(30_000)
            .build()
        (c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler).schedule(job)
        return Outcome.UNREACHABLE
    }

    private fun taken(c: Context, body: String, again: Boolean): Outcome {
        var retry = 0L
        try {
            val o = JSONObject(body)
            val notices = o.optJSONArray("notices")
            var last = Store.notifyLast(c)
            val now = System.currentTimeMillis()
            if (notices != null) {
                channels(c)
                for (i in 0 until notices.length()) {
                    val n = notices.optJSONObject(i) ?: continue
                    val id = n.optLong("id")
                    if (id <= last) continue
                    last = id
                    val tag = n.optString("tag")
                    val at = Wakes.millis(n.optString("at"))
                    if (Wakes.fresh(now, at, tag)) show(c, id, n.optString("title"), n.optString("body"), n.optString("url"), tag, at ?: now)
                }
                Store.setNotifyLast(c, last)
            }
            val wake = o.optJSONArray("wake")
            val wakes = mutableListOf<Long>()
            if (wake != null) for (i in 0 until wake.length()) Wakes.millis(wake.optString(i))?.let(wakes::add)
            Store.setNotifyWakes(c, wakes)
            if (!again) retry = o.optLong("again", 0).coerceIn(0, 300) * 1000
        } catch (e: Exception) {
            // An answer that cannot be read changes nothing: the alarm stands by what was kept.
        }
        schedule(c, retry)
        return Outcome.DONE
    }

    private fun alarm(c: Context, again: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            c, 1,
            Intent(c, NotifyReceiver::class.java).setAction(ACTION_WAKE).putExtra(EXTRA_AGAIN, again),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /**
     * Sets the alarm at which the app asks next: after `soon` milliseconds
     * when the server asked to be asked again, else by the moments kept.
     * One alarm at a time: a new one takes the place of the last.
     */
    fun schedule(c: Context, soon: Long = 0) {
        if (!on(c)) return
        val now = System.currentTimeMillis()
        val at = if (soon > 0) now + soon else Wakes.next(now, Store.notifyWakes(c))
        val alarms = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = alarm(c, soon > 0)
        try {
            if (exact(c)) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            }
        } catch (e: SecurityException) {
            // The leave to ring on the minute went between asking and setting.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    private val channelNames = mapOf(
        "log" to R.string.channel_log, "routine" to R.string.channel_routine, "weight" to R.string.channel_weight,
        "symptoms" to R.string.channel_symptoms, "helper" to R.string.channel_helper, "other" to R.string.channel_other,
    )

    /** The channels, one a kind of notice, named in the phone's language; made again, they keep what the member set. */
    private fun channels(c: Context) {
        val nm = manager(c)
        for (id in Wakes.channels) {
            nm.createNotificationChannel(NotificationChannel(id, c.getString(channelNames.getValue(id)), NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    /** Shows a notice. One of a tag takes the place of the last of that tag; a tap opens the diary where the notice leads. */
    private fun show(c: Context, id: Long, title: String, body: String, url: String, tag: String, at: Long) {
        if (!allowed(c)) return
        val code = (id % Int.MAX_VALUE).toInt()
        val n = Notification.Builder(c, Wakes.channel(tag))
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(c.getColor(R.color.accent))
            .setContentTitle(title.ifEmpty { c.getString(R.string.app_name) })
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(Widgets.open(c, Wakes.page(url), 1000 + code))
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(at)
            .setCategory(if (tag.startsWith("reminder-")) Notification.CATEGORY_REMINDER else Notification.CATEGORY_STATUS)
            .build()
        try {
            if (tag.isEmpty()) manager(c).notify(code, n) else manager(c).notify(tag, 0, n)
        } catch (e: SecurityException) {
            // The leave to notify was taken away meanwhile.
        }
    }
}
