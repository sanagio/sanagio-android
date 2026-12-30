package com.sanagio.app

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The diary's offline day page, for a web view. A browser gets that page
 * from the diary's service worker, which this app does not run (a page the
 * worker fetches goes out as a browser's, not as the app's). So the app
 * keeps the page itself: now and then, while a page of the server shows, it
 * fetches /offline and the files that page names (its stylesheet, scripts
 * and fonts) into its own storage, and when a page cannot be had it shows
 * the kept one in its place, at the address that failed, with the kept
 * files answered from storage.
 *
 * The page is the same for everybody and holds nothing of a diary; what it
 * draws is in the web view's own storage, put there by the diary's pages
 * (the server's js/185-offline-day.js). Another server's copy is never
 * shown: the copy says which server it is of.
 */
object Offline {
    private const val DIR = "offline"
    private const val PAGE = "page.html"
    private const val INDEX = "index.txt"
    private const val MAX_BYTES = 3 * 1024 * 1024
    private const val MAX_FILES = 40
    private const val EVERY_MS = 6 * 3600 * 1000L

    /** The files a page names: what is under /static/, by an address of the server itself. */
    private val named = Regex("(?:href|src)=\"(/static/[^\"<>\\s]{1,200})\"")

    @Volatile
    private var fetching = false

    private fun dir(c: Context): File = File(c.applicationContext.filesDir, DIR)

    /** The addresses of the files a page names, each once, in the page's order. */
    fun filesOf(html: String): List<String> {
        val out = LinkedHashSet<String>()
        for (m in named.findAll(html)) out.add(m.groupValues[1].replace("&amp;", "&"))
        return out.take(MAX_FILES)
    }

    /** What a kept file is, by the ending of its path. */
    fun typeOf(path: String): String {
        val name = path.substringBefore('?').substringAfterLast('/')
        return when (name.substringAfterLast('.', "").lowercase()) {
            "css" -> "text/css"
            "js" -> "application/javascript"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "woff2" -> "font/woff2"
            "woff" -> "font/woff"
            "json", "webmanifest" -> "application/json"
            else -> "application/octet-stream"
        }
    }

    /** The name a file is kept under: its address, hashed, so that no address names a place in the storage. */
    fun nameOf(path: String): String {
        val sum = MessageDigest.getInstance("SHA-256").digest(path.toByteArray())
        return sum.take(16).joinToString("") { "%02x".format(it) }
    }

    /** Whether a copy of this server's page is kept. */
    fun kept(c: Context, server: String): Boolean = page(c, server) != null

    /** The kept page of this server, null when there is none. */
    fun page(c: Context, server: String): String? {
        if (Store.offlineOf(c) != server) return null
        val f = File(dir(c), PAGE)
        return try {
            if (f.isFile) f.readText() else null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * A kept file for a request the kept page makes, null for anything that
     * is not kept: only GET, only this server, only what the page named.
     */
    fun file(c: Context, server: String, method: String, url: Uri): WebResourceResponse? {
        if (method != "GET" || Store.offlineOf(c) != server) return null
        val origin = url.scheme + "://" + url.encodedAuthority
        if (origin != server) return null
        val path = (url.encodedPath ?: return null) + (url.encodedQuery?.let { "?$it" } ?: "")
        if (!path.startsWith("/static/")) return null
        val d = dir(c)
        val listed = try {
            File(d, INDEX).readLines().contains(path)
        } catch (e: Exception) {
            false
        }
        if (!listed) return null
        val f = File(d, nameOf(path))
        if (!f.isFile) return null
        val type = typeOf(path)
        val text = type.startsWith("text/") || type == "application/javascript" || type == "application/json" || type == "image/svg+xml"
        return try {
            WebResourceResponse(type, if (text) "utf-8" else null, f.inputStream())
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Fetches the page and its files again when the copy is older than six
     * hours or of another server, on a thread of its own; cookies are the
     * web view's, so the page comes in the member's language. A fetch that
     * fails at any file leaves the copy that was there.
     */
    fun keepSoon(c: Context, server: String, agent: String, cookies: String?) {
        val app = c.applicationContext
        if (fetching) return
        if (Store.offlineOf(app) == server && System.currentTimeMillis() - Store.offlineAt(app) < EVERY_MS) return
        fetching = true
        Thread {
            try {
                keep(app, server, agent, cookies)
            } catch (e: Exception) {
                // No connection, a server that answers otherwise: the next page tries again.
            } finally {
                fetching = false
            }
        }.start()
    }

    private fun get(url: String, agent: String, cookies: String?): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", agent)
            if (!cookies.isNullOrEmpty()) conn.setRequestProperty("Cookie", cookies)
            if (conn.responseCode != 200) return null
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) return null
                }
            }
            out.toByteArray()
        } finally {
            conn?.disconnect()
        }
    }

    private fun keep(c: Context, server: String, agent: String, cookies: String?) {
        val html = get("$server/offline", agent, cookies) ?: return
        val text = String(html, Charsets.UTF_8)
        // The page the server means has the part the script fills; anything
        // else (a sign-in page, a proxy's page) is not kept.
        if (!text.contains("data-offline-day")) return
        val paths = filesOf(text)
        val fresh = File(c.cacheDir, "$DIR-new")
        fresh.deleteRecursively()
        if (!fresh.mkdirs()) return
        for (path in paths) {
            // A font the stylesheet would fetch later is not kept, and a
            // file that is missing only costs the page its looks; but the
            // stylesheet and the scripts must be there.
            val body = get(server + path, agent, null)
            if (body == null) {
                val type = typeOf(path)
                if (type == "text/css" || type == "application/javascript") {
                    fresh.deleteRecursively()
                    return
                }
                continue
            }
            File(fresh, nameOf(path)).writeBytes(body)
        }
        File(fresh, PAGE).writeBytes(html)
        File(fresh, INDEX).writeText(paths.joinToString("\n"))
        val d = dir(c)
        Store.setOffline(c, "", 0)
        d.deleteRecursively()
        if (!fresh.renameTo(d)) {
            fresh.copyRecursively(d, overwrite = true)
            fresh.deleteRecursively()
        }
        Store.setOffline(c, server, System.currentTimeMillis())
    }
}
