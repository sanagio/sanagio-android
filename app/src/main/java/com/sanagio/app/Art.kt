package com.sanagio.app

/**
 * A widget as a drawing: shapes and words with their places, in dp, made
 * for the exact room a widget has. The widgets were views laid out by
 * Android, which wrapped and centred what they were given and left the
 * rest of the room white; a drawing is laid out here, where the room and
 * the width of every word are known, so it fills what it has.
 *
 * Plain Kotlin: what draws it is another matter (ArtPainter on a phone, a
 * test's own painter for the pictures that are looked at before a build
 * goes out, ArtTest).
 */
class Art(val width: Float, val height: Float) {
    val ops = mutableListOf<Op>()

    sealed interface Op

    /** A shape filled with a colour. */
    class Fill(val shape: Shape, val colour: Int) : Op

    /** A shape's outline, with round ends and joins. */
    class Line(val shape: Shape, val colour: Int, val width: Float) : Op

    /** Words on one line: y is the baseline, x the start, middle or end by align. */
    class Words(val x: Float, val y: Float, val text: String, val size: Float, val weight: Int, val colour: Int, val align: Int) : Op

    /** What is drawn inside a shape only. */
    class Within(val shape: Shape, val ops: List<Op>) : Op

    sealed interface Shape

    /** A box with round corners. */
    class Box(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float) : Shape

    class Circle(val cx: Float, val cy: Float, val r: Float) : Shape

    /** Part of a circle's line: from 0 at the top, clockwise, in degrees. */
    class Arc(val cx: Float, val cy: Float, val r: Float, val from: Float, val sweep: Float) : Shape

    /** A path: M x y, L x y, Q cx cy x y, C c1x c1y c2x c2y x y and Z, as numbers after a letter's code. */
    class Path(val steps: FloatArray) : Shape

    /** Says how wide words come out, which only what draws them knows. */
    fun interface Ink {
        fun width(text: String, size: Float, weight: Int): Float
    }

    /** The colours a drawing is made in: one set for light and one for dark. */
    class Tones(
        val surface: Int,
        val text: Int,
        val muted: Int,
        val accent: Int,
        val onAccent: Int,
        val protein: Int,
        val carbs: Int,
        val fat: Int,
        val water: Int,
        val warn: Int,
        val over: Int,
        val danger: Int,
        val dark: Boolean,
    ) {
        /** The accent as a tint of the ground: a ring's track, a tile. */
        val soft: Int get() = mix(accent, surface, if (dark) 0.24f else 0.14f)

        /** A fainter tint, for a panel behind something. */
        val wash: Int get() = mix(accent, surface, if (dark) 0.13f else 0.07f)

        /** A thin line or an empty tick's edge. */
        val faint: Int get() = mix(muted, surface, 0.45f)

        fun tint(colour: Int, share: Float): Int = mix(colour, surface, share)

        /** The colour of a value by how it stands against its target. */
        fun state(state: String, usual: Int): Int = when (state) {
            "high" -> danger
            "over" -> over
            "near" -> warn
            else -> usual
        }
    }

    companion object {
        const val START = 0
        const val MIDDLE = 1
        const val END = 2

        const val REGULAR = 400
        const val MEDIUM = 500
        const val BOLD = 700

        const val M = 0f
        const val L = 1f
        const val Q = 2f
        const val C = 3f
        const val Z = 4f

        /** How far capitals and digits rise above the baseline, as a share of the letter size. */
        const val CAP = 0.72f

        /** share of a over b, both opaque. */
        fun mix(a: Int, b: Int, share: Float): Int {
            val s = share.coerceIn(0f, 1f)
            fun ch(shift: Int): Int = Math.round(((a shr shift) and 0xFF) * s + ((b shr shift) and 0xFF) * (1 - s))
            return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }

        /** "#2f6f4e" as a colour, null for anything else. */
        fun colour(hex: String?): Int? {
            if (hex == null || hex.length != 7 || hex[0] != '#') return null
            val v = hex.substring(1).toIntOrNull(16) ?: return null
            return (0xFF shl 24) or v
        }
    }

    // ---- What the drawings are put together from

    fun fill(shape: Shape, colour: Int) {
        ops += Fill(shape, colour)
    }

    fun line(shape: Shape, colour: Int, width: Float) {
        ops += Line(shape, colour, width)
    }

    /** Words whose baseline is y. */
    fun words(x: Float, y: Float, text: String, size: Float, weight: Int, colour: Int, align: Int = START) {
        if (text.isNotEmpty()) ops += Words(x, y, text, size, weight, colour, align)
    }

    /** Words whose capitals have their middle at cy. */
    fun wordsAt(x: Float, cy: Float, text: String, size: Float, weight: Int, colour: Int, align: Int = START) =
        words(x, cy + size * CAP / 2, text, size, weight, colour, align)

    /** What draw adds is only seen inside the shape. */
    fun within(shape: Shape, draw: Art.() -> Unit) {
        val inner = Art(width, height)
        inner.draw()
        ops += Within(shape, inner.ops)
    }

    /** A bar with round ends: a track, and so much of it filled. */
    fun bar(x: Float, y: Float, w: Float, h: Float, percent: Int, colour: Int, track: Int) {
        fill(Box(x, y, w, h, h / 2), track)
        val p = percent.coerceIn(0, 100)
        if (p > 0) fill(Box(x, y, maxOf(h, w * p / 100f), h, h / 2), colour)
    }

    /** A ring: a track, and so much of it drawn from the top. */
    fun ring(cx: Float, cy: Float, size: Float, percent: Int, colour: Int, track: Int, stroke: Float = size * 0.105f) {
        val r = (size - stroke) / 2
        line(Circle(cx, cy, r), track, stroke)
        val p = percent.coerceIn(0, 100)
        if (p > 0) line(Arc(cx, cy, r, 0f, 360f * p / 100f), colour, stroke)
    }

    /** A tick's badge: filled with a tick when done, an empty circle when open. */
    fun tick(cx: Float, cy: Float, size: Float, done: Boolean, t: Tones) {
        val r = size / 2
        if (!done) {
            line(Circle(cx, cy, r - 0.75f), t.faint, 1.5f)
            return
        }
        fill(Circle(cx, cy, r), t.accent)
        val u = size / 16f
        line(Path(floatArrayOf(M, cx - 3.6f * u, cy + 0.3f * u, L, cx - 1.1f * u, cy + 2.8f * u, L, cx + 3.8f * u, cy - 2.6f * u)), t.onAccent, 1.8f * u)
    }
}

/**
 * Fitting words to their room: the largest of a few sizes at which they
 * fit, and the words cut short with an ellipsis when none does.
 */
object Fit {
    /** text as it fits into width at size: itself, or cut with an ellipsis. */
    fun cut(ink: Art.Ink, text: String, size: Float, weight: Int, width: Float): String {
        if (width <= 0f) return ""
        if (ink.width(text, size, weight) <= width) return text
        var end = text.length
        while (end > 1) {
            end--
            val s = text.substring(0, end).trimEnd() + "…"
            if (ink.width(s, size, weight) <= width) return s
        }
        return ""
    }

    /** The largest size from max down to min, in steps of half, at which text fits width; min when none does. */
    fun size(ink: Art.Ink, text: String, weight: Int, width: Float, max: Float, min: Float): Float {
        var s = max
        while (s > min) {
            if (ink.width(text, s, weight) <= width) return s
            s -= 0.5f
        }
        return min
    }
}
