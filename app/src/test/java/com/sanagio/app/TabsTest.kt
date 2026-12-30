package com.sanagio.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabsTest {
    private val server = "https://diary.example"

    @Test
    fun anAddressHasAPath() {
        assertEquals("/", Tabs.pathOf(server))
        assertEquals("/", Tabs.pathOf("$server/"))
        assertEquals("/foods", Tabs.pathOf("$server/foods?find=x#top"))
        assertEquals("/day/2026-12-19", Tabs.pathOf("$server/day/2026-12-19#meal-lunch"))
        assertEquals("/", Tabs.pathOf("$server?lang=nl"))
        assertEquals("/settings", Tabs.pathOf("/settings#smart"))
        assertEquals("", Tabs.pathOf(null))
    }

    @Test
    fun aTabStartsAtItsOwnAddressAndNowhereDeeper() {
        assertEquals(0, Tabs.startOf("$server/"))
        assertEquals(1, Tabs.startOf("$server/history?month=2026-11"))
        assertEquals(2, Tabs.startOf("$server/foods"))
        assertEquals(3, Tabs.startOf("$server/trends#weight"))
        assertEquals(4, Tabs.startOf("$server/settings#smart"))
        assertEquals(-1, Tabs.startOf("$server/foods/12"))
        assertEquals(-1, Tabs.startOf("$server/settings/tokens"))
        assertEquals(-1, Tabs.startOf("$server/day/2026-12-19"))
        assertEquals(-1, Tabs.startOf(null))
    }

    @Test
    fun todayStartsAtADayToo() {
        assertTrue(Tabs.atStart(Tabs.TODAY, "$server/"))
        assertTrue(Tabs.atStart(Tabs.TODAY, "$server/day/2026-12-19#drinks"))
        assertFalse(Tabs.atStart(Tabs.TODAY, "$server/day/2026-12-19/describe?meal=lunch"))
        assertFalse(Tabs.atStart(Tabs.TODAY, "$server/settings"))
        assertTrue(Tabs.atStart(4, "$server/settings#smart"))
        assertFalse(Tabs.atStart(4, "$server/settings/tokens"))
    }

    @Test
    fun todaysTabIsAtHomeOnTodayOnly() {
        assertTrue(Tabs.atHome(Tabs.TODAY, "$server/", "2026-12-29"))
        assertTrue(Tabs.atHome(Tabs.TODAY, "$server/day/2026-12-29#drinks", "2026-12-29"))
        // Another day: a tap on Today leads back to today.
        assertFalse(Tabs.atHome(Tabs.TODAY, "$server/day/2026-12-28", "2026-12-29"))
        assertFalse(Tabs.atHome(Tabs.TODAY, "$server/day/2026-12-29/describe?meal=lunch", "2026-12-29"))
        assertFalse(Tabs.atHome(Tabs.TODAY, null, "2026-12-29"))
        // The other tabs are at home where they start.
        assertTrue(Tabs.atHome(4, "$server/settings#smart", "2026-12-29"))
        assertFalse(Tabs.atHome(4, "$server/settings/tokens", "2026-12-29"))
    }

    @Test
    fun aStepToAnotherPageSlidesAndAStepWithinOneDoesNot() {
        assertTrue(Tabs.slides("$server/foods", "$server/foods/12"))
        assertTrue(Tabs.slides("$server/settings", "$server/settings/tokens"))
        assertTrue(Tabs.slides("$server/day/2026-12-19", "$server/day/2026-12-19/describe?meal=lunch"))
        assertTrue(Tabs.slides("$server/day/2026-12-19", "$server/entries/7/edit"))
        // The same page with another query or part, and day after day.
        assertFalse(Tabs.slides("$server/history", "$server/history?month=2026-11"))
        assertFalse(Tabs.slides("$server/foods?find=a", "$server/foods?find=ab"))
        assertFalse(Tabs.slides("$server/day/2026-12-19", "$server/day/2026-12-19#drinks"))
        assertFalse(Tabs.slides("$server/day/2026-12-19", "$server/day/2026-12-18"))
        assertFalse(Tabs.slides("$server/", "$server/day/2026-12-19"))
        assertFalse(Tabs.slides(null, "$server/foods"))
    }

    @Test
    fun aStepUpIsToTheTabsStartOrToThePageAbove() {
        assertTrue(Tabs.goesUp(4, "$server/settings/tokens", "$server/settings"))
        assertTrue(Tabs.goesUp(2, "$server/dishes", "$server/foods"))
        assertTrue(Tabs.goesUp(2, "$server/dishes/5/ingredients/2/edit", "$server/dishes/5"))
        assertTrue(Tabs.goesUp(Tabs.TODAY, "$server/entries/7/edit", "$server/day/2026-12-19#meal-lunch"))
        assertTrue(Tabs.goesUp(1, "$server/day/2026-12-01", "$server/history"))
        // Into a day from the history is a step down, as is any page below.
        assertFalse(Tabs.goesUp(1, "$server/history", "$server/day/2026-12-01"))
        assertFalse(Tabs.goesUp(2, "$server/foods", "$server/foods/12"))
        assertFalse(Tabs.goesUp(2, "$server/foods/12", "$server/foods/123"))
        assertFalse(Tabs.goesUp(4, "$server/settings", null))
    }

    @Test
    fun aPageBeforeTheDiaryShowsNoOnesTabs() {
        assertTrue(Tabs.signedOut("$server/login?next=%2Ffoods"))
        assertTrue(Tabs.signedOut("$server/unlock"))
        assertFalse(Tabs.signedOut("$server/site/about"))
        assertFalse(Tabs.signedOut("$server/foods"))
    }
}
