package com.sanagio.app

/**
 * What each widget shows at the room it has, in dp. A cell of a home
 * screen is about 70 to 95 dp wide and 85 to 105 dp high, less the
 * launcher's own margins, so the steps lie between whole cells. How a
 * widget is drawn into its room is its drawing's matter (TodayArt,
 * QuickArt, DrinkArt, RoutineArt).
 */
object Sizes {
    /** How many of the Quick log widget's buttons fit a width: one a cell, three at most. */
    fun quickButtons(width: Int): Int = (width / 65).coerceIn(1, 3)

    /** Whether a button has room for its word under the icon. */
    fun quickLabels(height: Int): Boolean = height >= 60

    /** The rows the routine widget has room for under its head, each a line to tap or a moment's name. */
    fun routineRows(height: Int): Int = ((height - 58) / 30).coerceIn(1, RoutineArt.ROWS)

    /** Two items beside each other from three cells wide. */
    fun routineColumns(width: Int): Int = if (width >= 250) 2 else 1

    enum class Drink { BUTTON, STACK, ROW }

    /**
     * The Drink widget: the button alone in one cell, the total above the
     * button in two, and the total beside it from three.
     */
    fun drink(width: Int): Drink = when {
        width < 130 -> Drink.BUTTON
        width < 230 -> Drink.STACK
        else -> Drink.ROW
    }
}
