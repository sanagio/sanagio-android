package com.sanagio.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Handler
import android.os.Looper

/**
 * What the widgets share. They draw from what the app keeps (Store)
 * and never from a request of their own while drawing; asking the server
 * happens here, off the main thread, and every widget is drawn again when
 * the answer is in.
 */
object Widgets {
    private val main = Handler(Looper.getMainLooper())
    private var soon: Runnable? = null

    fun ids(c: Context, widget: Class<*>): IntArray =
        AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, widget))

    /**
     * The room a widget has on the home screen, in dp: the launcher says it
     * when the widget is placed and when it is resized. Null when the
     * launcher says nothing, and the widget is drawn at its usual size.
     */
    fun size(c: Context, id: Int): Size? {
        val o = AppWidgetManager.getInstance(c).getAppWidgetOptions(id) ?: return null
        val wide = c.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val w = o.getInt(if (wide) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val h = o.getInt(if (wide) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        return if (w > 0 && h > 0) Size(w, h) else null
    }

    class Size(val width: Int, val height: Int)

    /** The room to draw for: what the launcher says, else the size the widget is placed at. */
    fun room(c: Context, id: Int, width: Int, height: Int): Size = size(c, id) ?: Size(width, height)

    /** Draws every widget again from what is kept. */
    fun update(c: Context) {
        TodayWidget.draw(c)
        DrinkWidget.draw(c, DrinkWidget.IDLE)
        QuickWidget.draw(c)
        RoutineWidget.draw(c, RoutineWidget.IDLE)
    }

    /** Asks the server for today, then draws; returns at once. */
    fun refresh(c: Context) {
        val app = c.applicationContext
        if (Store.token(app) == null || (ids(app, TodayWidget::class.java).isEmpty() && ids(app, DrinkWidget::class.java).isEmpty() && ids(app, RoutineWidget::class.java).isEmpty())) {
            update(app)
            return
        }
        Thread {
            Api.refresh(app)
            update(app)
        }.start()
    }

    /** The same a few seconds on, once for a run of changes on a page. */
    fun refreshSoon(c: Context) {
        val app = c.applicationContext
        soon?.let(main::removeCallbacks)
        soon = Runnable { refresh(app) }.also { main.postDelayed(it, 3000) }
    }

    /** A tap that opens the app at one of its links ("/quick/add"). */
    fun open(c: Context, link: String, code: Int): PendingIntent =
        PendingIntent.getActivity(
            c, code,
            Intent(Intent.ACTION_VIEW, Uri.parse("fooddiary:$link"), c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** A tap that opens the camera at once, for a photo of a meal (SnapActivity). */
    fun snap(c: Context, code: Int): PendingIntent =
        PendingIntent.getActivity(
            c, code,
            Intent(c, SnapActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun connected(c: Context): Boolean = Store.server(c).isNotEmpty() && Store.token(c) != null
}
