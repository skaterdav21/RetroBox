package com.skaterdav21.retrobox

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Fmt {
    private val t = DateTimeFormatter.ofPattern("h:mm a")
    private val tShort = DateTimeFormatter.ofPattern("h:mm")

    fun time(epoch: Double): String = t.format(Instant.ofEpochMilli((epoch * 1000).toLong()).atZone(ZoneId.systemDefault()))
    fun short(epoch: Double): String = tShort.format(Instant.ofEpochMilli((epoch * 1000).toLong()).atZone(ZoneId.systemDefault()))
    fun clock(): String = t.format(Instant.now().atZone(ZoneId.systemDefault()))
    fun mins(sec: Int): String = if (sec >= 3600) "${sec / 3600}h ${(sec % 3600) / 60}m" else "${sec / 60}m ${sec % 60}s"
}
