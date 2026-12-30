package com.sanagio.app

import com.sanagio.app.Art.Companion.BOLD
import com.sanagio.app.Art.Companion.END
import com.sanagio.app.Art.Companion.L
import com.sanagio.app.Art.Companion.M
import com.sanagio.app.Art.Companion.MEDIUM
import com.sanagio.app.Art.Companion.MIDDLE
import com.sanagio.app.Art.Companion.Q
import com.sanagio.app.Art.Companion.REGULAR
import com.sanagio.app.Art.Companion.Z

/** The radius of a widget's corners, which its ground has too (widget_bg). */
const val WIDGET_RADIUS = 22f

/**
 * The Quick log widget as a drawing: a tile a button, side by side across
 * the whole widget. The first, Log, is filled with the accent; the others
 * are tinted with it. The places the taps are taken at are views over the
 * drawing (widget_quick), columns of the same widths.
 */
object QuickArt {
    const val PAD = 8f
    const val GAP = 8f

    /** labels: a name a button, in the order Log, Photo, Memo; empty names for buttons without one. */
    fun draw(w: Float, h: Float, labels: List<String>, t: Art.Tones, ink: Art.Ink, letters: Float = 1f): Art {
        val art = Art(w, h)
        val n = labels.size.coerceIn(1, 3)
        val tw = (w - 2 * PAD - GAP * (n - 1)) / n
        val th = h - 2 * PAD
        val k = letters.coerceIn(0.85f, 1.3f)
        for (i in 0 until n) {
            val x = PAD + i * (tw + GAP)
            val first = i == 0
            art.fill(Art.Box(x, PAD, tw, th, minOf(16f, th / 2, tw / 2)), if (first) t.accent else t.soft)
            val ink1 = if (first) t.onAccent else t.accent
            val label = labels[i]
            val named = label.isNotEmpty() && th >= 56
            val size = if (named) Fit.size(ink, label, MEDIUM, tw - 10, 13.5f * k, 10f) else 0f
            val icon = (minOf(tw, th - (if (named) size + 8 else 0f)) * 0.52f).coerceIn(18f, 44f)
            val cx = x + tw / 2
            val block = icon + (if (named) 7 + size * Art.CAP else 0f)
            val top = PAD + (th - block) / 2
            art.icon(i, cx, top + icon / 2, icon, ink1)
            if (named) art.words(cx, top + block, Fit.cut(ink, label, size, MEDIUM, tw - 10), size, MEDIUM, if (first) t.onAccent else t.text, MIDDLE)
        }
        return art
    }

    /** The icons of the three buttons, drawn in a box of 24 like the app's own (ic_add, ic_camera, ic_mic). */
    private fun Art.icon(which: Int, cx: Float, cy: Float, size: Float, colour: Int) {
        val s = size / 24f
        fun x(v: Float) = cx + (v - 12) * s
        fun y(v: Float) = cy + (v - 12) * s
        val pen = 1.9f * s
        when (which) {
            0 -> {
                line(Art.Path(floatArrayOf(M, x(12f), y(5f), L, x(12f), y(19f))), colour, pen * 1.15f)
                line(Art.Path(floatArrayOf(M, x(5f), y(12f), L, x(19f), y(12f))), colour, pen * 1.15f)
            }
            1 -> {
                line(Art.Path(floatArrayOf(M, x(4f), y(8f), L, x(7f), y(8f), L, x(8.5f), y(6f), L, x(15.5f), y(6f), L, x(17f), y(8f), L, x(20f), y(8f), L, x(20f), y(19f), L, x(4f), y(19f), Z)), colour, pen)
                line(Art.Circle(x(12f), y(13.5f), 3.5f * s), colour, pen)
            }
            else -> {
                line(Art.Box(x(9f), y(3f), 6 * s, 11 * s, 3 * s), colour, pen)
                line(Art.Arc(x(12f), y(11f), 6 * s, 90f, 180f), colour, pen)
                line(Art.Path(floatArrayOf(M, x(12f), y(17f), L, x(12f), y(21f))), colour, pen)
            }
        }
    }
}

