package com.sanagio.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

/**
 * The daily routine of medication and supplements, to tick off without
 * opening the app: the moment of the day that still waits for something
 * (the first one, so a morning that was forgotten stays until it is
 * ticked), its items as lines of which a tap ticks one, and a button that
 * ticks all of them; under it the day's other moments, as far as the
 * widget has room. A tap on a ticked line takes the tick back. The tap
 * shows at once and is sent to the server after it (Api.tick); one that
 * could not be sent is taken back and says so.
 */
class RoutineWidget : AppWidgetProvider() {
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
        if (intent.action != TICK) {
            super.onReceive(c, intent)
            return
        }
        val tick = Tick.of(intent.data?.toString()) ?: return
        if (!Widgets.connected(c)) return
        val today = Days.today()
        val before = Store.glance(c, today) ?: return
        Glance.ticked(before, tick.slot, tick.id, tick.on)?.let { Store.setGlance(c, today, it) }
        Widgets.update(c)
        val pending = goAsync()
        Thread {
            try {
                if (Api.tick(c, tick.slot, tick.id, tick.on)) {
                    Widgets.update(c)
                } else {
                    Store.setGlance(c, today, before)
                    Widgets.update(c)
                    draw(c, FAILED)
                }
            } finally {
                pending.finish()
            }
        }.start()
    }

    /** What a tap asks for: an item of a moment ticked or not, or with no id all of the moment. */
    class Tick(val slot: String, val id: Long?, val on: Boolean) {
        fun link(): String = "fooddiary:/tick/$slot/" + (id?.toString() ?: "all") + "/" + (if (on) "1" else "0")

        companion object {
            fun of(link: String?): Tick? {
                val prefix = "fooddiary:/tick/"
                if (link == null || !link.startsWith(prefix)) return null
                val parts = link.removePrefix(prefix).split('/')
                if (parts.size != 3 || parts[0].isEmpty()) return null
                val id = if (parts[1] == "all") null else parts[1].toLongOrNull() ?: return null
                return Tick(parts[0], id, parts[2] == "1")
            }
        }
    }

    companion object {
        const val IDLE = 0
        const val FAILED = 1
        private const val TICK = "com.sanagio.app.TICK"

        private val rows = intArrayOf(
            R.id.routine_row_0, R.id.routine_row_1, R.id.routine_row_2, R.id.routine_row_3, R.id.routine_row_4,
            R.id.routine_row_5, R.id.routine_row_6, R.id.routine_row_7, R.id.routine_row_8, R.id.routine_row_9,
        )
        private val cells = intArrayOf(
            R.id.routine_item_0, R.id.routine_item_1, R.id.routine_item_2, R.id.routine_item_3, R.id.routine_item_4,
            R.id.routine_item_5, R.id.routine_item_6, R.id.routine_item_7, R.id.routine_item_8, R.id.routine_item_9,
            R.id.routine_item_10, R.id.routine_item_11, R.id.routine_item_12, R.id.routine_item_13, R.id.routine_item_14,
            R.id.routine_item_15, R.id.routine_item_16, R.id.routine_item_17, R.id.routine_item_18, R.id.routine_item_19,
        )

        fun draw(c: Context, state: Int) {
            val mgr = AppWidgetManager.getInstance(c)
            val ids = Widgets.ids(c, RoutineWidget::class.java)
            if (ids.isEmpty()) return
            val glance = Glance.parse(Store.glance(c, Days.today()))
            for (id in ids) mgr.updateAppWidget(id, views(c, glance, state, Widgets.room(c, id, 374, 214)))
        }

        private fun tap(c: Context, tick: Tick): PendingIntent =
            PendingIntent.getBroadcast(
                c, 30,
                Intent(c, RoutineWidget::class.java).setAction(TICK).setData(Uri.parse(tick.link())),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        /**
         * The widget's drawing for its room (RoutineArt): the moment that
         * waits on top, then the day's other moments as far as the room
         * goes; with everything ticked, the whole routine from its first
         * moment, so a tick can still be taken back. The views over the
         * drawing take the taps: the rows the drawing has are shown, as
         * high as its rows from Android 12 on, and a place with an item
         * ticks it.
         */
        private fun views(c: Context, glance: Glance?, state: Int, size: Widgets.Size): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_routine)
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            // A few words in the middle say what there is to say without a list.
            fun note(text: Int, link: String, code: Int): RemoteViews {
                val words = c.getString(text)
                ArtPainter.show(c, v, size.width, size.height, glance?.accents, words, glance?.night) { t, ink, k -> NoteArt.draw(w, h, words, false, t, ink, k) }
                v.setViewVisibility(R.id.routine_taps, View.GONE)
                v.setOnClickPendingIntent(R.id.widget, Widgets.open(c, link, code))
                return v
            }
            if (!Widgets.connected(c)) return note(R.string.widget_connect, Address.CONNECT, 31)
            if (glance == null) return note(R.string.widget_waiting, "/#meds", 32)
            val routine = glance.routine ?: return note(R.string.widget_routine_none, "/settings#medications", 33)
            val current = routine.current()
            val first = if (current == null) 0 else routine.slots.indexOf(current)
            val slot = routine.slots[first]
            val stretch = Build.VERSION.SDK_INT >= 31
            val plan = RoutineArt.plan(w, h, routine, first, stretch) { c.getString(R.string.widget_routine_head, it.label, it.done, it.items.size) }
            val head = when {
                state == FAILED -> c.getString(R.string.widget_routine_failed)
                current == null -> c.getString(R.string.widget_routine_done)
                else -> c.getString(R.string.widget_routine_head, slot.label, slot.done, slot.items.size)
            }
            val all = if (current == null) "" else c.getString(R.string.widget_routine_all)
            val percent = if (slot.items.isEmpty()) 0 else slot.done * 100 / slot.items.size
            ArtPainter.show(c, v, size.width, size.height, glance.accents, head, glance.night) { t, ink, k ->
                RoutineArt.draw(w, h, RoutineArt.Facts(head, slot.label, state == FAILED, all, percent, k), plan, t, ink)
            }
            v.setViewVisibility(R.id.routine_taps, View.VISIBLE)
            v.setOnClickPendingIntent(R.id.widget, Widgets.open(c, "/#meds", 32))
            v.setViewVisibility(R.id.routine_all, if (current == null) View.GONE else View.VISIBLE)
            if (current != null) {
                v.setContentDescription(R.id.routine_all, all)
                v.setOnClickPendingIntent(R.id.routine_all, tap(c, Tick(slot.key, null, true)))
            }
            for (r in rows.indices) {
                val row = plan.rows.getOrNull(r)
                v.setViewVisibility(rows[r], if (row == null) View.GONE else View.VISIBLE)
                if (row == null) continue
                if (stretch) v.setViewLayoutHeight(rows[r], plan.rowHeight, TypedValue.COMPLEX_UNIT_DIP)
                for (col in 0..1) {
                    val cell = cells[r * 2 + col]
                    // One column takes the whole width: its neighbour goes.
                    v.setViewVisibility(cell, if (col < plan.columns) View.VISIBLE else View.GONE)
                    val item = row.items.getOrNull(col) ?: continue
                    v.setContentDescription(cell, (if (item.done) "✓ " else "") + item.name + (if (item.dose.isEmpty()) "" else " " + item.dose))
                    v.setOnClickPendingIntent(cell, tap(c, Tick(row.slot, item.id, !item.done)))
                }
            }
            return v
        }
    }
}
