package com.sanagio.app

import java.net.URI

/** The address of a diary's server as a member types it. */
object Address {
    /**
     * The origin of what was typed ("https://diary.example", no path and no
     * slash at the end), or null when it names no server. A name without a
     * scheme is taken as https; http is kept when typed, for a server at
     * home.
     */
    fun normalise(typed: String): String? {
        var s = typed.trim()
        if (s.isEmpty()) return null
        if (!s.contains("://")) s = "https://$s"
        val uri = try {
            URI(s)
        } catch (e: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https" && scheme != "http") return null
        val host = uri.host?.lowercase() ?: return null
        if (host.isEmpty() || uri.userInfo != null) return null
        val port = if (uri.port > 0 && !(scheme == "https" && uri.port == 443) && !(scheme == "http" && uri.port == 80)) ":${uri.port}" else ""
        val name = if (host.contains(":")) "[$host]" else host
        return "$scheme://$name$port"
    }

    /** Whether a page's address lies on the server (its origin, exactly). */
    fun onServer(server: String, url: String?): Boolean {
        if (server.isEmpty() || url == null) return false
        return url == server || url.startsWith("$server/") || url.startsWith("$server?") || url.startsWith("$server#")
    }

    /**
     * Where the app goes for one of its own links ("fooddiary:/quick/add"):
     * the path on the server, or null for a link that is no page (the
     * camera, the server screen) or no path of ours.
     */
    fun pageOf(link: String?): String? {
        if (link == null || !link.startsWith("fooddiary:/")) return null
        val path = link.removePrefix("fooddiary:")
        if (path.startsWith("//") || path == SNAP || path == SERVER || path == UPDATE) return null
        return path
    }

    const val SNAP = "/snap"
    const val SERVER = "/server"
    const val UPDATE = "/update"
    const val CONNECT = "/app/connect"
}
