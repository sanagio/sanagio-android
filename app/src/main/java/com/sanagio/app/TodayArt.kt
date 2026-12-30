package com.sanagio.app

import com.sanagio.app.Art.Companion.BOLD
import com.sanagio.app.Art.Companion.END
import com.sanagio.app.Art.Companion.MEDIUM
import com.sanagio.app.Art.Companion.MIDDLE
import com.sanagio.app.Art.Companion.REGULAR

/**
 * The Today widget as a drawing, for the room it has: the energy as a ring
 * with its number inside, the lines of Your day with their ticks, and the
 * macros as bars in their colours. Four forms by the room (form): the ring
 * alone in a cell, the ring with the macros where it is narrow, a row one
 * cell high, and the whole of it, which takes a head with the date and
 * rows for the macros as it gets higher. Each form lays itself out from
 * the widget's edges inwards, so no size is left half empty.
 */
object TodayArt {
    /** What the drawing says beside the day itself. */
    class Facts(
        val glance: Glance?,
        /** The day as the phone writes it, "Thu 24 Dec". */
        val date: String,
        /** When the day was last read, "10:23"; empty when it never was. */
        val stamp: String,
        /** "Your day · 1 of 3", with the day's own numbers. */
        val dayHead: String,
        /** What stands under the ring while there is no day yet. */
        val waiting: String,
        /** How much larger the phone writes: letters grow by it, within the room. */
        val letters: Float = 1f,
    )

    enum class Form { TINY, SMALL, ROW, FULL }

    fun form(w: Float, h: Float): Form = when {
        w < 125 -> Form.TINY
        w < 230 -> Form.SMALL
        h < 130 -> Form.ROW
        else -> Form.FULL
    }

    fun draw(w: Float, h: Float, f: Facts, t: Art.Tones, ink: Art.Ink): Art {
        val art = Art(w, h)
        val k = f.letters.coerceIn(0.85f, 1.3f)
        when (form(w, h)) {
            Form.TINY -> art.tiny(f, t, ink, k)
            Form.SMALL -> art.small(f, t, ink, k)
            Form.ROW -> art.row(f, t, ink, k)
            Form.FULL -> art.full(f, t, ink, k)
        }
        return art
    }

    private fun macros(g: Glance?): List<Glance.Total> = g?.totals?.filter { it.key != "kcal" }.orEmpty().take(3)

    private fun Art.Tones.of(total: Glance.Total): Int = state(
        total.state,
        when (total.key) {
            "protein" -> protein
            "carbs" -> carbs
            "fat" -> fat
            else -> accent
        },
    )

    /**
     * The energy ring with its number inside and, where sub says so, the
     * target under the number: "/ 2500 kcal", the unit alone without a
     * target, or that the day is waited for.
     */
    private fun Art.energy(cx: Float, cy: Float, size: Float, f: Facts, t: Art.Tones, ink: Art.Ink, sub: Boolean) {
        val e = f.glance?.energy
        fill(Art.Circle(cx, cy, size / 2 - size * 0.105f - 3), t.wash)
        ring(cx, cy, size, e?.percent ?: 0, t.state(e?.state ?: "", t.accent), t.soft)
        val value = e?.value?.ifBlank { null } ?: "–"
        val room = size * 0.66f
        val vs = Fit.size(ink, value, BOLD, room, size / 4.4f, 9f)
        if (!sub) {
            wordsAt(cx, cy, value, vs, BOLD, t.text, MIDDLE)
            return
        }
        val under = subOf(f)
        val us = Fit.size(ink, under, REGULAR, room, (size / 10.5f).coerceIn(9f, 14f), 8f)
        wordsAt(cx, cy - us * 0.55f, value, vs, BOLD, t.text, MIDDLE)
        words(cx, cy + vs * 0.36f + us * 1.05f, Fit.cut(ink, under, us, REGULAR, room), us, REGULAR, t.muted, MIDDLE)
    }

    private fun subOf(f: Facts): String {
        val e = f.glance?.energy ?: return f.waiting
        return if (e.target.isEmpty()) e.unit else "/ ${e.target} ${e.unit}"
    }