/**
 * The Drink widget as a drawing: the widget is the glass. Water stands in
 * it as high as the day has come against its goal, what was drunk is
 * written on it, and the button that logs a glass is a pill in the accent.
 * Three forms by the room, as before (Sizes.drink): the button alone, the
 * total beside the button, and the same with more room; a widget higher
 * than a cell and a half has the button under the total. Where the button
 * is, a view over the drawing takes the tap (widget_drink).
 */
object DrinkArt {
    class Facts(
        val drinks: Glance.Drinks?,
        /** "Drinks". */
        val label: String,
        /** What one tap logs, "250 ml". */
        val glass: String,
        /** A tap is on its way. */
        val sending: Boolean,
        /** What to say when a tap did not arrive, empty otherwise. */
        val failed: String,
        val letters: Float = 1f,
    )

    /** Where the button is, for the view that takes its tap. */
    enum class Button { ALL, END_NARROW, END_WIDE, BOTTOM }

    const val NARROW = 76f
    const val WIDE = 104f
    const val BOTTOM = 48f

    fun button(w: Float, h: Float): Button = when {
        Sizes.drink(w.toInt()) == Sizes.Drink.BUTTON -> Button.ALL
        h >= 150 -> Button.BOTTOM
        Sizes.drink(w.toInt()) == Sizes.Drink.STACK -> Button.END_NARROW
        else -> Button.END_WIDE
    }

    fun draw(w: Float, h: Float, f: Facts, t: Art.Tones, ink: Art.Ink): Art {
        val art = Art(w, h)
        val k = f.letters.coerceIn(0.85f, 1.3f)
        val d = f.drinks
        art.water(w, h, if (d == null) 0 else if (d.reached) 100 else d.percent, t)
        val total = when {
            f.failed.isNotEmpty() -> f.failed
            d == null -> f.label
            else -> "${d.total} ${d.unit}"
        }
        val tone = if (f.failed.isNotEmpty()) t.danger else t.text
        val goal = if (d == null || d.goal.isEmpty() || f.failed.isNotEmpty()) "" else "/ ${d.goal} ${d.unit}"
        val plus = if (f.sending) "…" else "+ ${f.glass}"
        when (button(w, h)) {
            Button.ALL -> {
                // A cell: what the day has on top, the plus in the middle, the glass under it.
                val disc = (minOf(w * 0.52f, h * 0.44f)).coerceIn(30f, 60f)
                val top = 11.5f * k
                val low = 10.5f * k
                val block = (if (d != null || f.failed.isNotEmpty()) top + 8 else 0f) + disc + 6 + low
                var y = (h - block) / 2
                if (d != null || f.failed.isNotEmpty()) {
                    val s = Fit.size(ink, total, BOLD, w - 12, top, 8.5f)
                    art.words(w / 2, y + s * Art.CAP + 1, Fit.cut(ink, total, s, BOLD, w - 12), s, BOLD, tone, MIDDLE)
                    y += top + 8
                }
                art.fill(Art.Circle(w / 2, y + disc / 2, disc / 2), t.accent)
                if (f.sending) {
                    art.wordsAt(w / 2, y + disc / 2, "…", disc * 0.4f, BOLD, t.onAccent, MIDDLE)
                } else {
                    val arm = disc * 0.22f
                    art.line(Art.Path(floatArrayOf(M, w / 2 - arm, y + disc / 2, L, w / 2 + arm, y + disc / 2)), t.onAccent, disc * 0.07f)
                    art.line(Art.Path(floatArrayOf(M, w / 2, y + disc / 2 - arm, L, w / 2, y + disc / 2 + arm)), t.onAccent, disc * 0.07f)
                }
                val s = Fit.size(ink, f.glass, REGULAR, w - 12, low, 8.5f)
                art.words(w / 2, y + disc + 6 + s * Art.CAP, f.glass, s, REGULAR, t.muted, MIDDLE)
            }
            Button.BOTTOM -> {
                val px = 14f
                val room = w - 2 * px
                val big = Fit.size(ink, total, BOLD, room, minOf(30f, w / 6.5f) * k, 12f)
                val small = 12.5f * k
                val block = (if (d != null) small + 8 else 0f) + big * Art.CAP + (if (goal.isNotEmpty()) 8 + small else 0f)
                var y = 14 + (h - 28 - BOTTOM - 12 - block) / 2
                if (d != null) {
                    art.words(px, y + small * Art.CAP, Fit.cut(ink, f.label, small, REGULAR, room), small, REGULAR, t.muted)
                    y += small + 8
                }
                art.words(px, y + big * Art.CAP, Fit.cut(ink, total, big, BOLD, room), big, BOLD, tone)
                if (goal.isNotEmpty()) art.words(px, y + big * Art.CAP + 8 + small * Art.CAP, Fit.cut(ink, goal, small, REGULAR, room), small, REGULAR, t.muted)
                art.pill(px, h - 14 - BOTTOM, room, BOTTOM, plus, 15f * k, t, ink)
            }
            else -> {
                val wide = button(w, h) == Button.END_WIDE
                val px = if (wide) 16f else 14f
                val ph = minOf(48f, h - 24)
                // Where the pill would leave the total no room, the button is a disc with a plus.
                val disc = !wide && w - px - 12 - NARROW - 10 < 62
                val pw = if (wide) WIDE else if (disc) ph else NARROW
                val room = w - px - 12 - pw - 10
                val big = Fit.size(ink, total, BOLD, room, (if (wide) 22f else 19f) * k, 11f)
                val small = (if (wide) 12.5f else 11.5f) * k
                val lines = d != null && h >= 76
                val block = (if (lines) small + 7 else 0f) + big * Art.CAP + (if (lines && goal.isNotEmpty()) 7 + small else 0f)
                var y = (h - block) / 2
                if (lines) {
                    art.words(px, y + small * Art.CAP, Fit.cut(ink, f.label, small, REGULAR, room), small, REGULAR, t.muted)
                    y += small + 7
                }
                art.words(px, y + big * Art.CAP, Fit.cut(ink, total, big, BOLD, room), big, BOLD, tone)
                if (lines && goal.isNotEmpty()) art.words(px, y + big * Art.CAP + 7 + small * Art.CAP, Fit.cut(ink, goal, small, REGULAR, room), small, REGULAR, t.muted)
                art.pill(w - 12 - pw, (h - ph) / 2, pw, ph, if (disc && !f.sending) "+" else plus, (if (disc) 22f else if (wide) 14.5f else 13f) * k, t, ink)
            }
        }
        return art
    }

