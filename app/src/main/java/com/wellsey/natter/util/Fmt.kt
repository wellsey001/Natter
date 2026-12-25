package com.wellsey.natter.util

import android.telephony.PhoneNumberUtils
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object Fmt {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val country: String get() = Locale.getDefault().country.ifBlank { "GB" }

    fun pretty(number: String): String =
        if (number.isBlank()) number else PhoneNumberUtils.formatNumber(number, country) ?: number

    fun duration(sec: Long): String = when {
        sec < 60 -> "${sec}s"
        sec < 3600 -> "${sec / 60}m ${sec % 60}s"
        else -> "${sec / 3600}h ${(sec % 3600) / 60}m"
    }

    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val ss = s % 60
        return if (h > 0) String.format(Locale.UK, "%d:%02d:%02d", h, m, ss)
        else String.format(Locale.UK, "%d:%02d", m, ss)
    }

    private fun at(ms: Long): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(zone)
    private fun fmt(p: String) = DateTimeFormatter.ofPattern(p, Locale.UK)

    fun whenShort(ms: Long): String {
        val d = at(ms)
        val today = LocalDate.now(zone)
        val day = d.toLocalDate()
        return when {
            day == today -> d.format(fmt("HH:mm"))
            day == today.minusDays(1) -> "Yesterday"
            day.isAfter(today.minusDays(7)) -> d.format(fmt("EEE"))
            day.year == today.year -> d.format(fmt("d MMM"))
            else -> d.format(fmt("d MMM yyyy"))
        }
    }

    fun dayLabel(ms: Long): String {
        val d = at(ms)
        val today = LocalDate.now(zone)
        val day = d.toLocalDate()
        return when {
            day == today -> "Today"
            day == today.minusDays(1) -> "Yesterday"
            day.year == today.year -> d.format(fmt("EEEE d MMMM"))
            else -> d.format(fmt("d MMMM yyyy"))
        }
    }

    /** The time a message was sent, like 14:05. */
    fun timeOfDay(ms: Long): String = at(ms).format(fmt("HH:mm"))

    fun whenFull(ms: Long): String = at(ms).format(fmt("EEE d MMM yyyy, HH:mm"))

    fun ago(ms: Long): String {
        val days = ((System.currentTimeMillis() - ms) / 86_400_000L).toInt()
        return when {
            days < 1 -> "today"
            days < 2 -> "yesterday"
            days < 14 -> "$days days ago"
            days < 60 -> "${days / 7} weeks ago"
            days < 365 -> "${days / 30} months ago"
            else -> "over a year ago"
        }
    }

    fun greeting(): String = when (LocalTime.now().hour) {
        in 5..11 -> "Morning"
        in 12..17 -> "Afternoon"
        else -> "Evening"
    }
}
