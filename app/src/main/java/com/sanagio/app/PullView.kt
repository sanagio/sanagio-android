package com.sanagio.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * The ring that comes down with a pull at the top of a page: it fills as
 * the finger goes, and turns while the page is drawn again. It is the
 * day page's ring, in the member's colours (MainActivity gives them).
 */
class PullView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xffffffff.toInt() }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3.2f * density; color = 0xffe0efe6.toInt() }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3.2f * density; strokeCap = Paint.Cap.ROUND; color = 0xff2f6f4e.toInt() }
    private val box = RectF()
    private var filled = 0f
    private var turning = false
    private var began = 0L

    init {
        elevation = 4 * density
        // The disc's outline gives the shadow its shape.
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) = outline.setOval(0, 0, view.width, view.height)
        }
    }

    fun colours(surface: Int, accent: Int, soft: Int) {
        disc.color = surface
        arc.color = accent
        track.color = soft
        invalidate()
    }

    /** How much of the ring is filled, from 0 to 1, while the finger pulls. */
    fun fill(share: Float) {
        turning = false
        filled = share.coerceIn(0f, 1f)
        invalidate()
    }

    /** The ring turns: the page is being drawn again. */
    fun turn() {
        if (!turning) began = System.currentTimeMillis()
        turning = true
        invalidate()
    }

    fun rest() {
        turning = false
        filled = 0f
    }

    override fun onDraw(canvas: Canvas) {
        val r = minOf(width, height) / 2f
        canvas.drawCircle(width / 2f, height / 2f, r, disc)
        val inset = r * 0.42f
        box.set(inset, inset, width - inset, height - inset)
        canvas.drawOval(box, track)
        if (turning) {
            val t = (System.currentTimeMillis() - began) % 900L / 900f
            canvas.drawArc(box, -90f + 360f * t, 100f, false, arc)
            postInvalidateOnAnimation()
        } else if (filled > 0f) {
            canvas.drawArc(box, -90f, 330f * filled, false, arc)
        }
    }
}
