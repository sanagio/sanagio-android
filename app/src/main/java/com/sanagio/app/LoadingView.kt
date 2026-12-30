package com.sanagio.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/**
 * What shows while the app, or a tab, waits for its first page: the diary's
 * mark (the brand's four pods, in the accent) breathing in the middle, and
 * around it the ring of the day page filling up and running out again, with
 * the three macros' colours as small beads that follow it round. It is
 * drawn in the colours of the member's own theme once a page has told them
 * (colours), on the page's ground, so the page fades in out of its own
 * colour.
 *
 * It draws itself frame by frame only while it shows, and stands still
 * with the phone's animations switched off.
 */
class LoadingView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private var ground = context.getColor(R.color.page)
    private var accent = context.getColor(R.color.accent)
    private var soft = context.getColor(R.color.ring_track)
    private val beads = intArrayOf(0xFF3B6FB6.toInt(), 0xFFC98A1E.toInt(), 0xFFB4463A.toInt()) // protein, carbs, fat, as the day page has them

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    // The brand's mark: one outline, and for each pod how wide and long it
    // is, how far it is turned about its foot at (60, 100) and how solid it
    // is (the server's internal/brand has the same numbers, from the
    // designer's file). All four are then moved by (-16, 6); the mark's box
    // is 81 by 86 from (14, 27).
    private val pod = Path().apply {
        moveTo(60f, 100f)
        cubicTo(52f, 90f, 46f, 64f, 46f, 46f)
        cubicTo(46f, 30f, 52f, 20f, 60f, 20f)
        cubicTo(68f, 20f, 74f, 30f, 74f, 46f)
        cubicTo(74f, 64f, 68f, 90f, 60f, 100f)
        close()
    }
    private val pods = arrayOf(
        floatArrayOf(76f, 0.9f, 0.62f, 0.28f),
        floatArrayOf(46f, 0.95f, 0.8f, 0.48f),
        floatArrayOf(16f, 1f, 0.93f, 0.72f),
        floatArrayOf(-14f, 1f, 1f, 1f),
    )
    private val matrix = Matrix()
    private val shape = Path()
    private var since = SystemClock.uptimeMillis()
    private var moving = true

    /** The theme's colours, as a page told them. */
    fun colours(ground: Int, accent: Int, soft: Int) {
        if (ground == this.ground && accent == this.accent && soft == this.soft) return
        this.ground = ground
        this.accent = accent
        this.soft = soft
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        moving = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) {
            since = SystemClock.uptimeMillis()
            invalidate()
        }
    }

    private fun ease(t: Float): Float = t * t * (3 - 2 * t)

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(ground)
        val dp = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height * 0.45f
        val elapsed = if (moving) (SystemClock.uptimeMillis() - since).toFloat() else 520f
        // The mark breathes, a little larger and smaller every two seconds.
        val mark = 64 * dp
        val breath = 1f + 0.035f * sin(elapsed / 2000f * 2 * PI).toFloat()
        val k = mark / 86f * breath
        paint.style = Paint.Style.FILL
        for (p in pods) {
            matrix.setScale(p[1], p[2], 60f, 100f)
            matrix.postRotate(p[0], 60f, 100f)
            matrix.postTranslate(-16f - 54.5f, 6f - 70f) // the box's middle to the origin
            matrix.postScale(k, k)
            matrix.postTranslate(cx, cy)
            pod.transform(matrix, shape)
            paint.color = accent
            paint.alpha = (p[3] * 255).toInt()
            canvas.drawPath(shape, paint)
        }
        paint.alpha = 255

        // The ring around it: a track, and on it an arc that fills up and
        // runs out again from its tail, a little further round each time.
        val radius = 62 * dp
        val stroke = 5.5f * dp
        box.set(cx - radius, cy - radius, cx + radius, cy + radius)
        // Lines, not fills: the mark above is filled, and a filled track would
        // lie over it as a disc (0.6.2 did that).
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = stroke
        paint.color = soft
        canvas.drawCircle(cx, cy, radius, paint)
        val loop = 1500f
        val turn = (elapsed / loop).toInt()
        val p = elapsed / loop - turn
        val grown = 250f
        val steady = elapsed * 0.09f
        val start: Float
        val sweep: Float
        if (p < 0.55f) {
            val g = ease(p / 0.55f)
            start = turn * grown + steady
            sweep = 18f + grown * g
        } else {
            val g = ease((p - 0.55f) / 0.45f)
            start = turn * grown + steady + grown * g
            sweep = 18f + grown * (1 - g)
        }
        paint.color = accent
        canvas.drawArc(box, start - 90f, sweep, false, paint)

        // Three beads in the macros' colours follow the arc's head, each a
        // step behind the one before and fading with the distance.
        paint.style = Paint.Style.FILL
        val head = start + sweep
        for (i in beads.indices) {
            val angle = Math.toRadians((head - 90f + 16f + i * 15f).toDouble())
            val bx = cx + radius * Math.cos(angle).toFloat()
            val by = cy + radius * Math.sin(angle).toFloat()
            paint.color = beads[i]
            paint.alpha = (255 * (0.95f - i * 0.25f) * (sweep / (grown + 18f)).coerceIn(0.25f, 1f)).toInt()
            canvas.drawCircle(bx, by, stroke * (0.5f - i * 0.07f), paint)
        }
        paint.alpha = 255
        if (moving && visibility == VISIBLE && alpha > 0f) postInvalidateOnAnimation()
    }
}