    private fun Art.pill(x: Float, y: Float, w: Float, h: Float, text: String, size: Float, t: Art.Tones, ink: Art.Ink) {
        fill(Art.Box(x, y, w, h, h / 2), t.accent)
        val s = Fit.size(ink, text, BOLD, w - 16, size, 9.5f)
        wordsAt(x + w / 2, y + h / 2, Fit.cut(ink, text, s, BOLD, w - 12), s, BOLD, t.onAccent, MIDDLE)
    }

    /** Water in the widget up to a share of its height, with a wave on top; a little even before the first glass. */
    private fun Art.water(w: Float, h: Float, percent: Int, t: Art.Tones) {
        val p = percent.coerceIn(0, 100)
        val level = if (p >= 100) -12f else h - h * (0.1f + 0.82f * p / 100f)
        val amp = minOf(5f, h * 0.05f)
        fun wave(y: Float, shift: Float): Art.Path {
            val len = maxOf(70f, w / 2.5f)
            val steps = mutableListOf(M, -len + shift, y)
            var x = -len + shift
            var up = true
            while (x < w) {
                steps += listOf(Q, x + len / 2, y + (if (up) -amp else amp) * 2, x + len, y)
                x += len
                up = !up
            }
            steps += listOf(L, x, h, L, -len + shift, h, Z)
            return Art.Path(steps.toFloatArray())
        }
        within(Art.Box(0f, 0f, w, h, WIDGET_RADIUS)) {
            fill(wave(level + 3, 28f), t.tint(t.water, if (t.dark) 0.22f else 0.15f))
            fill(wave(level + 6, 0f), t.tint(t.water, if (t.dark) 0.36f else 0.27f))
        }
    }
}

/**
 * The routine widget as a drawing: the moment that waits with how far it
 * is and the button for all of it, its items as lines with a tick each,
 * and under them, as far as the room goes, the day's other moments with
 * theirs, so a large widget holds the whole routine and not two lines.
 * The lines share the height (up to a comfortable line). Views over the
 * drawing take the taps (widget_routine): Plan says what lies where.
 */
