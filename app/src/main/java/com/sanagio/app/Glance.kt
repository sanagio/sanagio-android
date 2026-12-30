package com.sanagio.app

import org.json.JSONObject

/**
 * A day at a glance, as GET /api/v1/days/{date}/glance writes it: numbers
 * in the member's units and labels in their language, so nothing here
 * converts or translates.
 */
class Glance(
    val totals: List<Total>,
    val day: Day?,
    val drinks: Drinks?,
    val routine: Routine?,
    /** The accent of the member's colour theme, for a light and for a dark screen; null from a server that does not say. */
    val accents: Pair<Int, Int>? = null,
    /** Whether the member reads the diary dark (true) or light (false) whatever the phone says; null for following the phone. */
    val night: Boolean? = null,
) {
    class Total(val key: String, val label: String, val value: String, val target: String, val unit: String, val percent: Int, val state: String)
    class Day(val done: Int, val of: Int, val items: List<Item>)
    class Item(val label: String, val note: String, val done: Boolean)
    class Drinks(val total: String, val goal: String, val unit: String, val percent: Int, val reached: Boolean, val glassMl: Int, val glass: String)

    /** The daily routine of medication and supplements: its moments in the order of the day. */
    class Routine(val done: Int, val of: Int, val slots: List<Slot>) {
        /** The moment to tick off now: the first that still waits for something; null when all is ticked. */
        fun current(): Slot? = slots.firstOrNull { it.open > 0 }
    }

    class Slot(val key: String, val label: String, val items: List<Taken>) {
        val open: Int get() = items.count { !it.done }
        val done: Int get() = items.size - open

        /** What a widget with room for so many lists: what is still open first, then what is ticked. */
        fun shown(room: Int): List<Taken> = (items.filter { !it.done } + items.filter { it.done }).take(room)
    }

    class Taken(val id: Long, val name: String, val dose: String, val done: Boolean)

    val energy: Total? get() = totals.firstOrNull { it.key == "kcal" }

    companion object {
        /** Reads the server's answer; null when it is not one. */
        fun parse(json: String?): Glance? {
            if (json.isNullOrEmpty()) return null
            return try {
                val o = JSONObject(json)
                val totals = mutableListOf<Total>()
                val list = o.optJSONArray("totals")
                if (list != null) {
                    for (i in 0 until list.length()) {
                        val t = list.getJSONObject(i)
                        totals += Total(t.optString("key"), t.optString("label"), t.optString("value"), t.optString("target"), t.optString("unit"), t.optInt("percent"), t.optString("state"))
                    }
                }
                val day = o.optJSONObject("your_day")?.let { d ->
                    val items = mutableListOf<Item>()
                    val rows = d.optJSONArray("items")
                    if (rows != null) {
                        for (i in 0 until rows.length()) {
                            val it = rows.getJSONObject(i)
                            items += Item(it.optString("label"), it.optString("note"), it.optBoolean("done"))
                        }
                    }
                    Day(d.optInt("done"), d.optInt("of"), items)
                }
                val accents = o.optJSONObject("accent")?.let { a ->
                    val light = Art.colour(a.optString("light"))
                    val dark = Art.colour(a.optString("dark"))
                    if (light != null && dark != null) light to dark else null
                }
                val night = when (o.optString("theme")) {
                    "dark" -> true
                    "light" -> false
                    else -> null
                }
                Glance(totals, day, drinksOf(o.optJSONObject("drinks")), routineOf(o.optJSONObject("routine")), accents, night)
            } catch (e: Exception) {
                null
            }
        }

        fun routineOf(r: JSONObject?): Routine? {
            val list = r?.optJSONArray("slots") ?: return null
            val slots = mutableListOf<Slot>()
            for (i in 0 until list.length()) {
                val s = list.getJSONObject(i)
                val items = mutableListOf<Taken>()
                val rows = s.optJSONArray("items")
                if (rows != null) {
                    for (j in 0 until rows.length()) {
                        val it = rows.getJSONObject(j)
                        items += Taken(it.optLong("id"), it.optString("name"), it.optString("dose"), it.optBoolean("done"))
                    }
                }
                if (items.isNotEmpty()) slots += Slot(s.optString("key"), s.optString("label"), items)
            }
            return if (slots.isEmpty()) null else Routine(r.optInt("done"), r.optInt("of"), slots)
        }

        /**
         * A kept glance with a tick set before the server has answered, so
         * the widget shows the tap at once: the item id at the moment slot,
         * or all of the moment for a null id. The json as it was when it is
         * not a glance with that routine.
         */
        fun ticked(json: String?, slot: String, id: Long?, on: Boolean): String? {
            if (json.isNullOrEmpty()) return json
            return try {
                val o = JSONObject(json)
                val routine = o.optJSONObject("routine") ?: return json
                val slots = routine.optJSONArray("slots") ?: return json
                var done = 0
                for (i in 0 until slots.length()) {
                    val s = slots.getJSONObject(i)
                    val rows = s.optJSONArray("items") ?: continue
                    var open = 0
                    for (j in 0 until rows.length()) {
                        val it = rows.getJSONObject(j)
                        if (s.optString("key") == slot && (id == null || it.optLong("id") == id)) it.put("done", on)
                        if (it.optBoolean("done")) done++ else open++
                    }
                    s.put("open", open)
                }
                routine.put("done", done)
                o.toString()
            } catch (e: Exception) {
                json
            }
        }

        fun drinksOf(d: JSONObject?): Drinks? {
            if (d == null) return null
            return Drinks(d.optString("total"), d.optString("goal"), d.optString("unit"), d.optInt("percent"), d.optBoolean("reached"), d.optInt("glass_ml", 250), d.optString("glass", "250 ml"))
        }
    }
}
