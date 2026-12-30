package com.sanagio.app

import java.time.Instant

/**
 * The plain arithmetic of the app's notifications (Notifier): when to ask
 * the server next, which notices still say something, and where a notice
 * belongs.
 */
object Wakes {
    /**
     * How long after a moment the app asks: the server looks at what is
     * due once a minute, so by then the reminder of that moment waits.
     */
    const val LEAD = 90_000L

    /** Without a moment to ask at, the app asks this often, to hear of reminder times set elsewhere. */
    const val IDLE = 12 * 3600_000L

    /**
     * When to ask next: the lead after the first moment that is still to
     * come, or, when the server named none ahead, the idle wait from now.
     * Never a time that has passed, which would ring at once and again.
     */
    fun next(now: Long, wakes: List<Long>): Long {
        val at = wakes.map { it + LEAD }.filter { it > now + 15_000 }.minOrNull()
        return minOf(at ?: (now + IDLE), now + IDLE)
    }

    /** The moment a text names ("2026-12-22T18:00:00Z"), in milliseconds; null when it names none. */
    fun millis(text: String?): Long? = try {
        if (text.isNullOrEmpty()) null else Instant.parse(text).toEpochMilli()
    } catch (e: Exception) {
        null
    }

    /**
     * The channel of a notice, by its tag: the kinds a member can switch
     * and tune in Android's settings.
     */
    fun channel(tag: String): String = when {
        tag.startsWith("reminder-routine") -> "routine"
        tag == "reminder-log" -> "log"
        tag == "reminder-weight" -> "weight"
        tag == "reminder-symptoms" -> "symptoms"
        tag.startsWith("helper-") -> "helper"
        else -> "other"
    }

    val channels = listOf("log", "routine", "weight", "symptoms", "helper", "other")

    /**
     * Whether a notice still says something when it arrives: a reminder
     * that could not be fetched for hours (no connection) is of no use by
     * then, a helper's result or a test still is.
     */
    fun fresh(now: Long, at: Long?, tag: String): Boolean {
        if (at == null) return true
        val age = now - at
        return if (tag.startsWith("reminder-")) age < 3 * 3600_000L else age < 3 * 24 * 3600_000L
    }

    /** Where a tap on a notice leads: a path of the diary, or its start for anything else. */
    fun page(url: String?): String =
        if (url != null && url.startsWith("/") && !url.startsWith("//") && !url.contains('\\') && url.length <= 300) url else "/"

    /** The hash of a key the way the server keeps it: SHA-256 in lower-case hex. */
    fun hash(key: String): String =
        Bytes.hex(java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray()))
}