object RoutineArt {
    class Facts(
        /** "Morning · 2 of 7"; that everything is ticked; or that a tap was not saved. */
        val head: String,
        /** The moment alone, "Morning", for a head too narrow for more. */
        val short: String,
        val failed: Boolean,
        /** "All", or empty where nothing waits. */
        val all: String,
        /** How far the moment on top is, 0 to 100. */
        val percent: Int,
        val letters: Float = 1f,
    )

    const val PAD_X = 12f
    const val PAD_Y = 10f
    const val HEAD = 40f
    const val ALL_W = 72f

    /** The most rows the layout has views for. */
    const val ROWS = 10

    /** A row under the head: the items beside each other, or the name of the moment the next rows are of. */
    class Row(val label: String?, val slot: String, val items: List<Glance.Taken>)

    /** How the rows lie: so many columns, each row so high, and how many items of the first moment are left out. */
    class Plan(val columns: Int, val rows: List<Row>, val rowHeight: Float, val left: Int)

    /**
     * What the room holds: the moment at first (what is open, then what is
     * ticked), then the moments after it and those before it, each under
     * its name (label says it for a moment). stretch: whether a row may be
     * higher than the layout's own 30 dp (the views over the drawing can
     * follow from Android 12 on).
     */
    fun plan(w: Float, h: Float, routine: Glance.Routine, first: Int, stretch: Boolean, label: (Glance.Slot) -> String): Plan {
        val fit = Sizes.routineRows(h.toInt())
        val rows = mutableListOf<Row>()
        val slots = routine.slots.drop(first) + routine.slots.take(first)
        // One item a line, with its dose, where the whole routine fits so; else two beside each other where it is wide.
        val alone = slots.sumOf { it.items.size } + slots.size - 1 <= fit
        val columns = if (alone) 1 else Sizes.routineColumns(w.toInt())
        var left = 0
        for ((i, slot) in slots.withIndex()) {
            // A further moment needs its name and a row at least.
            if (i > 0 && fit - rows.size < 2) break
            if (i > 0) rows += Row(label(slot), slot.key, emptyList())
            val room = (fit - rows.size) * columns
            val shown = slot.shown(room)
            if (i == 0) left = slot.items.size - shown.size
            for (line in shown.chunked(columns)) rows += Row(null, slot.key, line)
        }
        if (rows.isEmpty()) rows += Row(null, "", emptyList())
        val room = h - 2 * PAD_Y - HEAD
        val rowHeight = if (stretch) (room / rows.size).coerceIn(30f, 50f) else 30f
        return Plan(columns, rows, rowHeight, left)
    }