    /** A cell or so: the ring as large as the room, the target under it where there is room. */
    private fun Art.tiny(f: Facts, t: Art.Tones, ink: Art.Ink, k: Float) {
        val under = height - width >= 12
        val size = minOf(width - 14, height - (if (under) 32 else 14)).coerceAtLeast(36f)
        if (!under) {
            energy(width / 2, height / 2, size, f, t, ink, size >= 76)
            return
        }
        val us = 10.5f * k
        val top = (height - size - us - 6) / 2
        energy(width / 2, top + size / 2, size, f, t, ink, false)
        val text = subOf(f)
        val s = Fit.size(ink, text, REGULAR, width - 12, us, 8.5f)
        words(width / 2, top + size + 6 + s * Art.CAP, Fit.cut(ink, text, s, REGULAR, width - 12), s, REGULAR, t.muted, MIDDLE)
    }

    /**
     * Two cells wide. One cell high: the ring, and the macros beside it.
     * Higher: the ring on top and the macros under it.
     */
    private fun Art.small(f: Facts, t: Art.Tones, ink: Art.Ink, k: Float) {
        val list = macros(f.glance)
        if (height < 150) {
            val size = minOf(height - 20, width * 0.5f)
            val x = 12f + size + 12
            val room = width - 12 - x
            if (room < 34) {
                tiny(f, t, ink, k)
                return
            }
            if (list.isEmpty() || room < 56) {
                // Too narrow for names: the target, and the macros as bare bars.
                energy(12 + size / 2, height / 2, size, f, t, ink, false)
                // "2500 kcal", or the number alone where that is too wide.
                val whole = subOf(f).removePrefix("/ ")
                val text = if (ink.width(whole, 8.5f, REGULAR) <= room) whole else f.glance?.energy?.target?.ifEmpty { null } ?: whole
                val s = Fit.size(ink, text, REGULAR, room, 11f * k, 8.5f)
                val bars = list.size * 9f
                val top = (height - s - (if (bars > 0) bars + 4 else 0f)) / 2
                words(x, top + s * Art.CAP + 1, Fit.cut(ink, text, s, REGULAR, room), s, REGULAR, t.muted)
                for ((i, m) in list.withIndex()) {
                    val colour = t.of(m)
                    bar(x, top + s + 8 + i * 9f, room, 4.5f, m.percent, colour, t.tint(colour, if (t.dark) 0.28f else 0.18f))
                }
                return
            }
            energy(12 + size / 2, height / 2, size, f, t, ink, size >= 72)
            macroRows(list, x, (height - size) / 2, width - 12 - x, size, t, ink, k, 10.5f)
            return
        }
        val px = 14f
        val rows = if (list.isEmpty()) 0f else minOf(list.size * 26f, (height - 28) * 0.42f)
        val gap = if (rows > 0) 12f else 0f
        val size = minOf(width - 2 * px, height - 28 - rows - gap)
        val top = (height - size - gap - rows) / 2
        energy(width / 2, top + size / 2, size, f, t, ink, true)
        if (rows > 0) macroRows(list, px, top + size + gap, width - 2 * px, rows, t, ink, k, 11.5f)
    }

    /**
     * The macros under each other in a box: a line of name and value, and
     * the bar under it. The rows share the box's height.
     */
    private fun Art.macroRows(list: List<Glance.Total>, x: Float, y: Float, w: Float, h: Float, t: Art.Tones, ink: Art.Ink, k: Float, letters: Float) {
        val pitch = h / list.size
        val size = minOf(letters * k, pitch * 0.5f)
        val bar = (pitch * 0.2f).coerceIn(3.5f, 6f)
        for ((i, m) in list.withIndex()) {
            val top = y + i * pitch + (pitch - size * Art.CAP - 4 - bar) / 2
            val base = top + size * Art.CAP
            val value = m.value.ifBlank { "–" } + if (w >= 100 && m.target.isNotEmpty()) " / ${m.target}" else ""
            val vw = ink.width(value, size, BOLD)
            words(x + w, base, value, size, BOLD, t.text, END)
            val label = Fit.cut(ink, m.label, size, REGULAR, w - vw - 6)
            if (label.length >= 3) words(x, base, label, size, REGULAR, t.muted)
            val colour = t.of(m)
            bar(x, base + 4, w, bar, m.percent, colour, t.tint(colour, if (t.dark) 0.28f else 0.18f))
        }
    }

