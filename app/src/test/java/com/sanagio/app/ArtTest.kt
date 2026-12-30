package com.sanagio.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The widgets' drawings at the sizes a home screen gives them: a grid of
 * four columns has cells of about 85, 180, 277 and 374 dp across and 100,
 * 214, 327 and 440 dp down (Vincent's phone), one of five about 60, 135,
 * 210 and 285 across. They are held to what went wrong before they were
 * drawings: nothing may leave the widget, no words may lie over other
 * words, and a widget may not stand half empty.
 *
 * With FOOD_DIARY_ART=<folder> the tests also write the drawings as
 * pictures (ArtShots), a sheet a widget with every size on it, and the
 * previews of the widget picker under previews/, which belong in
 * res/drawable-nodpi: look at them after any change to a drawing.
 */
class ArtTest {
    private val out: File? = System.getenv("FOOD_DIARY_ART")?.takeIf { it.isNotEmpty() }?.let(::File)

    private fun day(vararg items: Glance.Item) = Glance.Day(items.count { it.done }, items.size, items.toList())

    private val usual = Glance(
        totals = listOf(
            Glance.Total("kcal", "Energy", "1000", "2500", "kcal", 40, ""),
            Glance.Total("protein", "Protein", "36", "100", "g", 36, ""),
            Glance.Total("carbs", "Carbs", "97", "300", "g", 32, ""),
            Glance.Total("fat", "Fat", "55", "100", "g", 55, ""),
        ),
        day = day(Glance.Item("Daily routine", "7 of 13", false), Glance.Item("Meals", "1 of 3", false), Glance.Item("Sleep", "9 h 30 min", true)),
        drinks = null,
        routine = null,
    )

    private fun facts(g: Glance?) = TodayArt.Facts(g, "Thu 24 Dec", "10:23", g?.day?.let { "Your day · ${it.done} of ${it.of}" } ?: "", "waiting for the diary")

    private val sizes = listOf(
        85 to 100, 180 to 100, 277 to 100, 374 to 100,
        180 to 214, 277 to 214, 374 to 214,
        277 to 327, 374 to 327, 374 to 440,
        60 to 85, 135 to 85, 210 to 85, 285 to 85, 285 to 180,
    )

    private val drunk = Glance.Drinks("750", "2000", "ml", 38, false, 250, "250 ml")

    private val morning = Glance.Slot(
        "morning", "Morning",
        listOf(
            Glance.Taken(1, "Vitamin D", "25 µg", true), Glance.Taken(2, "Magnesium", "300 mg", true), Glance.Taken(3, "Omega 3", "1 capsule", false),
            Glance.Taken(4, "Creatine", "5 g", false), Glance.Taken(5, "Multivitamin", "1 tablet", false), Glance.Taken(6, "Zinc", "15 mg", false), Glance.Taken(7, "Probiotic", "", false),
        ),
    )
    private val evening = Glance.Slot("evening", "Evening", listOf(Glance.Taken(8, "Magnesium", "300 mg", false), Glance.Taken(9, "Ashwagandha", "", false)))

    private val german = Glance(
        totals = listOf(
            Glance.Total("kcal", "Energie", "10460", "12550", "kJ", 83, "near"),
            Glance.Total("protein", "Eiweiß", "136", "100", "g", 100, "over"),
            Glance.Total("carbs", "Kohlenhydrate", "297", "300", "g", 99, ""),
            Glance.Total("fat", "Fett", "155", "100", "g", 100, "high"),
        ),
        day = day(
            Glance.Item("Tägliche Routine", "12 von 13", false), Glance.Item("Mahlzeiten", "3 von 4", false), Glance.Item("Schlaf", "7 Std. 45 Min.", true),
            Glance.Item("Getränke", "1,75 / 2 l", false), Glance.Item("Sport", "Krafttraining", true),
        ),
        drinks = Glance.Drinks("1750", "2000", "ml", 88, false, 250, "250 ml"),
        routine = null,
    )
    private val bare = Glance(listOf(Glance.Total("kcal", "Energy", "", "", "kcal", 0, "")), null, null, null)
    private val noDay = Glance(usual.totals, null, null, null)

    private fun shots(tones: Art.Tones, sizes: List<Pair<Int, Int>>, draw: (Float, Float) -> Art) =
        sizes.map { (w, h) -> "$w × $h" to ArtShots.picture(draw(w.toFloat(), h.toFloat()), tones, 2f) }

    private fun sheet(name: String, columns: Int, sizes: List<Pair<Int, Int>>, draw: (Float, Float, Art.Tones) -> Art) {
        val dir = out ?: return
        ArtShots.sheet(File(dir, "$name.png"), columns, 2f, shots(ArtShots.light, sizes) { w, h -> draw(w, h, ArtShots.light) })
        ArtShots.sheet(File(dir, "$name-dark.png"), columns, 2f, shots(ArtShots.dark, sizes) { w, h -> draw(w, h, ArtShots.dark) })
    }

    private fun preview(name: String, art: Art) {
        val dir = out ?: return
        ArtShots.write(File(dir, "previews/$name.png"), ArtShots.picture(art, ArtShots.light, 2f))
    }

    // ---- What a drawing is held to

    /** Left, top, right, bottom of what an op draws. */
    private fun box(op: Art.Op): FloatArray? = when (op) {
        is Art.Fill -> box(op.shape, 0f)
        is Art.Line -> box(op.shape, op.width / 2)
        is Art.Words -> {
            val w = ArtShots.ink.width(op.text, op.size, op.weight)
            val x = op.x - (if (op.align == Art.MIDDLE) w / 2 else if (op.align == Art.END) w else 0f)
            floatArrayOf(x, op.y - op.size * Art.CAP, x + w, op.y + op.size * 0.2f)
        }
        // What is drawn within a shape cannot leave it.
        is Art.Within -> box(op.shape, 0f)
    }

    private fun box(s: Art.Shape, pen: Float): FloatArray = when (s) {
        is Art.Box -> floatArrayOf(s.x - pen, s.y - pen, s.x + s.w + pen, s.y + s.h + pen)
        is Art.Circle -> floatArrayOf(s.cx - s.r - pen, s.cy - s.r - pen, s.cx + s.r + pen, s.cy + s.r + pen)
        is Art.Arc -> floatArrayOf(s.cx - s.r - pen, s.cy - s.r - pen, s.cx + s.r + pen, s.cy + s.r + pen)
        is Art.Path -> {
            val xs = mutableListOf<Float>()
            val ys = mutableListOf<Float>()
            var i = 0
            while (i < s.steps.size) {
                val n = when (s.steps[i]) { Art.M, Art.L -> 1; Art.Q -> 2; Art.C -> 3; else -> 0 }
                for (k in 0 until n) { xs += s.steps[i + 1 + 2 * k]; ys += s.steps[i + 2 + 2 * k] }
                i += 1 + 2 * n
            }
            floatArrayOf(xs.min() - pen, ys.min() - pen, xs.max() + pen, ys.max() + pen)
        }
    }

    /**
     * Nothing leaves the widget or comes nearer than edge to its sides, no
     * words lie over other words, and what is drawn spans at least the
     * shares across and down of the widget (0 for a drawing that may be
     * small). what names the drawing in a failure.
     */
    private fun hold(what: String, art: Art, edge: Float, across: Float, down: Float) {
        var l = art.width
        var t = art.height
        var r = 0f
        var b = 0f
        val words = mutableListOf<Pair<Art.Words, FloatArray>>()
        for (op in art.ops) {
            val x = box(op) ?: continue
            if (op !is Art.Within) {
                assertTrue("$what: ${describe(op)} leaves the widget (${x.joinToString()})", x[0] >= edge - 0.5f && x[1] >= edge - 0.5f && x[2] <= art.width - edge + 0.5f && x[3] <= art.height - edge + 0.5f)
                l = minOf(l, x[0]); t = minOf(t, x[1]); r = maxOf(r, x[2]); b = maxOf(b, x[3])
            }
            if (op is Art.Words) words += op to x
        }
        for (i in words.indices) for (j in i + 1 until words.size) {
            val p = words[i].second
            val q = words[j].second
            val over = p[0] < q[2] - 0.5f && q[0] < p[2] - 0.5f && p[1] < q[3] - 0.5f && q[1] < p[3] - 0.5f
            assertTrue("$what: \"${words[i].first.text}\" lies over \"${words[j].first.text}\"", !over)
        }
        assertTrue("$what: the drawing spans ${(r - l) / art.width} of the width, less than $across", (r - l) / art.width >= across)
        assertTrue("$what: the drawing spans ${(b - t) / art.height} of the height, less than $down", (b - t) / art.height >= down)
    }

    private fun describe(op: Art.Op): String = if (op is Art.Words) "\"${op.text}\"" else op.javaClass.simpleName

    private fun cut(art: Art): List<String> = art.ops.filterIsInstance<Art.Words>().map { it.text }.filter { it.endsWith("…") }

    @Test
    fun todayFillsItsRoomAtEverySize() {
        for ((w, h) in sizes) {
            val art = TodayArt.draw(w.toFloat(), h.toFloat(), facts(usual), ArtShots.light, ArtShots.ink)
            // A cell has the ring and little else; from two cells on the
            // drawing reaches from edge to edge and most of the way down.
            val wide = w >= 170
            hold("today $w × $h", art, 5f, if (wide) 0.84f else 0.6f, if (h > 380) 0.74f else if (h >= 100) 0.78f else 0.7f)
        }
    }

    @Test
    fun todayHoldsWhateverTheDayIs() {
        for ((name, g) in listOf("german" to german, "bare" to bare, "no day" to noDay, "nothing" to null)) {
            for (letters in listOf(1f, 1.3f)) {
                for ((w, h) in sizes) {
                    val f = facts(g)
                    val art = TodayArt.draw(w.toFloat(), h.toFloat(), TodayArt.Facts(f.glance, f.date, f.stamp, f.dayHead, f.waiting, letters), ArtShots.light, ArtShots.ink)
                    hold("today $name ×$letters $w × $h", art, 4f, 0f, 0f)
                }
            }
        }
    }

    @Test
    fun todayCutsNoWordAtTheSizesItIsPlacedAt() {
        // On Vincent's phone "Daily routine 7 of 13" was wrapped at four
        // cells by three and cut at four by one.
        for ((w, h) in listOf(374 to 100, 277 to 214, 374 to 214, 277 to 327, 374 to 327, 374 to 440)) {
            val art = TodayArt.draw(w.toFloat(), h.toFloat(), facts(usual), ArtShots.light, ArtShots.ink)
            assertEquals("today $w × $h", emptyList<String>(), cut(art))
            val texts = art.ops.filterIsInstance<Art.Words>().map { it.text }
            for (want in listOf("Daily routine", "7 of 13", "9 h 30 min", "1000")) assertTrue("today $w × $h has no \"$want\"", want in texts)
        }
    }

    @Test
    fun theOtherWidgetsFillTheirRoom() {
        for ((w, h) in listOf(85 to 100, 180 to 100, 277 to 100, 374 to 100, 60 to 85, 135 to 85, 210 to 85, 277 to 214)) {
            val n = Sizes.quickButtons(w)
            hold("quick $w × $h", QuickArt.draw(w.toFloat(), h.toFloat(), listOf("Log", "Photo", "Memo").take(n), ArtShots.light, ArtShots.ink), 7f, 0.7f, 0.8f)
        }
        for ((w, h) in listOf(85 to 100, 180 to 100, 277 to 100, 374 to 100, 60 to 85, 135 to 85, 180 to 214, 85 to 214)) {
            for (d in listOf(drunk, null)) {
                for (failed in listOf("", "Not logged. Tap again.")) {
                    val art = DrinkArt.draw(w.toFloat(), h.toFloat(), DrinkArt.Facts(d, "Drinks", "250 ml", false, failed), ArtShots.light, ArtShots.ink)
                    hold("drink $w × $h", art, 5f, if (w >= 130) 0.8f else 0.4f, if (w >= 130) 0.4f else 0.2f)
                }
            }
        }
        val whole = Glance.Routine(2, 9, listOf(morning, evening))
        for ((w, h) in listOf(180 to 100, 277 to 100, 374 to 100, 180 to 214, 277 to 214, 374 to 214, 374 to 327, 135 to 180, 374 to 440)) {
            hold("routine $w × $h", routine(w.toFloat(), h.toFloat(), ArtShots.light, whole), 5f, 0.78f, if (h > 380 || h <= 100) 0.65f else 0.75f)
            hold("routine of two $w × $h", routine(w.toFloat(), h.toFloat(), ArtShots.light, Glance.Routine(0, 2, listOf(evening))), 5f, 0.78f, 0f)
        }
        for ((w, h) in listOf(60 to 85, 85 to 100, 180 to 100, 277 to 100, 374 to 214)) {
            hold("note $w × $h", NoteArt.draw(w.toFloat(), h.toFloat(), "No daily routine yet. Tap to give an item one.", false, ArtShots.light, ArtShots.ink), 3f, 0f, 0f)
        }
    }

    @Test
    fun theRoutineHoldsTheDaysOtherMomentsWhereThereIsRoom() {
        val whole = Glance.Routine(2, 9, listOf(morning, evening))
        fun plan(w: Int, h: Int, stretch: Boolean = true) = RoutineArt.plan(w.toFloat(), h.toFloat(), whole, 0, stretch) { it.label }
        // Four cells by two: the morning's seven in two columns, and no room for the evening.
        val usual = plan(374, 214)
        assertEquals(2, usual.columns)
        assertEquals(listOf(2, 2, 2, 1), usual.rows.map { it.items.size })
        assertEquals(0, usual.left)
        // Four by three: the evening under it, below its name.
        val high = plan(374, 327)
        assertEquals(listOf(null, null, null, null, "Evening", null), high.rows.map { it.label })
        assertEquals("evening", high.rows.last().slot)
        assertEquals(listOf("Magnesium", "Ashwagandha"), high.rows.last().items.map { it.name })
        // What is open comes before what is ticked, and a low widget says how many it leaves out.
        val low = plan(374, 100)
        assertEquals(listOf("Omega 3", "Creatine"), low.rows.single().items.map { it.name })
        assertEquals(5, low.left)
        // A routine that fits in one column has a line an item, with its dose.
        val two = RoutineArt.plan(374f, 214f, Glance.Routine(0, 2, listOf(evening)), 0, true) { it.label }
        assertEquals(1, two.columns)
        assertEquals(2, two.rows.size)
        // Rows are as high as the widget lets them be, and 30 dp where the views over them cannot follow.
        assertEquals(30f, plan(374, 214, stretch = false).rowHeight)
        assertTrue(usual.rowHeight > 36f)
        // Never more rows than the widget is high, or than the layout has.
        for (h in listOf(40, 100, 214, 327, 440, 900)) {
            val p = plan(374, h)
            assertTrue("$h", p.rows.size <= RoutineArt.ROWS)
            assertTrue("$h", h < 100 || 2 * RoutineArt.PAD_Y + RoutineArt.HEAD + p.rows.size * p.rowHeight <= h + 0.5f)
        }
    }

    @Test
    fun theDrinkButtonIsWhereItsTapIsTaken() {
        assertEquals(DrinkArt.Button.ALL, DrinkArt.button(85f, 100f))
        assertEquals(DrinkArt.Button.END_NARROW, DrinkArt.button(180f, 100f))
        assertEquals(DrinkArt.Button.END_WIDE, DrinkArt.button(277f, 100f))
        assertEquals(DrinkArt.Button.BOTTOM, DrinkArt.button(180f, 214f))
        assertEquals(DrinkArt.Button.ALL, DrinkArt.button(85f, 214f))
    }

    @Test
    fun wordsAreCutToTheirRoom() {
        val ink = Art.Ink { text, size, _ -> text.length * size / 2 }
        assertEquals("Daily routine", Fit.cut(ink, "Daily routine", 10f, Art.REGULAR, 65f))
        assertEquals("Daily ro…", Fit.cut(ink, "Daily routine", 10f, Art.REGULAR, 45f))
        assertEquals("", Fit.cut(ink, "Daily routine", 10f, Art.REGULAR, 4f))
        assertEquals(12f, Fit.size(ink, "1000", Art.BOLD, 24f, 20f, 9f))
        assertEquals(9f, Fit.size(ink, "1000", Art.BOLD, 4f, 20f, 9f))
        assertEquals(listOf("Tap to connect", "the widgets"), NoteArt.wrap("Tap to connect the widgets", 10f, 70f, ink))
        assertEquals(0xFF2F6F4E.toInt(), Art.colour("#2f6f4e"))
        assertEquals(null, Art.colour("2f6f4e"))
        assertEquals(null, Art.colour("#2f6f4"))
    }

    // ---- The pictures

    @Test
    fun todayAtEverySize() {
        sheet("today", 3, sizes) { w, h, t -> TodayArt.draw(w, h, facts(usual), t, ArtShots.ink) }
        sheet("today-german", 3, sizes) { w, h, t -> TodayArt.draw(w, h, facts(german), t, ArtShots.ink) }
        sheet("today-bare", 3, sizes) { w, h, t -> TodayArt.draw(w, h, facts(if (w > 200) noDay else bare), t, ArtShots.ink) }
        preview("preview_today", TodayArt.draw(374f, 214f, facts(usual), ArtShots.light, ArtShots.ink))
    }

    @Test
    fun quickAtEverySize() {
        sheet("quick", 4, listOf(85 to 100, 180 to 100, 277 to 100, 374 to 100, 60 to 85, 135 to 85, 210 to 85, 277 to 214, 85 to 45, 180 to 45)) { w, h, t ->
            val n = Sizes.quickButtons(w.toInt())
            val named = Sizes.quickLabels(h.toInt())
            QuickArt.draw(w, h, listOf("Log", "Photo", "Memo").take(n).map { if (named) it else "" }, t, ArtShots.ink)
        }
        preview("preview_quick", QuickArt.draw(277f, 100f, listOf("Log", "Photo", "Memo"), ArtShots.light, ArtShots.ink))
    }

    @Test
    fun drinkAtEverySize() {
        val sizes = listOf(85 to 100, 180 to 100, 277 to 100, 374 to 100, 60 to 85, 135 to 85, 180 to 214, 85 to 214)
        sheet("drink", 4, sizes) { w, h, t -> DrinkArt.draw(w, h, DrinkArt.Facts(drunk, "Drinks", "250 ml", false, ""), t, ArtShots.ink) }
        sheet("drink-none", 4, sizes) { w, h, t -> DrinkArt.draw(w, h, DrinkArt.Facts(null, "Drinks", "250 ml", false, ""), t, ArtShots.ink) }
        sheet("drink-failed", 4, sizes) { w, h, t -> DrinkArt.draw(w, h, DrinkArt.Facts(drunk, "Drinks", "250 ml", false, if (w < 230) "Tap again" else "Not logged. Tap again."), t, ArtShots.ink) }
        preview("preview_drink", DrinkArt.draw(277f, 100f, DrinkArt.Facts(drunk, "Drinks", "250 ml", false, ""), ArtShots.light, ArtShots.ink))
    }

    private fun routine(w: Float, h: Float, t: Art.Tones, r: Glance.Routine): Art {
        val first = r.slots.indexOfFirst { it.open > 0 }.coerceAtLeast(0)
        val slot = r.slots[first]
        val plan = RoutineArt.plan(w, h, r, first, true) { "${it.label} · ${it.done} of ${it.items.size}" }
        val open = r.current() != null
        val head = if (open) "${slot.label} · ${slot.done} of ${slot.items.size}" else "All ticked off for today"
        return RoutineArt.draw(w, h, RoutineArt.Facts(head, slot.label, false, if (open) "All" else "", slot.done * 100 / slot.items.size), plan, t, ArtShots.ink)
    }

    @Test
    fun routineAtEverySize() {
        val sizes = listOf(180 to 100, 277 to 100, 374 to 100, 180 to 214, 277 to 214, 374 to 214, 374 to 327, 135 to 180, 374 to 440)
        sheet("routine", 3, sizes) { w, h, t -> routine(w, h, t, Glance.Routine(2, 9, listOf(morning, evening))) }
        sheet("routine-few", 3, sizes) { w, h, t -> routine(w, h, t, Glance.Routine(0, 2, listOf(evening))) }
        preview("preview_routine", routine(374f, 214f, ArtShots.light, Glance.Routine(2, 9, listOf(morning, evening))))
    }

    @Test
    fun notesAtEverySize() {
        val sizes = listOf(85 to 100, 180 to 100, 277 to 100, 374 to 214)
        sheet("note", 4, sizes) { w, h, t -> NoteArt.draw(w, h, "Tap to connect the widgets", false, t, ArtShots.ink) }
        sheet("note-done", 4, sizes) { w, h, t -> NoteArt.draw(w, h, "All ticked off for today", true, t, ArtShots.ink) }
    }
}
