package com.sanagio.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OfflineTest {
    @Test
    fun theFilesAPageNames() {
        val html = """<link rel="preload" href="/static/fonts/dm-sans-latin.woff2?v=1" as="font"><link rel="stylesheet" href="/static/app.css?v=ab12&amp;x=1">
            <a href="/">Try again</a><a href="https://elsewhere.example/static/x.js">x</a><img src="/photos/1/a.jpg">
            <script src="/static/htmx.min.js?v=ab12" defer></script><script src="/static/app.js?v=ab12" defer></script><script src="/static/app.js?v=ab12"></script>"""
        assertEquals(
            listOf("/static/fonts/dm-sans-latin.woff2?v=1", "/static/app.css?v=ab12&x=1", "/static/htmx.min.js?v=ab12", "/static/app.js?v=ab12"),
            Offline.filesOf(html),
        )
    }

    @Test
    fun whatAFileIs() {
        assertEquals("text/css", Offline.typeOf("/static/app.css?v=ab12"))
        assertEquals("application/javascript", Offline.typeOf("/static/app.js?v=1.2"))
        assertEquals("font/woff2", Offline.typeOf("/static/fonts/a.woff2"))
        assertEquals("image/svg+xml", Offline.typeOf("/static/icons/favicon.svg?v=1"))
        assertEquals("application/octet-stream", Offline.typeOf("/static/noending"))
    }

    @Test
    fun aNameInTheStorageIsNoPath() {
        val name = Offline.nameOf("/static/../../databases/x?v=1")
        assertEquals(32, name.length)
        assert(name.all { it in "0123456789abcdef" })
        assertNotEquals(name, Offline.nameOf("/static/app.css?v=1"))
    }
}
