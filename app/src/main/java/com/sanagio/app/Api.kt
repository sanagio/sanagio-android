package com.sanagio.app

import android.content.Context
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The requests the widgets make of the server's API, with the token
 * the member gave the app on /app/connect. Both block: call them off the
 * main thread.
 */
object Api {
    private class Answer(val code: Int, val body: String)

    private fun call(c: Context, method: String, path: String, body: String?): Answer? {
        val server = Store.server(c)
        val token = Store.token(c)
        if (server.isEmpty() || token == null) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(server + path).openConnection() as HttpURLConnection
            conn.requestMethod = method
            conn.connectTimeout = 8_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "FoodDiaryApp/${BuildConfig.VERSION_NAME} (widgets)")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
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

    /** The day and the clock the request is made on, for the server. */
    private fun clock(): String = "?today=${Days.today()}&tz=${URLEncoder.encode(Days.zone(), "UTF-8")}"

    /** A token the server no longer knows is of no use: the widgets ask to connect again. */
    private fun dropIfRefused(c: Context, a: Answer) {
        if (a.code == 401 || (a.code == 403 && a.body.contains("token_has_no_key"))) Store.setToken(c, null)
    }

    /** Fetches today at a glance and keeps it. False when it could not be had. */
    fun refresh(c: Context): Boolean {
        val today = Days.today()
        val a = call(c, "GET", "/api/v1/days/$today/glance${clock()}", null) ?: return false
        dropIfRefused(c, a)
        if (a.code != 200 || Glance.parse(a.body) == null) return false
        Store.saveGlance(c, today, a.body)
        return true
    }

    /**
     * Ticks an item of the daily routine off at a moment (or takes the tick
     * back), or everything the moment still waits for when id is null. The
     * answer is the day's glance, which is kept.
     */
    fun tick(c: Context, slot: String, id: Long?, on: Boolean): Boolean {
        val today = Days.today()
        val body = JSONObject().put("slot", slot)
        if (id == null) body.put("all", true) else body.put("medication_id", id).put("on", on)
        val a = call(c, "POST", "/api/v1/days/$today/routine${clock()}", body.toString()) ?: return false
        dropIfRefused(c, a)
        if (a.code != 200 || Glance.parse(a.body) == null) return false
        Store.saveGlance(c, today, a.body)
        return true
    }

    /** Logs a drink of ml now. The kept glance takes the answer's new total. */
    fun drink(c: Context, ml: Int): Boolean {
        val today = Days.today()
        val body = JSONObject().put("ml", ml).put("time", Days.now()).toString()
        val a = call(c, "POST", "/api/v1/days/$today/drinks${clock()}", body) ?: return false
        dropIfRefused(c, a)
        if (a.code != 201) return false
        try {
            val drinks = JSONObject(a.body).optJSONObject("drinks")
            val kept = JSONObject(Store.glance(c, today) ?: "{\"totals\":[]}")
            if (drinks != null) {
                kept.put("drinks", drinks)
                Store.saveGlance(c, today, kept.toString())
            }
        } catch (e: Exception) {
            // The drink is logged; the next refresh brings the total.
        }
        return true
    }
}
