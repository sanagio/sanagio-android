package com.sanagio.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews

/**
 * A drink in one tap: the button logs a glass now, without opening the
 * app, and the widget says what the day has against its goal, in words
 * and as water that stands as high in it (DrinkArt). The
 * size of the glass is the server's (250 ml, or 8 fl oz for a member who
 * reads fluid ounces).
 */
class DrinkWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        draw(c, IDLE)
        // With the Today widget on the screen too, that one asks the server.
        if (!Widgets.connected(c) || Widgets.ids(c, TodayWidget::class.java).isNotEmpty()) return
        val pending = goAsync()
        Thread {
            try {
                if (Api.refresh(c)) Widgets.update(c)
            } finally {
                pending.finish()
            }
        }.start()
    }

    override fun onAppWidgetOptionsChanged(c: Context, mgr: AppWidgetManager, id: Int, options: Bundle) = draw(c, IDLE)

    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action != ADD) {
            super.onReceive(c, intent)
            return
        }
        if (!Widgets.connected(c)) return
        draw(c, SENDING)
        val pending = goAsync()
        Thread {
            try {
                val glass = Glance.parse(Store.glance(c, Days.today()))?.drinks?.glassMl ?: 250
                if (Api.drink(c, glass)) Widgets.update(c) else draw(c, FAILED)
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        const val IDLE = 0
        const val SENDING = 1
        const val FAILED = 2
        private const val ADD = "com.sanagio.app.ADD_DRINK"

        fun draw(c: Context, state: Int) {
            val mgr = AppWidgetManager.getInstance(c)
            val glance = Glance.parse(Store.glance(c, Days.today()))
            for (id in Widgets.ids(c, DrinkWidget::class.java)) mgr.updateAppWidget(id, views(c, glance, state, Widgets.room(c, id, 277, 100)))
        }

        /**
         * The widget's drawing for its room (DrinkArt), and the view over
         * the button that takes its tap: one of four, by where the button
         * lies at that size. A tap beside the button opens the diary at the
         * drinks.
         */
        private fun views(c: Context, glance: Glance?, state: Int, size: Widgets.Size): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_drink)
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            val taps = mapOf(
                DrinkArt.Button.ALL to R.id.drink_add_all,
                DrinkArt.Button.END_NARROW to R.id.drink_add_narrow,
                DrinkArt.Button.END_WIDE to R.id.drink_add_wide,
                DrinkArt.Button.BOTTOM to R.id.drink_add_bottom,
            )
            if (!Widgets.connected(c)) {
                val text = c.getString(R.string.widget_connect)
                ArtPainter.show(c, v, size.width, size.height, null, text) { t, ink, k -> NoteArt.draw(w, h, text, false, t, ink, k) }
                for (tap in taps.values) v.setViewVisibility(tap, View.GONE)
                v.setOnClickPendingIntent(R.id.widget, Widgets.open(c, Address.CONNECT, 20))
                return v
            }
            val drinks = glance?.drinks
            val narrow = Sizes.drink(size.width) != Sizes.Drink.ROW
            val failed = if (state == FAILED) c.getString(if (narrow) R.string.widget_drink_failed_short else R.string.widget_drink_failed) else ""
            val glass = drinks?.glass ?: "250 ml"
            val says = if (failed.isNotEmpty()) failed else c.getString(R.string.widget_drinks) + (drinks?.let { " ${it.total}" + (if (it.goal.isEmpty()) "" else " / ${it.goal}") + " ${it.unit}" } ?: "")
            ArtPainter.show(c, v, size.width, size.height, glance?.accents, says, glance?.night) { t, ink, k ->
                DrinkArt.draw(w, h, DrinkArt.Facts(drinks, c.getString(R.string.widget_drinks), glass, state == SENDING, failed, k), t, ink)
            }
            val place = DrinkArt.button(w, h)
            val add = PendingIntent.getBroadcast(c, 22, Intent(c, DrinkWidget::class.java).setAction(ADD), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            for ((where, tap) in taps) {
                v.setViewVisibility(tap, if (where == place) View.VISIBLE else View.GONE)
                if (where == place) {
                    v.setContentDescription(tap, "+ $glass")
                    v.setOnClickPendingIntent(tap, add)
                }
            }
            v.setOnClickPendingIntent(R.id.widget, Widgets.open(c, "/#drinks", 21))
            return v
        }
    }
}