    fun draw(w: Float, h: Float, f: Facts, plan: Plan, t: Art.Tones, ink: Art.Ink): Art {
        val art = Art(w, h)
        val k = f.letters.coerceIn(0.85f, 1.3f)
        val x0 = PAD_X + 4
        val right = w - PAD_X
        // The head: the moment, what the list leaves out, and the button.
        val headSize = 15f * k
        val allSize = 13f * k
        val pillW = if (f.all.isEmpty()) 0f else (ink.width(f.all, allSize, BOLD) + 28).coerceIn(48f, ALL_W)
        val cy = PAD_Y + (HEAD - 6) / 2
        var more = if (plan.left > 0) "+${plan.left}" else ""
        var moreW = if (more.isEmpty()) 0f else ink.width(more, 12f * k, REGULAR) + 10
        val end = right - pillW - (if (pillW > 0) 10 else 0)
        // The whole head where it fits; else without the count of what is left out, then the moment alone.
        var head = f.head
        if (ink.width(head, headSize, BOLD) > end - moreW - x0) {
            more = ""
            moreW = 0f
            if (ink.width(head, headSize, BOLD) > end - x0 && !f.failed) head = f.short
        }
        art.wordsAt(x0, cy, Fit.cut(ink, head, headSize, BOLD, end - moreW - x0), headSize, BOLD, if (f.failed) t.danger else t.text)
        if (more.isNotEmpty()) art.wordsAt(end, cy, more, 12f * k, REGULAR, t.muted, END)
        if (pillW > 0) {
            art.fill(Art.Box(right - pillW, cy - 15, pillW, 30f, 15f), t.accent)
            art.wordsAt(right - pillW / 2, cy, f.all, allSize, BOLD, t.onAccent, MIDDLE)
        }
        art.bar(x0, PAD_Y + HEAD - 7, right - x0, 3f, f.percent, t.accent, t.soft)

        val top = PAD_Y + HEAD
        val cw = (w - 2 * PAD_X) / plan.columns
        val size = (plan.rowHeight * 0.36f).coerceIn(13.5f * k, 16f * k).coerceAtMost(plan.rowHeight * 0.5f)
        val badge = (plan.rowHeight * 0.48f).coerceIn(16f, 22f)
        for ((r, row) in plan.rows.withIndex()) {
            val y = top + r * plan.rowHeight + plan.rowHeight / 2
            if (row.label != null) {
                // The name of a further moment, low in its row, over a thin line.
                val small = 12.5f * k
                art.fill(Art.Box(x0, y - plan.rowHeight / 2 + 4, right - x0, 1f, 0.5f), t.faint)
                art.wordsAt(x0, y + 3, Fit.cut(ink, row.label, small, BOLD, right - x0), small, BOLD, t.muted)
                continue
            }
            for ((col, item) in row.items.withIndex()) {
                val x = PAD_X + col * cw + 4
                art.tick(x + badge / 2, y, badge, item.done, t)
                val lx = x + badge + 8
                val room = PAD_X + (col + 1) * cw - 6 - lx
                var dose = if (plan.columns == 1) item.dose else ""
                var dw = if (dose.isEmpty()) 0f else ink.width(dose, size - 1, REGULAR)
                if (dw > room * 0.45f) {
                    dose = ""
                    dw = 0f
                }
                art.wordsAt(lx, y, Fit.cut(ink, item.name, size, MEDIUM, room - dw - (if (dw > 0) 8 else 0)), size, MEDIUM, if (item.done) t.muted else t.text)
                if (dw > 0) art.wordsAt(PAD_X + cw - 6, y, dose, size - 1, REGULAR, t.muted, END)
            }
        }
        return art
    }
}

/**
 * A widget that has nothing to show yet, or nothing left to do: a few
 * words in its middle, on as many lines as they need, under the diary's
 * ring (or a tick, for a routine that is done) where there is room.
 */
object NoteArt {
    fun draw(w: Float, h: Float, text: String, done: Boolean, t: Art.Tones, ink: Art.Ink, letters: Float = 1f): Art {
        val art = Art(w, h)
        val k = letters.coerceIn(0.85f, 1.3f)
        val room = w - 20
        var size = (minOf(w / 8f, h / 6f).coerceIn(10f, 17f) * k).coerceAtMost(w / 8f).coerceAtLeast(10f)
        var lines = wrap(text, size, room, ink)
        while (lines.size > 3 && size > 9.5f) {
            size -= 0.5f
            lines = wrap(text, size, room, ink)
        }
        lines = lines.take(3)
        val pitch = size * 1.35f
        val mark = if (h - lines.size * pitch >= 54 && w >= 70) minOf(56f, h * 0.3f) else 0f
        val block = (if (mark > 0) mark + 10 else 0f) + lines.size * pitch
        var y = (h - block) / 2
        if (mark > 0) {
            if (done) {
                art.tick(w / 2, y + mark / 2, mark, true, t)
            } else {
                art.ring(w / 2, y + mark / 2, mark, 72, t.accent, t.soft, mark * 0.16f)
            }
            y += mark + 10
        }
        for ((i, line) in lines.withIndex()) {
            art.wordsAt(w / 2, y + i * pitch + pitch / 2, Fit.cut(ink, line, size, MEDIUM, room), size, MEDIUM, if (done) t.text else t.accent, MIDDLE)
        }
        return art
    }

    /** The words on lines no wider than the room. */
    fun wrap(text: String, size: Float, room: Float, ink: Art.Ink): List<String> {
        val lines = mutableListOf<String>()
        var line = ""
        for (word in text.split(' ').filter { it.isNotEmpty() }) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && ink.width(next, size, MEDIUM) > room) {
                lines += line
                line = word
            } else {
                line = next
            }
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }
}
