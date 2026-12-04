package com.queststore.ui

import java.text.DateFormat
import java.util.Date
import java.util.Locale

object Format {
    fun size(bytes: Long): String {
        if (bytes <= 0) return "—"
        val units = arrayOf("Б", "КБ", "МБ", "ГБ", "ТБ")
        var v = bytes.toDouble()
        var i = 0
        while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
        return if (i <= 1) "%.0f %s".format(Locale.US, v, units[i])
        else "%.1f %s".format(Locale.US, v, units[i])
    }

    fun speed(bps: Long): String = if (bps <= 0) "" else "${size(bps)}/с"

    fun eta(remaining: Long, bps: Long): String {
        if (bps <= 0 || remaining <= 0) return ""
        val s = remaining / bps
        return when {
            s >= 3600 -> "%d ч %02d мин".format(s / 3600, (s % 3600) / 60)
            s >= 60 -> "%d мин %02d с".format(s / 60, s % 60)
            else -> "$s с"
        }
    }

    fun dateTime(ms: Long): String =
        if (ms <= 0) "никогда"
        else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))
}