    /** The lines of Your day in a box: the head, then a line a tick with its note at the end. Returns how many lines it drew. */
    private fun Art.dayLines(day: Glance.Day, head: String, x: Float, y: Float, w: Float, h: Float, t: Art.Tones, ink: Art.Ink, wanted: Float, maxPitch: Float): Int {
        val headSize = wanted + 0.5f
        val headH = headSize * 1.5f
        val pitchMin = wanted * 1.3f
        val n = ((h - headH) / pitchMin).toInt().coerceIn(0, minOf(5, day.items.size))
        // Letters up to a size and a half smaller before a name is cut short.
        var letters = wanted
        while (letters > wanted - 1.5f && dayWidth(day, n, letters, ink) > w) letters -= 0.5f
        val pitch = if (n == 0) 0f else ((h - headH) / n).coerceAtMost(maxPitch)
        val top = y + (h - headH - n * pitch) / 2
        words(x, top + headSize * Art.CAP + (headH - headSize) / 2 - 1, Fit.cut(ink, head, headSize, BOLD, w), headSize, BOLD, t.text)
        val badge = (letters * 1.05f).coerceAtMost(pitch - 3)
        for (i in 0 until n) {
            val item = day.items[i]
            val cy = top + headH + i * pitch + pitch / 2
            tick(x + badge / 2, cy, badge, item.done, t)
            val lx = x + badge + 7
            val room = x + w - lx
            // The note keeps its place at the end; the name gives way to it.
            var note = item.note
            var nw = if (note.isEmpty()) 0f else ink.width(note, letters, REGULAR)
            if (nw > room * 0.6f) {
                note = ""
                nw = 0f
            }
            val label = Fit.cut(ink, item.label, letters, MEDIUM, room - nw - (if (nw > 0) 8 else 0))
            wordsAt(lx, cy, label, letters, MEDIUM, if (item.done) t.muted else t.text)
            if (nw > 0) wordsAt(x + w, cy, note, letters, REGULAR, t.muted, END)
        }
        return n
    }

    /** The width the first n lines of Your day take at a letter size: badge, name and note. */
    private fun dayWidth(day: Glance.Day, n: Int, letters: Float, ink: Art.Ink): Float =
        letters * 1.05f + 7 + (day.items.take(n).maxOfOrNull { ink.width(it.label, letters, MEDIUM) + (if (it.note.isEmpty()) 0f else 8 + ink.width(it.note, letters, REGULAR)) } ?: 0f)

    /** One cell high: the ring, Your day beside it, and the macros at the end where it is wide. */
    private fun Art.row(f: Facts, t: Art.Tones, ink: Art.Ink, k: Float) {
        val px = 14f
        val size = (height - 20).coerceAtMost(96f)
        val top = (height - size) / 2
        energy(px + size / 2, height / 2, size, f, t, ink, size >= 72)
        val x = px + size + 14
        val right = width - px
        val list = macros(f.glance)
        val day = f.glance?.day
        val letters = minOf(12.5f * k, size / 5.6f)
        if (day == null) {
            if (list.isNotEmpty()) macroRows(list, x, top, right - x, size, t, ink, k, 12f)
            return
        }
        val rest = right - x
        val side = if (list.isNotEmpty() && rest >= 240) (rest - 16 - dayWidth(day, 3, letters, ink)).coerceIn(78f, rest * 0.4f) else 0f
        dayLines(day, f.dayHead, x, top, right - x - side - (if (side > 0) 16 else 0), size, t, ink, letters, letters * 1.7f)
        if (side > 0) macroRows(list, right - side, top, side, size, t, ink, k, 11f)
    }

