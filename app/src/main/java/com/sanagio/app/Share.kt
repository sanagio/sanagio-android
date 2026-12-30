package com.sanagio.app

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import java.net.HttpURLConnection
import java.net.URL

/**
 * Photos or a text for the diary, sent to the server's share target
 * (POST /share) as the signed-in member: the request carries the web view's
 * cookies. The server answers with where the page is that shows what
 * became of it, and with a notice for that page in a cookie, which goes
 * back into the web view.
 */
object Share {
    /** Sends and returns the address to show, or null when it could not be sent. */
    fun send(c: Context, server: String, agent: String, photos: List<Uri>, text: String?): String? {
        val boundary = "fooddiary" + System.nanoTime()
        var conn: HttpURLConnection? = null
        return try {
            conn = URL("$server/share").openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 120_000
            conn.doOutput = true
            conn.setChunkedStreamingMode(0)
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            conn.setRequestProperty("User-Agent", agent)
            // The server takes a form only from its own pages: this one is
            // the app's, sent in the member's name like the page would.
            conn.setRequestProperty("Origin", server)
            CookieManager.getInstance().getCookie(server)?.let { conn.setRequestProperty("Cookie", it) }
            conn.outputStream.use { out ->
                fun line(s: String) = out.write((s + "\r\n").toByteArray())
                if (!text.isNullOrBlank()) {
                    line("--$boundary")
                    line("Content-Disposition: form-data; name=\"text\"")
                    line("")
                    line(text)
                }
                photos.forEachIndexed { i, uri ->
                    val type = c.contentResolver.getType(uri) ?: "image/jpeg"
                    line("--$boundary")
                    line("Content-Disposition: form-data; name=\"photos\"; filename=\"photo-${i + 1}.${if (type.endsWith("png")) "png" else "jpg"}\"")
                    line("Content-Type: $type")
                    line("")
                    c.contentResolver.openInputStream(uri)?.use { it.copyTo(out) }
                    line("")
                }
                line("--$boundary--")
            }
            val code = conn.responseCode
            val cookies = CookieManager.getInstance()
            conn.headerFields.forEach { (name, values) ->
                if (name != null && name.equals("Set-Cookie", ignoreCase = true)) values.forEach { cookies.setCookie(server, it) }
            }
            val to = conn.getHeaderField("Location")
            when {
                code in 300..399 && to != null -> if (to.startsWith("/")) server + to else to
                else -> null
            }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
