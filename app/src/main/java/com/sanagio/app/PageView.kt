package com.sanagio.app

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.webkit.WebView

/**
 * A page's web view, which also tells of a pull down at the top of the
 * page: the gesture that draws a page again (MainActivity shows the ring
 * and reloads). The pull only counts once the page itself has said that it
 * cannot scroll further up (onOverScrolled), so a finger that moves a line
 * of the diary, or scrolls a list inside the page, pulls nothing.
 */
@SuppressLint("ViewConstructor")
class PageView(context: Context, private val pull: Pull) : WebView(context) {
    interface Pull {
        /** Whether a pull may start now (not while typing, not while a page slides). */
        fun mayPull(view: PageView): Boolean

        /** The finger is this far down, in pixels, from where the pull began. */
        fun pulled(view: PageView, distance: Float)

        /** The finger let go at this distance. */
        fun released(view: PageView, distance: Float)
    }

    private var atTop = false
    private var pulling = false
    private var from = 0f
    private var allowed = false

    override fun onOverScrolled(scrollX: Int, scrollY: Int, clampedX: Boolean, clampedY: Boolean) {
        super.onOverScrolled(scrollX, scrollY, clampedX, clampedY)
        if (clampedY && scrollY <= 0) atTop = true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                atTop = false
                pulling = false
                allowed = scrollY == 0 && pull.mayPull(this)
            }
            MotionEvent.ACTION_POINTER_DOWN -> stop()
            MotionEvent.ACTION_MOVE -> if (allowed && atTop && event.pointerCount == 1) {
                if (!pulling) {
                    pulling = true
                    from = event.y
                }
                val d = event.y - from
                if (scrollY > 0 || d < 0) stop() else pull.pulled(this, d)
            }
            MotionEvent.ACTION_UP -> if (pulling) {
                pulling = false
                pull.released(this, (event.y - from).coerceAtLeast(0f))
            }
            MotionEvent.ACTION_CANCEL -> stop()
        }
        return super.onTouchEvent(event)
    }

    private fun stop() {
        if (pulling) pull.released(this, 0f)
        pulling = false
        allowed = false
    }
}
