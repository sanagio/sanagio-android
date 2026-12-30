package com.sanagio.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressTest {
    @Test
    fun typedAddressesBecomeOrigins() {
        assertEquals("https://diary.example", Address.normalise("diary.example"))
        assertEquals("https://diary.example", Address.normalise("  HTTPS://Diary.Example/day/2026-12-19?x=1#meal "))
        assertEquals("https://diary.example", Address.normalise("https://diary.example:443/"))
        assertEquals("https://diary.example:8443", Address.normalise("diary.example:8443"))
        assertEquals("http://192.168.1.20:8080", Address.normalise("http://192.168.1.20:8080/login"))
        assertEquals("http://laptop.local", Address.normalise("http://laptop.local:80"))
    }

    @Test
    fun whatNamesNoServerIsRefused() {
        assertNull(Address.normalise(""))
        assertNull(Address.normalise("   "))
        assertNull(Address.normalise("https://"))
        assertNull(Address.normalise("ftp://diary.example"))
        assertNull(Address.normalise("javascript:alert(1)"))
        assertNull(Address.normalise("https://user:secret@diary.example"))
        assertNull(Address.normalise("not an address"))
    }

    @Test
    fun aPageIsOnTheServerByItsOriginAlone() {
        val server = "https://diary.example"
        assertTrue(Address.onServer(server, "https://diary.example"))
        assertTrue(Address.onServer(server, "https://diary.example/day/2026-12-19"))
        assertTrue(Address.onServer(server, "https://diary.example?lang=nl"))
        assertFalse(Address.onServer(server, "https://diary.example.evil.test/"))
        assertFalse(Address.onServer(server, "https://diary.example:8443/"))
        assertFalse(Address.onServer(server, "http://diary.example/"))
        assertFalse(Address.onServer(server, "https://evil.test/?https://diary.example/"))
        assertFalse(Address.onServer(server, null))
        assertFalse(Address.onServer("", "https://diary.example/"))
    }

    @Test
    fun theAppsOwnLinksLeadToPagesOfTheServer() {
        assertEquals("/quick/add", Address.pageOf("fooddiary:/quick/add"))
        assertEquals("/", Address.pageOf("fooddiary:/"))
        assertEquals("/#drinks", Address.pageOf("fooddiary:/#drinks"))
        assertEquals("/app/connect", Address.pageOf("fooddiary:/app/connect"))
        // The camera and the server screen are no pages, and a link may not
        // name another host.
        assertNull(Address.pageOf("fooddiary:/snap"))
        assertNull(Address.pageOf("fooddiary:/server"))
        assertNull(Address.pageOf("fooddiary:/update"))
        assertNull(Address.pageOf("fooddiary://evil.test/"))
        assertNull(Address.pageOf("https://diary.example/"))
        assertNull(Address.pageOf(null))
    }
}
