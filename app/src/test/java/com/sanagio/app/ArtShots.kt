package com.sanagio.app

import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.geom.AffineTransform
import java.awt.geom.Arc2D
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Draws a widget's drawing (Art) without a phone, with Java's own
 * graphics: the pictures the widgets are looked at in before a build goes
 * out, and the previews the widget picker shows (res/drawable-nodpi). The
 * letters are a font of this computer and not the phone's, so a word is a
 * little wider or narrower than there; the layout is the same code.
 */
object ArtShots {
    init {
        System.setProperty("java.awt.headless", "true")
    }

    private val family: String by lazy {
        val have = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames.toSet()
        listOf("Roboto", "Inter", "Adwaita Sans", "Liberation Sans", "DejaVu Sans").firstOrNull { it in have } ?: Font.SANS_SERIF
    }

    private fun font(size: Float, weight: Int): Font = when {
        weight >= 600 -> Font(family, Font.BOLD, 1)
        weight >= 500 && family == "Inter" -> Font("Inter Medium", Font.PLAIN, 1)
        else -> Font(family, Font.PLAIN, 1)
    }.deriveFont(size)

    private val context = FontRenderContext(AffineTransform(), true, true)

    /** The width of words in this computer's font. */
    val ink = Art.Ink { text, size, weight -> font(size, weight).getStringBounds(text, context).width.toFloat() }

    val light = Art.Tones(
        surface = 0xFFFFFFFF.toInt(), text = 0xFF1C211E.toInt(), muted = 0xFF646A66.toInt(), accent = 0xFF2F6F4E.toInt(), onAccent = 0xFFFFFFFF.toInt(),
        protein = 0xFF3B6FB6.toInt(), carbs = 0xFFC98A2B.toInt(), fat = 0xFFB4463A.toInt(), water = 0xFF3B8FD0.toInt(),
        warn = 0xFFA8761F.toInt(), over = 0xFFC86A12.toInt(), danger = 0xFFB4463A.toInt(), dark = false,
    )
    val dark = Art.Tones(
        surface = 0xFF1C2124.toInt(), text = 0xFFE8EAE6.toInt(), muted = 0xFF9BA39E.toInt(), accent = 0xFF5FB58A.toInt(), onAccent = 0xFF10231A.toInt(),
        protein = 0xFF7FA6DE.toInt(), carbs = 0xFFDDAA55.toInt(), fat = 0xFFE07A6E.toInt(), water = 0xFF5AA7E0.toInt(),
        warn = 0xFFD9A441.toInt(), over = 0xFFE08A3C.toInt(), danger = 0xFFE07A6E.toInt(), dark = true,
    )

    private fun shape(s: Art.Shape): java.awt.Shape = when (s) {
        is Art.Box -> RoundRectangle2D.Float(s.x, s.y, s.w, s.h, s.r * 2, s.r * 2)
        is Art.Circle -> Ellipse2D.Float(s.cx - s.r, s.cy - s.r, s.r * 2, s.r * 2)
        // Java counts from three o'clock against the clock.
        is Art.Arc -> Arc2D.Float(s.cx - s.r, s.cy - s.r, s.r * 2, s.r * 2, 90f - s.from, -s.sweep, Arc2D.OPEN)
        is Art.Path -> Path2D.Float().also { p ->
            var i = 0
            val v = s.steps
            while (i < v.size) {
                when (v[i]) {
                    Art.M -> { p.moveTo(v[i + 1], v[i + 2]); i += 3 }
                    Art.L -> { p.lineTo(v[i + 1], v[i + 2]); i += 3 }
                    Art.Q -> { p.quadTo(v[i + 1], v[i + 2], v[i + 3], v[i + 4]); i += 5 }
                    Art.C -> { p.curveTo(v[i + 1], v[i + 2], v[i + 3], v[i + 4], v[i + 5], v[i + 6]); i += 7 }
                    else -> { p.closePath(); i += 1 }
                }
            }
        }
    }

    private fun paint(g: Graphics2D, ops: List<Art.Op>) {
        for (op in ops) {
            when (op) {
                is Art.Fill -> {
                    g.color = Color(op.colour, true)
                    g.fill(shape(op.shape))
                }
                is Art.Line -> {
                    g.color = Color(op.colour, true)
                    g.stroke = BasicStroke(op.width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                    g.draw(shape(op.shape))
                }
                is Art.Words -> {
                    g.color = Color(op.colour, true)
                    g.font = font(op.size, op.weight)
                    val w = g.fontMetrics.getStringBounds(op.text, g).width.toFloat()
                    g.drawString(op.text, op.x - (if (op.align == Art.MIDDLE) w / 2 else if (op.align == Art.END) w else 0f), op.y)
                }
                is Art.Within -> {
                    val before = g.clip
                    g.clip(shape(op.shape))
                    paint(g, op.ops)
                    g.clip = before
                }
            }
        }
    }

    /** The drawing on a widget's ground, at so many pixels a dp; nothing behind the round corners. */
    fun picture(art: Art, tones: Art.Tones, scale: Float): BufferedImage {
        val img = BufferedImage(Math.round(art.width * scale), Math.round(art.height * scale), BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        g.scale(scale.toDouble(), scale.toDouble())
        g.color = Color(tones.surface, true)
        g.fill(RoundRectangle2D.Float(0f, 0f, art.width, art.height, 44f, 44f))
        paint(g, art.ops)
        g.dispose()
        return img
    }

    /**
     * Pictures beside and under each other on a home screen's ground, each
     * with what it is written over it: a sheet to look at.
     */
    fun sheet(file: File, columns: Int, scale: Float, shots: List<Pair<String, BufferedImage>>) {
        val gap = 28
        val label = 26
        val rows = shots.chunked(columns)
        val colW = (0 until columns).map { c -> rows.maxOf { r -> r.getOrNull(c)?.second?.width ?: 0 } }
        val rowH = rows.map { r -> r.maxOf { it.second.height } }
        val img = BufferedImage(colW.sum() + gap * (columns + 1), rowH.sum() + (gap + label) * rows.size + gap, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color(0x5E8478)
        g.fillRect(0, 0, img.width, img.height)
        var y = gap
        for ((ri, row) in rows.withIndex()) {
            var x = gap
            for ((ci, shot) in row.withIndex()) {
                g.color = Color.WHITE
                g.font = Font(family, Font.PLAIN, 15)
                g.drawString(shot.first, x, y + 17)
                g.drawImage(shot.second, x, y + label, null)
                x += colW[ci] + gap
            }
            y += rowH[ri] + gap + label
        }
        g.dispose()
        file.parentFile?.mkdirs()
        ImageIO.write(img, "png", file)
    }

    fun write(file: File, img: BufferedImage) {
        file.parentFile?.mkdirs()
        ImageIO.write(img, "png", file)
    }
}
