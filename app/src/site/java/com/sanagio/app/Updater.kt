package com.sanagio.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * A newer version of the app, from the website of the server the app shows:
 * the site carries the app's file with a note of its version beside it
 * (/site/app/android.json). The server says in the bell that there is one;
 * "Update now" on its page is a link the app takes itself, and then:
 * the note is read, the file fetched and held against the note's size and
 * checksum, and handed to Android's installer, which shows it to the member
 * and only takes a file signed with the key of the app that is installed.
 * That signature is what guards an update; the checksum catches a download
 * that broke on the way.
 */
object Updater {
    class Release(val code: Int, val name: String, val file: String, val sha256: String, val size: Long)



    private val fileName = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,80}\\.apk$")
    private val checksum = Regex("^[0-9a-f]{64}$")
    private const val MAX_BYTES = 200L * 1024 * 1024

    /** A note is taken when it names a version, a file of the folder (no path) and a checksum. */
    fun valid(code: Int, file: String, sha256: String, size: Long): Boolean =
        code > 0 && fileName.matches(file) && checksum.matches(sha256) && size in 1..MAX_BYTES


    private fun open(url: String, agent: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", agent)
        return conn
    }

    /** The site's note, or null when the site has none that can be taken. */
    private fun latest(server: String, agent: String): Release? {
        var conn: HttpURLConnection? = null
        return try {
            conn = open("$server/site/app/android.json", agent)
            if (conn.responseCode != 200) return null
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val r = Release(o.optInt("version_code"), o.optString("version_name"), o.optString("file"), o.optString("sha256"), o.optLong("size"))
            if (valid(r.code, r.file, r.sha256, r.size)) r else null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Looks for a newer version and fetches it. Blocks: call it off the main
     * thread. READY comes with the file, checked and ready to install.
     */
    fun fetch(c: Context, server: String, agent: String, have: Int): UpdateResult {
        val release = try {
            latest(server, agent)
        } catch (e: Exception) {
            return UpdateResult(UpdateOutcome.UNREACHABLE)
        } ?: return UpdateResult(UpdateOutcome.NONE)
        if (release.code <= have) return UpdateResult(UpdateOutcome.NEWEST)
        val dir = File(c.cacheDir, "update")
        dir.deleteRecursively()
        dir.mkdirs()
        val apk = File(dir, release.file)
        var conn: HttpURLConnection? = null
        try {
            conn = open("$server/site/app/${release.file}", agent)
            if (conn.responseCode != 200) return UpdateResult(UpdateOutcome.UNREACHABLE)
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            conn.inputStream.use { input ->
                apk.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > release.size) break
                        digest.update(buf, 0, n)
                        out.write(buf, 0, n)
                    }
                }
            }
            if (total != release.size || Bytes.hex(digest.digest()) != release.sha256) {
                apk.delete()
                return UpdateResult(UpdateOutcome.BROKEN)
            }
            return UpdateResult(UpdateOutcome.READY, apk)
        } catch (e: Exception) {
            apk.delete()
            return UpdateResult(UpdateOutcome.UNREACHABLE)
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Hands a fetched file to Android's installer. The installer answers the
     * Receiver below: with a screen for the member to confirm, or, once
     * the app has updated itself before, on a recent Android, with the
     * update done.
     */
    fun install(c: Context, apk: File) {
        val installer = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(c.packageName)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("app", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // The system fills in what became of it, so the intent has to be one it may change.
            val answer = PendingIntent.getBroadcast(
                c, id,
                Intent(c, Receiver::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(answer.intentSender)
        }
    }

    /** What Android's installer says of an update the app handed it. */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    // Android's own screen that asks the member; the intent
                    // comes from the system, in an answer no other app can send
                    // (the receiver is not exported).
                    val confirm = if (Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                PackageInstaller.STATUS_SUCCESS -> Unit
                else -> {
                    val why = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: status.toString()
                    Toast.makeText(c, c.getString(R.string.update_not_installed, why), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