    /**
     * The whole of it, in one of two arrangements. Wide and not high: the
     * ring with Your day beside it, and the macros under them, as three
     * columns or, with height to spare, as rows across. Narrow or high
     * (stacked): the ring with the macros beside it, and Your day under
     * them as a list across the widget, whose lines have the room for a
     * name and its note. A head with the date and when the day was read
     * stands on top where the widget is high enough.
     */
    private fun Art.full(f: Facts, t: Art.Tones, ink: Art.Ink, k: Float) {
        val px = 16f
        val py = 14f
        val x0 = px
        val w = width - 2 * px
        val h = height - 2 * py
        val list = macros(f.glance)
        val day = f.glance?.day
        val big = h >= 250 && w >= 300
        val letters = (if (big) 14.5f else 13f) * k
        val head = if (h >= 190) 20f else 0f
        val below = h - head - (if (head > 0) 12 else 0)

        if (day != null && list.isNotEmpty() && (w < 320 || h >= 350)) {
            // As many lines as leave the ring its size: all of them, or at
            // least three, of which each then has its whole name.
            var n = minOf(5, day.items.size)
            val least = minOf(3, n)
            while (n > least && below - 14 - (letters + 0.5f) * 1.5f - n * letters * 1.45f < 80) n--
            if (below - 14 - (letters + 0.5f) * 1.5f - n * letters * 1.45f >= 72) {
                stacked(f, t, ink, k, day, n, list, x0, py, w, h, head, letters)
                return
            }
        }

        if (day == null && list.isNotEmpty() && below >= 190) {
            // No Your day and height to fill: the ring in the middle, the macros as rows across under it.
            val lines = list.size * 28f
            val ring = minOf(below - lines - 16, w * 0.62f, 190f)
            val parts = if (head > 0) 2 else 1
            val spare = (below - lines - 16 - ring).coerceAtLeast(0f)
            val grow = minOf(spare / parts, 20f)
            var y = py + (spare - grow * parts) / 2
            if (head > 0) {
                header(f, t, ink, k, x0, y, w, head, big)
                y += head + 12 + grow
            }
            energy(x0 + w / 2, y + ring / 2, ring, f, t, ink, true)
            macroLines(list, x0, y + ring + 16 + grow, w, lines, t, ink, letters)
            return
        }

        val ringCap = (w * 0.44f).coerceAtMost(170f)
        // The macros stand under the ring when Your day has the place beside
        // it; without Your day they stand there themselves.
        val under = day != null && list.isNotEmpty()
        var cols = if (under) 46f else 0f
        var main = below - cols - (if (under) 14 else 0)
        // With height to spare the macros are rows across, which use it.
        val rows = under && main - ringCap >= 44
        if (rows) {
            val want = list.size * (if (big) 28f else 25f)
            main -= want - cols
            cols = want
        }
        val ring = minOf(main, ringCap).coerceAtLeast(64f)
        // What is still over goes between the parts, and the rest around them.
        val parts = (if (head > 0) 1 else 0) + (if (under) 1 else 0)
        val spare = (main - ring).coerceAtLeast(0f)
        val grow = if (parts == 0) 0f else minOf(spare / parts, 14f)
        var y = py + (spare - grow * parts) / 2

        if (head > 0) {
            header(f, t, ink, k, x0, y, w, head, big)
            y += head + 12 + grow
        }
        energy(x0 + ring / 2, y + ring / 2, ring, f, t, ink, true)
        val bx = x0 + ring + 18
        val bw = x0 + w - bx
        when {
            day != null -> dayLines(day, f.dayHead, bx, y, bw, ring, t, ink, letters, letters * 2f)
            list.isNotEmpty() -> macroRows(list, bx, y + ring * 0.06f, bw, ring * 0.88f, t, ink, k, letters - 1)
        }
        y += ring + 14 + grow

        if (!under) return
        if (rows) macroLines(list, x0, y, w, cols, t, ink, letters) else macroColumns(list, x0, y, w, cols, t, ink, k)
    }

    private fun Art.header(f: Facts, t: Art.Tones, ink: Art.Ink, k: Float, x: Float, y: Float, w: Float, h: Float, big: Boolean) {
        val size = (if (big) 16f else 14.5f) * k
        wordsAt(x, y + h / 2, Fit.cut(ink, f.date, size, BOLD, w * 0.7f), size, BOLD, t.text)
        if (f.stamp.isNotEmpty()) wordsAt(x + w, y + h / 2, f.stamp, 11.5f * k, REGULAR, t.muted, END)
    }

