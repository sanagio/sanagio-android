package com.sanagio.app

import android.content.Context
import android.content.SharedPreferences

/**
 * What the app keeps: the server it shows, the token its widgets read the
 * API with, and the last day at a glance it fetched. All of it in the app's
 * own storage, which other apps cannot read and which is kept out of
 * backups (the manifest).
 */
object Store {
    private fun prefs(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("fooddiary", Context.MODE_PRIVATE)

    /**
     * The server the app shows. A build with a server of its own
     * (BuildConfig.SERVER, every release build) shows that one and keeps
     * it, so that what an earlier version held for another address (its
     * token, its offline page) goes; a build without one shows what was
     * typed on the server screen, "" before that.
     */
    fun server(c: Context): String {
        val fixed = BuildConfig.SERVER
        if (fixed.isEmpty()) return prefs(c).getString("server", "") ?: ""
        setServer(c, fixed)
        return fixed
    }

    /** Whether the server can be chosen: only in a build without one of its own. */
    val serverChoice: Boolean get() = BuildConfig.SERVER.isEmpty()

    /** Another server is another diary: the token and what was fetched go. */
    fun setServer(c: Context, origin: String) {
        val p = prefs(c)
        if (p.getString("server", "") == origin) return
        p.edit().putString("server", origin).remove("token").remove("glance").remove("glance_date").remove("glance_at")
            .remove("notify_key").remove("notify_pending").remove("notify_pending_at").remove("notify_last").remove("notify_wakes")
            .remove("offline_of").remove("offline_at").apply()
    }

    /** The server whose offline day page the app keeps (Offline), "" when it keeps none. */
    fun offlineOf(c: Context): String = prefs(c).getString("offline_of", "") ?: ""

    /** When that page was fetched, in milliseconds. */
    fun offlineAt(c: Context): Long = prefs(c).getLong("offline_at", 0)

    fun setOffline(c: Context, server: String, at: Long) {
        prefs(c).edit().putString("offline_of", server).putLong("offline_at", at).apply()
    }

    /** The colour of the diary's pages as last seen, for the window before a page is there; null when never seen. */
    fun pageColour(c: Context): Int? = prefs(c).let { if (it.contains("page_colour")) it.getInt("page_colour", 0) else null }

    fun setPageColour(c: Context, argb: Int) {
        if (pageColour(c) != argb) prefs(c).edit().putInt("page_colour", argb).apply()
    }

    /** Whether the page that last showed had the member's tabs, so the bar stands from the start the next time. */
    fun tabsOn(c: Context): Boolean = prefs(c).getBoolean("tabs_on", false)

    fun setTabsOn(c: Context, on: Boolean) {
        if (tabsOn(c) != on) prefs(c).edit().putBoolean("tabs_on", on).apply()
    }

    /** The names of the tabs as the diary's pages last had them, in the member's language; empty when never seen. */
    fun tabNames(c: Context): List<String> = prefs(c).getString("tab_names", "")!!.split('\n').filter { it.isNotEmpty() }

    fun setTabNames(c: Context, names: List<String>) {
        prefs(c).edit().putString("tab_names", names.joinToString("\n")).apply()
    }

    /** The theme's colours the app's own bar is drawn in (Bars.PROBE), as last seen. */
    fun barColours(c: Context): Map<String, Int> =
        prefs(c).getString("bar_colours", "")!!.split('\n').mapNotNull { line ->
            val at = line.indexOf('=')
            val value = if (at > 0) line.substring(at + 1).toIntOrNull() else null
            if (value == null) null else line.substring(0, at) to value
        }.toMap()

    fun setBarColours(c: Context, colours: Map<String, Int>) {
        val text = colours.entries.sortedBy { it.key }.joinToString("\n") { it.key + "=" + it.value }
        if (prefs(c).getString("bar_colours", "") != text) prefs(c).edit().putString("bar_colours", text).apply()
    }

    // ---- Notifications (Notifier)

    /** The key the app asks the server for its notices with, null while notifications are off. */
    fun notifyKey(c: Context): String? = prefs(c).getString("notify_key", null)

    /**
     * A key the app just made, of which the server has not heard yet: the
     * page posts its hash, and the first answer to it makes it the key.
     */
    fun notifyPending(c: Context): String? = prefs(c).getString("notify_pending", null)

    fun notifyPendingAt(c: Context): Long = prefs(c).getLong("notify_pending_at", 0)

    fun setNotifyPending(c: Context, key: String?) {
        val e = prefs(c).edit()
        if (key == null) e.remove("notify_pending").remove("notify_pending_at") else e.putString("notify_pending", key).putLong("notify_pending_at", System.currentTimeMillis())
        e.apply()
    }

    /** The key the server answered to; null turns the app's notifications off and forgets what it knew of them. */
    fun setNotifyKey(c: Context, key: String?) {
        val e = prefs(c).edit()
        if (key == null) e.remove("notify_key").remove("notify_last").remove("notify_wakes") else e.putString("notify_key", key).remove("notify_last")
        e.apply()
    }

    /** The number of the last notice the app has shown, which it tells the server. */
    fun notifyLast(c: Context): Long = prefs(c).getLong("notify_last", 0)

    fun setNotifyLast(c: Context, id: Long) {
        prefs(c).edit().putLong("notify_last", id).apply()
    }

    /** The moments at which something may be due, as the server last said them (milliseconds). */
    fun notifyWakes(c: Context): List<Long> = prefs(c).getString("notify_wakes", "")!!.split(',').mapNotNull { it.toLongOrNull() }

    fun setNotifyWakes(c: Context, wakes: List<Long>) {
        prefs(c).edit().putString("notify_wakes", wakes.joinToString(",")).apply()
    }

    fun token(c: Context): String? = prefs(c).getString("token", null)

    fun setToken(c: Context, token: String?) {
        val e = prefs(c).edit()
        if (token == null) e.remove("token").remove("glance").remove("glance_date").remove("glance_at") else e.putString("token", token)
        e.apply()
    }

    /** The glance of a day as the server sent it, or null when that day's is not here. */
    fun glance(c: Context, date: String): String? {
        val p = prefs(c)
        return if (p.getString("glance_date", "") == date) p.getString("glance", null) else null
    }

    /** When the glance was fetched, in milliseconds; 0 for never. */
    fun glanceAt(c: Context): Long = prefs(c).getLong("glance_at", 0)

    /** Puts a glance in the place of the kept one without saying it was fetched now (a tick shown ahead of its answer, or taken back). */
    fun setGlance(c: Context, date: String, json: String) {
        if (prefs(c).getString("glance_date", "") == date) prefs(c).edit().putString("glance", json).apply()
    }

    fun saveGlance(c: Context, date: String, json: String) {
        prefs(c).edit().putString("glance", json).putString("glance_date", date).putLong("glance_at", System.currentTimeMillis()).apply()
    }
}
