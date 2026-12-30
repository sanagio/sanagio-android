package com.sanagio.app

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The phone's day and clock, as the server's API takes them. */
object Days {
    private val clock = DateTimeFormatter.ofPattern("HH:mm")

    fun today(): String = LocalDate.now().toString()

    fun now(): String = LocalTime.now().format(clock)

    fun zone(): String = ZoneId.systemDefault().id
}