    /** The ring with the macros beside it, and Your day as a list across under them. */
    private fun Art.stacked(f: Facts, t: Art.Tones, ink: Art.Ink, k: Float, day: Glance.Day, n: Int, list: List<Glance.Total>, x0: Float, py: Float, w: Float, h: Float, head: Float, letters: Float) {
        val headH = (letters + 0.5f) * 1.5f
        val below = h - head - (if (head > 0) 12 else 0) - 14
        // The list's lines are as high as a finger's width at most; the ring
        // takes what they leave, up to its share of the width.
        val ringCap = (w * (if (h >= 380) 0.52f else 0.46f)).coerceAtMost(190f)
        var pitch = letters * 2.7f
        var ring = minOf(below - headH - n * pitch, ringCap)
        if (ring < 96f) {
            pitch = ((below - headH - minOf(96f, ringCap)) / n).coerceIn(letters * 1.45f, pitch)
            ring = minOf(below - headH - n * pitch, ringCap)
        }
        val listH = headH + n * pitch
        val parts = if (head > 0) 2 else 1
        val spare = (below - ring - listH).coerceAtLeast(0f)
        val grow = minOf(spare / parts, 24f)
        var y = py + (spare - grow * parts) / 2

        if (head > 0) {
            header(f, t, ink, k, x0, y, w, head, w >= 300 && h >= 250)
            y += head + 12 + grow
        }
        energy(x0 + ring / 2, y + ring / 2, ring, f, t, ink, true)
        val bx = x0 + ring + 18
        macroRows(list, bx, y + ring * 0.04f, x0 + w - bx, ring * 0.92f, t, ink, k, letters - 1)
        y += ring + 14 + grow
        dayLines(day, f.dayHead, x0, y, w, listH, t, ink, letters, pitch)
    }

    /** The macros beside each other: name, value against target, bar. */
    private fun Art.macroColumns(list: List<Glance.Total>, x: Float, y: Float, w: Float, h: Float, t: Art.Tones, ink: Art.Ink, k: Float) {
        val gap = 14f
        val cw = (w - gap * (list.size - 1)) / list.size
        val small = 11.5f * k
        val large = 13.5f * k
        for ((i, m) in list.withIndex()) {
            val cx = x + i * (cw + gap)
            words(cx, y + small * Art.CAP + 1, Fit.cut(ink, m.label, small, REGULAR, cw), small, REGULAR, t.muted)
            val value = m.value.ifBlank { "–" }
            val base = y + h - 6 - 7
            words(cx, base, value, large, BOLD, t.text)
            if (m.target.isNotEmpty()) {
                val rest = " / ${m.target} ${m.unit}"
                val vw = ink.width(value, large, BOLD)
                words(cx + vw, base, Fit.cut(ink, rest, small, REGULAR, cw - vw), small, REGULAR, t.muted)
            }
            val colour = t.of(m)
            bar(cx, y + h - 6, cw, 6f, m.percent, colour, t.tint(colour, if (t.dark) 0.28f else 0.18f))
        }
    }

    /** The macros as rows across: the name, a bar, and the value against its target at the end. */
    private fun Art.macroLines(list: List<Glance.Total>, x: Float, y: Float, w: Float, h: Float, t: Art.Tones, ink: Art.Ink, letters: Float) {
        val pitch = h / list.size
        val size = minOf(letters, pitch * 0.56f)
        val values = list.map { m -> m.value.ifBlank { "–" } to (if (m.target.isEmpty()) " ${m.unit}" else " / ${m.target} ${m.unit}") }
        val lw = minOf(list.maxOf { ink.width(it.label, size, REGULAR) }, w * 0.3f)
        val vw = minOf(values.maxOf { ink.width(it.first, size, BOLD) + ink.width(it.second, size - 1, REGULAR) }, w * 0.42f)
        for ((i, m) in list.withIndex()) {
            val cy = y + i * pitch + pitch / 2
            wordsAt(x, cy, Fit.cut(ink, m.label, size, REGULAR, lw), size, REGULAR, t.muted)
            val colour = t.of(m)
            bar(x + lw + 12, cy - 4, w - lw - vw - 24, 8f, m.percent, colour, t.tint(colour, if (t.dark) 0.28f else 0.18f))
            val (value, rest) = values[i]
            val rw = ink.width(rest, size - 1, REGULAR)
            wordsAt(x + w, cy, rest, size - 1, REGULAR, t.muted, END)
            wordsAt(x + w - rw, cy, value, size, BOLD, t.text, END)
        }
    }
}
