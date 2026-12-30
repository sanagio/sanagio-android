package com.sanagio.app

/**
 * The tabs of the app's own bar: the five of the website's bar, each with
 * a page of its own that is kept while another tab shows, so a tab comes
 * back at once and where it was left.
 */
object Tabs {
    /** Where each tab starts, in the order of the bar. */
    val paths = listOf("/", "/history", "/foods", "/trends", "/settings")

    const val TODAY = 0

    /** The path of an address ("https://diary.example/foods?q=x#top" gives "/foods"), "" for none. */
    fun pathOf(url: String?): String {
        if (url == null) return ""
        val afterScheme = url.indexOf("://")
        val from = if (afterScheme < 0) 0 else url.indexOf('/', afterScheme + 3)
        if (from < 0) return "/"
        var end = url.length
        for (ch in charArrayOf('?', '#')) {
            val at = url.indexOf(ch, from)
            if (at in 0 until end) end = at
        }
        return url.substring(from, end).ifEmpty { "/" }
    }

    /**
     * The tab an address is the start of: its path is exactly that tab's,
     * so "/foods?find=x" is Foods and "/foods/12" is a page inside whatever
     * tab it was opened in. -1 for none.
     */
    fun startOf(url: String?): Int = paths.indexOf(pathOf(url))

    /** Today's tab also starts at the page of a day: "/" leads there. */
    fun atStart(tab: Int, url: String?): Boolean {
        val path = pathOf(url)
        return path == paths[tab] || (tab == TODAY && path.startsWith("/day/") && path.count { it == '/' } == 2)
    }

    /**
     * Whether a tab shows what a tap on it is meant to bring. For Today's
     * tab that is today itself: on the page of another day a tap leads
     * back to today (Vincent, 2026-12-29: "pressing today when on another
     * day overview should return to today"), where [atStart] takes every
     * day for the tab's start. The other tabs are at home where they
     * start. The day is the phone's, as the diary's own today is.
     */
    fun atHome(tab: Int, url: String?, today: String): Boolean {
        if (tab != TODAY) return atStart(tab, url)
        val path = pathOf(url)
        return path == "/" || path == "/day/$today"
    }

    private fun isDay(path: String): Boolean = path == "/" || (path.startsWith("/day/") && path.count { it == '/' } == 2)

    /**
     * Whether going from one address to another is a step to another page,
     * which the app slides in. Not one: the same page with another query or
     * part (a month of the history, a search), and one day after another,
     * which the page slides itself by the way the date moved.
     */
    fun slides(from: String?, to: String?): Boolean {
        val a = pathOf(from)
        val b = pathOf(to)
        if (a.isEmpty() || b.isEmpty() || a == b) return false
        return !(isDay(a) && isDay(b))
    }

    /**
     * Whether a step leads up: to the start of the tab it is made in, or to
     * a page the one that is left hangs under ("/settings/tokens" to
     * "/settings"). Such a step slides the way the way back does, though a
     * link made it.
     */
    fun goesUp(tab: Int, from: String?, to: String?): Boolean {
        val a = pathOf(from)
        val b = pathOf(to)
        if (b.isEmpty()) return false
        return atStart(tab, to) || (b != "/" && a.startsWith("$b/"))
    }

    /** Pages on which nobody is signed in: what other tabs still show belongs to no one then. */
    fun signedOut(url: String?): Boolean {
        val path = pathOf(url)
        return path == "/login" || path == "/unlock" || path == "/setup" || path == "/register"
    }
}
