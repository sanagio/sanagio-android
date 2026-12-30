package com.sanagio.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the widgets show at the sizes a home screen gives them. The widths
 * are those of one to four cells on a grid of four columns (about 85, 180,
 * 277 and 374 dp, measured on a phone) and of five columns (about 60, 135,
 * 210, 285).
 */
class SizesTest {
    @Test
    fun theQuickWidgetHasAButtonACellUpToThree() {
        assertEquals(1, Sizes.quickButtons(85))
        assertEquals(2, Sizes.quickButtons(180))
        assertEquals(3, Sizes.quickButtons(277))
        assertEquals(3, Sizes.quickButtons(374))
        assertEquals(1, Sizes.quickButtons(60))
        assertEquals(2, Sizes.quickButtons(135))
        assertEquals(3, Sizes.quickButtons(210))
        // Never none, whatever a launcher says.
        assertEquals(1, Sizes.quickButtons(0))
        assertTrue(Sizes.quickLabels(85))
        assertFalse(Sizes.quickLabels(45))
    }

    @Test
    fun theRoutineWidgetShowsWhatFits() {
        assertEquals(5, Sizes.routineRows(214))
        assertEquals(1, Sizes.routineRows(100))
        assertEquals(1, Sizes.routineRows(40))
        assertEquals(8, Sizes.routineRows(327))
        // Never more rows than the layout has views for.
        assertEquals(RoutineArt.ROWS, Sizes.routineRows(600))
        assertEquals(2, Sizes.routineColumns(374))
        assertEquals(2, Sizes.routineColumns(277))
        assertEquals(1, Sizes.routineColumns(180))
    }

    @Test
    fun aTapOnTheRoutineIsALinkAndBack() {
        val one = RoutineWidget.Tick.of(RoutineWidget.Tick("morning", 12, true).link())!!
        assertEquals("morning", one.slot)
        assertEquals(12L, one.id)
        assertTrue(one.on)
        val back = RoutineWidget.Tick.of(RoutineWidget.Tick("evening", 7, false).link())!!
        assertFalse(back.on)
        val all = RoutineWidget.Tick.of("fooddiary:/tick/night/all/1")!!
        assertEquals(null, all.id)
        assertEquals(null, RoutineWidget.Tick.of("fooddiary:/tick/night/x/1"))
        assertEquals(null, RoutineWidget.Tick.of("fooddiary:/quick/add"))
        assertEquals(null, RoutineWidget.Tick.of(null))
    }

    @Test
    fun theDrinkWidgetIsAButtonAStackOrARow() {
        assertEquals(Sizes.Drink.BUTTON, Sizes.drink(85))
        assertEquals(Sizes.Drink.STACK, Sizes.drink(180))
        assertEquals(Sizes.Drink.ROW, Sizes.drink(277))
        assertEquals(Sizes.Drink.BUTTON, Sizes.drink(60))
        assertEquals(Sizes.Drink.STACK, Sizes.drink(135))
        assertEquals(Sizes.Drink.STACK, Sizes.drink(210))
        assertEquals(Sizes.Drink.ROW, Sizes.drink(285))
    }
}
