package com.sanagio.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews

/**
 * Puts a widget's drawing (Art) on the home screen: as a picture, twice,
 * one in the colours of a light screen and one in those of a dark one.
 * The widget's layout shows the one that fits the phone's theme at that
 * moment (the two pictures' views are seen or not by a value that differs
 * between values and values-night), so a phone that turns dark in the
 * evening needs no new drawing from the app, which is not told of it.
 */
object ArtPainter {
    private val faces = HashMap<Int, Typeface>()

    private fun face(weight: Int): Typeface = faces.getOrPut(weight) { Typeface.create(Typeface.DEFAULT, weight, false) }

    /** The width of words as the phone's own letters have it. */
    val ink = object : Art.Ink {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

        @Synchronized
        override fun width(text: String, size: Float, weight: Int): Float {
            // Measured large and brought back: small sizes are rounded to whole pixels.
            paint.textSize = size * 8
            paint.typeface = face(weight)
            return paint.measureText(text) / 8
        }
    }

    /**
     * The colours of a light or a dark screen, as the app's resources have
     * them for it; accent is the member's own theme where the server said
     * it (a glance's accents), else the app's.
     */
    fun tones(c: Context, night: Boolean, accent: Int?): Art.Tones {
        val conf = Configuration(c.resources.configuration)
        conf.uiMode = (conf.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        val r = c.createConfigurationContext(conf)
        val a = accent ?: r.getColor(R.color.accent)
        return Art.Tones(
            surface = r.getColor(R.color.surface),
            text = r.getColor(R.color.text),
            muted = r.getColor(R.color.muted),
            accent = a,
            onAccent = if (accent == null) r.getColor(R.color.on_accent) else onAccent(a),
            protein = r.getColor(R.color.protein),
            carbs = r.getColor(R.color.carbs),
            fat = r.getColor(R.color.fat),
            water = r.getColor(R.color.water),
            warn = r.getColor(R.color.warn),
            over = r.getColor(R.color.over),
            danger = r.getColor(R.color.danger),
            dark = night,
        )
    }

    /** What is written on an accent: white on a dark one, a dark shade of it on a light one. */
    fun onAccent(accent: Int): Int = if (Bars.light(accent)) Art.mix(accent, 0xFF000000.toInt(), 0.16f) else 0xFFFFFFFF.toInt()

    /** How much larger the phone writes, for a drawing's letters. */
    fun letters(c: Context): Float = c.resources.configuration.fontScale

    /**
     * Draws for a widget of w by h dp and hands both pictures to its
     * views (art_light and art_dark, which every widget's layout has).
     * accents: the member's accent for light and for dark, where known.
     * says: what the drawing shows, in words, for a screen reader.
     * night: for a member who reads the diary dark or light whatever the
     * phone says, both pictures are that one, on a ground of its own (the
     * layout's ground follows the phone); null follows the phone.
     */
    fun show(c: Context, v: RemoteViews, w: Int, h: Int, accents: Pair<Int, Int>?, says: String, night: Boolean? = null, draw: (Art.Tones, Art.Ink, Float) -> Art) {
        val k = letters(c)
        if (night != null) {
            val t = tones(c, night, if (night) accents?.second else accents?.first)
            val picture = bitmap(c, draw(t, ink, k), t.surface)
            v.setImageViewBitmap(R.id.art_light, picture)
            v.setImageViewBitmap(R.id.art_dark, picture)
            v.setContentDescription(R.id.art_light, says)
            v.setContentDescription(R.id.art_dark, says)
            return
        }
        v.setImageViewBitmap(R.id.art_light, bitmap(c, draw(tones(c, false, accents?.first), ink, k)))
        v.setImageViewBitmap(R.id.art_dark, bitmap(c, draw(tones(c, true, accents?.second), ink, k)))
        v.setContentDescription(R.id.art_light, says)
        v.setContentDescription(R.id.art_dark, says)
    }

    /**
     * The drawing as a picture at the screen's own sharpness. A widget's
     * pictures may together take no more memory than a screen and a half
     * of pixels, or Android refuses the update: a widget that covers most
     * of the screen is drawn a little less sharp, so that two fit.
     */
    fun bitmap(c: Context, art: Art, ground: Int? = null): Bitmap {
        val m = c.resources.displayMetrics
        var scale = m.density
        val most = 0.6f * m.widthPixels * m.heightPixels
        val want = art.width * art.height * scale * scale
        if (want > most && most > 0) scale *= Math.sqrt((most / want).toDouble()).toFloat()
        val bitmap = Bitmap.createBitmap(
            Math.round(art.width * scale).coerceAtLeast(1),
            Math.round(art.height * scale).coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        // A ground of the drawing's own, where it is not the layout's.
        if (ground != null) paint(canvas, listOf(Art.Fill(Art.Box(0f, 0f, art.width, art.height, WIDGET_RADIUS), ground)))
        paint(canvas, art.ops)
        return bitmap
    }

    private fun path(s: Art.Shape): Path {
        val p = Path()
        when (s) {
            is Art.Box -> p.addRoundRect(RectF(s.x, s.y, s.x + s.w, s.y + s.h), s.r, s.r, Path.Direction.CW)
            is Art.Circle -> p.addCircle(s.cx, s.cy, s.r, Path.Direction.CW)
            // Android counts from three o'clock, with the clock.
            is Art.Arc -> p.addArc(RectF(s.cx - s.r, s.cy - s.r, s.cx + s.r, s.cy + s.r), s.from - 90f, s.sweep.coerceIn(-359.9f, 359.9f))
            is Art.Path -> {
                val v = s.steps
                var i = 0
                while (i < v.size) {
                    when (v[i]) {
                        Art.M -> { p.moveTo(v[i + 1], v[i + 2]); i += 3 }
                        Art.L -> { p.lineTo(v[i + 1], v[i + 2]); i += 3 }
                        Art.Q -> { p.quadTo(v[i + 1], v[i + 2], v[i + 3], v[i + 4]); i += 5 }
                        Art.C -> { p.cubicTo(v[i + 1], v[i + 2], v[i + 3], v[i + 4], v[i + 5], v[i + 6]); i += 7 }
                        else -> { p.close(); i += 1 }
                    }
                }
            }
        }
        return p
    }

    private fun paint(canvas: Canvas, ops: List<Art.Op>) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        for (op in ops) {
            when (op) {
                is Art.Fill -> {
                    paint.style = Paint.Style.FILL
                    paint.color = op.colour
                    canvas.drawPath(path(op.shape), paint)
                }
                is Art.Line -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = op.width
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeJoin = Paint.Join.ROUND
                    paint.color = op.colour
                    canvas.drawPath(path(op.shape), paint)
                }
                is Art.Words -> {
                    paint.style = Paint.Style.FILL
                    paint.color = op.colour
                    paint.textSize = op.size
                    paint.typeface = face(op.weight)
                    paint.textAlign = when (op.align) {
                        Art.MIDDLE -> Paint.Align.CENTER
                        Art.END -> Paint.Align.RIGHT
                        else -> Paint.Align.LEFT
                    }
                    canvas.drawText(op.text, op.x, op.y, paint)
                }
                is Art.Within -> {
                    canvas.save()
                    canvas.clipPath(path(op.shape))
                    paint(canvas, op.ops)
                    canvas.restore()
                }
            }
        }
    }
}
