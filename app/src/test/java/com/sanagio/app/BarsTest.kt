package com.sanagio.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarsTest {
    /** A page's answer as the web view hands it over: the lines as a JSON string. */
    private fun answer(vararg lines: String): String =
        "\"" + lines.joinToString("\\n") { it.replace("\\", "\\\\").replace("\"", "\\\"") } + "\""

    @Test
    fun aPagesAnswerSaysWhatItSeesItsColoursAndItsTabs() {
        val seen = Bars.read(
            answer(
                "top=65.7", "bg=rgb(253, 251, 247)", "surface=rgb(255, 252, 249)", "accent=rgb(107, 77, 63)",
                "accent-soft=color(srgb 0.93 0.9 0.87)", "muted=rgb(110, 100, 94)", "line=color(srgb 0.9 0.88 0.85 / 1)",
                "tab=/|Vandaag", "tab=/history|Geschiedenis", "tab=/foods|Voeding", "tab=/trends|Trends", "tab=/settings|Instellingen",
            ),
        )
        assertNotNull(seen)
        assertTrue(seen!!.top)
        assertEquals(0xFFFDFBF7.toInt(), seen.ground)
        assertEquals(0xFF6B4D3F.toInt(), seen.colours["accent"])
        assertEquals(0xFFEDE6DE.toInt(), seen.colours["accent-soft"])
        assertEquals(5, seen.colours.size)
        assertEquals(listOf("/", "/history", "/foods", "/trends", "/settings"), seen.tabs.map { it.path })
        assertEquals("Geschiedenis", seen.tabs[1].name)
    }

    @Test
    fun aPageWithoutABarAndOneThatSeesNoRoom() {
        val login = Bars.read(answer("top=0", "bg=rgb(19, 22, 24)", "surface=rgb(28, 33, 36)"))
        assertFalse(login!!.top)
        assertEquals(0xFF131618.toInt(), login.ground)
        assertTrue(login.tabs.isEmpty())
        // A name with a quote, a bar and an accent comes through whole; an
        // address that is none is left out.
        val odd = Bars.read(answer("top=1", "tab=/foods|L'\"été\" | ici", "tab=https://evil.test/|x", "tab=/|"))
        assertEquals(listOf("/foods", "/"), odd!!.tabs.map { it.path })
        assertEquals("L'\"été\" | ici", odd.tabs[0].name)
        assertNull(Bars.read("null"))
        assertNull(Bars.read("\"\""))
        assertNull(Bars.read(null))
        assertNull(Bars.read(answer("bg=rgb(1, 2, 3)")))
    }

    @Test
    fun aJsonStringIsReadWithItsEscapes() {
        assertEquals("a\nb\t\"c\" \\ é/", Bars.unquote("\"a\\nb\\t\\\"c\\\" \\\\ \\u00e9\\/\""))
        assertEquals("", Bars.unquote("\"\""))
        assertNull(Bars.unquote("null"))
        assertNull(Bars.unquote("\"cut\\"))
        assertNull(Bars.unquote("\"bad \\u12\""))
    }

    @Test
    fun coloursAreReadAsThePageComputesThem() {
        assertEquals(0xFFF4F6F3.toInt(), Bars.colour("rgb(244, 246, 243)"))
        assertEquals(0xFF131618.toInt(), Bars.colour("rgba(19, 22, 24, 1)"))
        assertEquals(0xFF0A141E.toInt(), Bars.colour("rgb(10 20 30 / 80%)"))
        assertEquals(0xFFFFFFFF.toInt(), Bars.colour("color(srgb 1 1 1)"))
        assertEquals(0xFF2F6F4E.toInt(), Bars.colour("color(srgb 0.184 0.435 0.306)"))
        assertEquals(0xFF800000.toInt(), Bars.colour("color(srgb 50% 0% 0% / 0.5)"))
        assertNull(Bars.colour("rgba(0, 0, 0, 0)"))
        assertNull(Bars.colour("color(srgb 1 1 1 / 0)"))
        assertNull(Bars.colour("transparent"))
        assertNull(Bars.colour("rgb(300, 0, 0)"))
        assertNull(Bars.colour("color(display-p3 1 1 1)"))
        assertNull(Bars.colour("color(srgb 1.2 0 0)"))
    }

    @Test
    fun darkIconsGoOnALightPage() {
        assertTrue(Bars.light(0xFFF4F6F3.toInt()))
        assertTrue(Bars.light(0xFFFDFBF7.toInt()))
        assertFalse(Bars.light(0xFF131618.toInt()))
        assertFalse(Bars.light(0xFF2F6F4E.toInt()))
    }
}
