package com.sanagio.app

import android.view.HapticFeedbackConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakesTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L
    private val hour = 60 * minute

    @Test
    fun theAppAsksALeadAfterTheNextMoment() {
        assertEquals(now + 2 * hour + Wakes.LEAD, Wakes.next(now, listOf(now + 5 * hour, now + 2 * hour)))
    }

    @Test
    fun aMomentThatHasJustComeIsStillAskedFor() {
        // A minute after the moment the lead is not over: the reminder is on its way.
        assertEquals(now - minute + Wakes.LEAD, Wakes.next(now, listOf(now - minute, now + 3 * hour)))
    }

    @Test
    fun aMomentWhoseLeadIsOverIsNeverRungForAgain() {
        // Else the alarm would ring at once, ask, and be set for the same moment again.
        assertEquals(now + 3 * hour + Wakes.LEAD, Wakes.next(now, listOf(now - 2 * minute, now + 3 * hour)))
        assertEquals(now + 3 * hour + Wakes.LEAD, Wakes.next(now, listOf(now - Wakes.LEAD + 5_000, now + 3 * hour)))
    }

    @Test
    fun withoutAMomentAheadTheAppAsksTwiceADay() {
        assertEquals(now + Wakes.IDLE, Wakes.next(now, emptyList()))
        assertEquals(now + Wakes.IDLE, Wakes.next(now, listOf(now - hour)))
        assertEquals(now + Wakes.IDLE, Wakes.next(now, listOf(now + 30 * hour)))
    }

    @Test
    fun aMomentIsReadFromTheServersText() {
        assertEquals(1_798_009_200_000L, Wakes.millis("2026-12-23T07:00:00Z"))
        assertNull(Wakes.millis(""))
        assertNull(Wakes.millis(null))
        assertNull(Wakes.millis("tomorrow"))
    }

    @Test
    fun aNoticeGoesToTheChannelOfItsKind() {
        assertEquals("log", Wakes.channel("reminder-log"))
        assertEquals("routine", Wakes.channel("reminder-routine-morning"))
        assertEquals("weight", Wakes.channel("reminder-weight"))
        assertEquals("symptoms", Wakes.channel("reminder-symptoms"))
        assertEquals("helper", Wakes.channel("helper-day_summary"))
        assertEquals("other", Wakes.channel("test"))
        assertEquals("other", Wakes.channel(""))
        for (tag in listOf("reminder-log", "reminder-routine-night", "helper-ideas", "test")) assertTrue(Wakes.channel(tag) in Wakes.channels)
    }

    @Test
    fun aReminderThatComesHoursLateIsNotShown() {
        assertTrue(Wakes.fresh(now, now - 10 * minute, "reminder-log"))
        assertFalse(Wakes.fresh(now, now - 4 * hour, "reminder-routine-morning"))
        assertTrue(Wakes.fresh(now, now - 4 * hour, "helper-day_summary"))
        assertFalse(Wakes.fresh(now, now - 4 * 24 * hour, "helper-day_summary"))
        assertTrue(Wakes.fresh(now, null, "reminder-log"))
    }

    @Test
    fun aTapLeadsToAPathOfTheDiaryOnly() {
        assertEquals("/day/2026-12-22?check=1#symptoms", Wakes.page("/day/2026-12-22?check=1#symptoms"))
        assertEquals("/", Wakes.page(null))
        assertEquals("/", Wakes.page(""))
        assertEquals("/", Wakes.page("//evil.example/x"))
        assertEquals("/", Wakes.page("https://evil.example/x"))
        assertEquals("/", Wakes.page("/\\evil.example"))
    }

    @Test
    fun aKeyIsKnownByItsHash() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Wakes.hash("abc"))
    }

    @Test
    fun aMomentInThePageHasThePhonesHaptic() {
        assertEquals(HapticFeedbackConstants.CONFIRM, Feel.of("ok", 34))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, Feel.of("ok", 29))
        assertEquals(HapticFeedbackConstants.REJECT, Feel.of("no", 30))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, Feel.of("lift", 29))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, Feel.of("snap", 36))
        assertEquals(HapticFeedbackConstants.KEYBOARD_TAP, Feel.of("anything", 29))
    }
}
