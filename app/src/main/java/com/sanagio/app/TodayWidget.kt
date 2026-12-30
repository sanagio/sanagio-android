package com.sanagio.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.RemoteViews
import java.util.Date
import java.util.Locale

/**
 * Today at a glance: the energy eaten as a ring against the day's target,
 * the lines of Your day with their ticks, and the macros as bars. It is a
 * drawing made for the room the widget has (TodayArt). The system asks it
 * to update about every half hour; the app does when it is left and when
 * a page logged something. Until the member connected the widgets it says
 * so, and a tap leads to the page that does it.
 */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        draw(c)
        if (!Widgets.connected(c)) return
        val pending = goAsync()
        Thread {
            try {
                if (Api.refresh(c)) Widgets.update(c)
            } finally {
                pending.finish()
            }
        }.start()
    }

    override fun onAppWidgetOptionsChanged(c: Context, mgr: AppWidgetManager, id: Int, options: Bundle) = draw(c)

    companion object {
        fun draw(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val g = Glance.parse(Store.glance(c, Days.today()))
            for (id in Widgets.ids(c, TodayWidget::class.java)) mgr.updateAppWidget(id, views(c, g, Widgets.room(c, id, 374, 214)))
        }

        private fun views(c: Context, g: Glance?, size: Widgets.Size): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_today)
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            if (!Widgets.connected(c)) {
                val text = c.getString(R.string.widget_connect)
                ArtPainter.show(c, v, size.width, size.height, null, text) { t, ink, k -> NoteArt.draw(w, h, text, false, t, ink, k) }
                v.setOnClickPendingIntent(R.id.widget, Widgets.open(c, Address.CONNECT, 10))
                return v
            }
            val at = Store.glanceAt(c)
            val date = DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM"), Date()).toString()
            val stamp = if (g == null || at == 0L) "" else DateFormat.getTimeFormat(c).format(Date(at))
            val dayHead = g?.day?.let { c.getString(R.string.widget_your_day, it.done, it.of) } ?: ""
            val waiting = c.getString(R.string.widget_waiting)
            ArtPainter.show(c, v, size.width, size.height, g?.accents, says(c, g), g?.night) { t, ink, k ->
                TodayArt.draw(w, h, TodayArt.Facts(g, date, stamp, dayHead, waiting, k), t, ink)
            }
            v.setOnClickPendingIntent(R.id.widget, Widgets.open(c, "/", 11))
            return v
        }

        /** The day in words, for a screen reader: the drawing itself says nothing to it. */
        private fun says(c: Context, g: Glance?): String {
            if (g == null) return c.getString(R.string.widget_waiting)
            val parts = mutableListOf<String>()
            for (t in g.totals) {
                parts += t.label + " " + t.value.ifBlank { "0" } + (if (t.target.isEmpty()) "" else " / " + t.target) + " " + t.unit
            }
            g.day?.let { d ->
                parts += c.getString(R.string.widget_your_day, d.done, d.of)
                for (it in d.items) parts += (if (it.done) "✓ " else "") + it.label + (if (it.note.isEmpty()) "" else " " + it.note)
            }
            return parts.joinToString(", ")
        }
    }
}
