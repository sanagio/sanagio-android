package com.sanagio.app

/**
 * What the app asks a page about itself, and what it makes of the answer:
 * the room the page sees for the system's bars, its colours, and the tabs
 * of its bar. Plain Kotlin, so it is tested without a phone.
 */
object Bars {
    /**
     * Run in a page. It answers lines of name=value: "top", the room the
     * page sees for the status bar (its safe-area inset, measured on an
     * element that is taken out again); "bg", the colour of its ground;
     * the theme's colours the app's own bar is drawn in (surface, accent,
     * accent-soft, muted, line), each resolved by the page itself; and a
     * line "tab=<address>|<name>" for every tab of the member's bar, which
     * is in the page even where the app shows a bar of its own.
     */
    const val PROBE = "(function(){try{var d=document.createElement('div');" +
        "d.style.cssText='position:fixed;left:0;top:0;width:1px;height:env(safe-area-inset-top,0px);visibility:hidden;pointer-events:none';" +
        "document.documentElement.appendChild(d);var out=['top='+d.getBoundingClientRect().height];" +
        "var c=getComputedStyle(document.body).backgroundColor;" +
        "if(!c||c==='transparent'||/, *0\\)$/.test(c)){c=getComputedStyle(document.documentElement).backgroundColor;}" +
        "out.push('bg='+c);" +
        "['surface','accent','accent-soft','muted','line'].forEach(function(n){d.style.color='var(--'+n+')';out.push(n+'='+getComputedStyle(d).color);});" +
        "d.remove();var nav=document.querySelector('nav[data-main-nav]');" +
        "if(nav){Array.prototype.forEach.call(nav.querySelectorAll('a[href]'),function(a){out.push('tab='+a.getAttribute('href')+'|'+a.textContent.replace(/\\s+/g,' ').trim());});}" +
        "return out.join('\\n');}catch(e){return '';}})()"

    class Tab(val path: String, val name: String)

    /** What a page answered: top is whether it sees room for the status bar. */
    class Seen(val top: Boolean, val ground: Int?, val colours: Map<String, Int>, val tabs: List<Tab>)

    /**
     * Reads a page's answer as the web view hands it over: the probe's
     * lines as one JSON string. Null when the page answered nothing that
     * can be read.
     */
    fun read(answer: String?): Seen? {
        val text = unquote(answer ?: return null) ?: return null
        var top: Double? = null
        var ground: Int? = null
        val colours = mutableMapOf<String, Int>()
        val tabs = mutableListOf<Tab>()
        for (line in text.split('\n')) {
            val at = line.indexOf('=')
            if (at <= 0) continue
            val value = line.substring(at + 1)
            when (val name = line.substring(0, at)) {
                "top" -> top = value.toDoubleOrNull()
                "bg" -> ground = colour(value)
                "tab" -> {
                    val bar = value.indexOf('|')
                    if (bar > 0 && value.startsWith("/")) tabs += Tab(value.substring(0, bar), value.substring(bar + 1).trim().take(24))
                }
                else -> colour(value)?.let { colours[name] = it }
            }
        }
        return Seen((top ?: return null) >= 1.0, ground, colours, tabs)
    }

    /** The text of a JSON string ("a\nb" with its quotes), null for anything else. */
    fun unquote(json: String): String? {
        val s = json.trim()
        if (s.length < 2 || s.first() != '"' || s.last() != '"') return null
        val out = StringBuilder(s.length)
        var i = 1
        while (i < s.length - 1) {
            val ch = s[i++]
            if (ch != '\\') {
                out.append(ch)
                continue
            }
            if (i >= s.length - 1) return null
            when (val e = s[i++]) {
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'r' -> out.append('\r')
                'b' -> out.append('\b')
                'f' -> out.append('\u000c')
                'u' -> {
                    if (i + 4 > s.length - 1) return null
                    out.append((s.substring(i, i + 4).toIntOrNull(16) ?: return null).toChar())
                    i += 4
                }
                else -> out.append(e)
            }
        }
        return out.toString()
    }

    private val rgb = Regex("^rgba?\\(\\s*(\\d{1,3})[,\\s]+(\\d{1,3})[,\\s]+(\\d{1,3})(?:\\s*[,/]\\s*([0-9.]+%?))?\\s*\\)$")
    private val srgb = Regex("^color\\(\\s*srgb\\s+([0-9.]+%?)\\s+([0-9.]+%?)\\s+([0-9.]+%?)(?:\\s*/\\s*([0-9.]+%?))?\\s*\\)$")

    /**
     * A colour as a page computes it, as an opaque ARGB number: "rgb(253,
     * 251, 247)", or "color(srgb 0.88 0.94 0.9)", which is how a mixed
     * colour comes out. Null for one that is see-through or neither.
     */
    fun colour(css: String): Int? {
        val text = css.trim()
        val channels: List<Int>
        val alpha: String
        val plain = rgb.find(text)
        if (plain != null) {
            channels = plain.groupValues.subList(1, 4).map { it.toInt() }
            alpha = plain.groupValues[4]
        } else {
            val mixed = srgb.find(text) ?: return null
            channels = mixed.groupValues.subList(1, 4).map { share(it)?.let { v -> Math.round(v * 255).toInt() } ?: return null }
            alpha = mixed.groupValues[4]
        }
        if (channels.any { it < 0 || it > 255 }) return null
        if (alpha.isNotEmpty() && (share(alpha) ?: 0.0) == 0.0) return null
        return (0xFF shl 24) or (channels[0] shl 16) or (channels[1] shl 8) or channels[2]
    }

    /** A number between 0 and 1, written as one or as a percentage. */
    private fun share(text: String): Double? {
        val v = if (text.endsWith("%")) text.dropLast(1).toDoubleOrNull()?.div(100) else text.toDoubleOrNull()
        return v?.takeIf { it in 0.0..1.0 }
    }

    /** Whether a colour is light, so that dark icons show on it. */
    fun light(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (299 * r + 587 * g + 114 * b) / 1000 >= 140
    }
}
