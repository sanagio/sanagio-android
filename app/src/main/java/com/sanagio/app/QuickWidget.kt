package com.sanagio.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews

/**
 * Buttons that do at once what they say: the log form of the meal the
 * clock is nearest to with the cursor in it and the keyboard up, the
 * camera for a photo of a meal without the app in between (SnapActivity),
 * and a voice memo that starts recording on arriving (/quick/memo). Three cells wide it has all three; made narrower it keeps
 * two, then one, so a button never gets too small to hit. Each is a tile
 * of the widget's drawing (QuickArt). It shows nothing of the diary and
 * asks the server nothing; its colours are the member's theme once another
 * widget has read the day.
 */
class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) = draw(c)

    override fun onAppWidgetOptionsChanged(c: Context, mgr: AppWidgetManager, id: Int, options: Bundle) = draw(c)

    companion object {
        fun draw(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val glance = Glance.parse(Store.glance(c, Days.today()))
            val accents = glance?.accents
            for (id in Widgets.ids(c, QuickWidget::class.java)) {
                val size = Widgets.room(c, id, 277, 100)
                val buttons = Sizes.quickButtons(size.width)
                val named = Sizes.quickLabels(size.height)
                val names = listOf(c.getString(R.string.quick_add), c.getString(R.string.quick_photo), c.getString(R.string.quick_memo)).take(buttons)
                val v = RemoteViews(c.packageName, R.layout.widget_quick)
                ArtPainter.show(c, v, size.width, size.height, accents, "", glance?.night) { t, ink, k ->
                    QuickArt.draw(size.width.toFloat(), size.height.toFloat(), names.map { if (named) it else "" }, t, ink, k)
                }
                // The tiles are drawn; the views over them take the taps and say what they are.
                val taps = intArrayOf(R.id.quick_add, R.id.quick_photo, R.id.quick_memo)
                for ((i, tap) in taps.withIndex()) {
                    v.setViewVisibility(tap, if (i < buttons) View.VISIBLE else View.GONE)
                    if (i < buttons) v.setContentDescription(tap, names[i])
                }
                v.setOnClickPendingIntent(R.id.quick_add, Widgets.open(c, "/quick/add", 1))
                v.setOnClickPendingIntent(R.id.quick_photo, Widgets.snap(c, 2))
                v.setOnClickPendingIntent(R.id.quick_memo, Widgets.open(c, "/quick/memo", 3))
                mgr.updateAppWidget(id, v)
            }
        }
    }
}
