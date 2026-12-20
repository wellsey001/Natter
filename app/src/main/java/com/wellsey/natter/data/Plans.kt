package com.wellsey.natter.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract.Instances
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** The next thing in your calendar with someone, for the call screen. Reads the phone's calendars, the same ones Sundial shows. */
object Plans {
    fun allowed(ctx: Context) = PhoneData.has(ctx, Manifest.permission.READ_CALENDAR)

    /** "Sat 20 Dec, 19:00: Dinner with Sam", or null. */
    fun next(ctx: Context, name: String): String? {
        if (!SettingsStore.settings.value.showPlans || !allowed(ctx)) return null
        val now = System.currentTimeMillis()
        val uri = Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, now); ContentUris.appendId(it, now + 90L * 86_400_000) }.build()
        return try {
            ctx.contentResolver.query(uri, arrayOf(Instances.TITLE, Instances.BEGIN, Instances.ALL_DAY, Instances.STATUS), null, null, "${Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(0) ?: continue
                    if (c.getInt(3) == 2 || !mentions(title, name)) continue
                    val allDay = c.getInt(2) == 1
                    val at = Instant.ofEpochMilli(c.getLong(1)).atZone(if (allDay) ZoneOffset.UTC else ZoneId.systemDefault())
                    val day = when (at.toLocalDate()) {
                        LocalDate.now() -> "Today"
                        LocalDate.now().plusDays(1) -> "Tomorrow"
                        else -> at.format(DateTimeFormatter.ofPattern("EEE d MMM"))
                    }
                    return@use "$day${if (allDay) "" else ", " + at.format(DateTimeFormatter.ofPattern("HH:mm"))}: $title"
                }
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    /** True if an event's title names this person: their full name, or their first name as a whole word. */
    fun mentions(title: String, name: String): Boolean {
        val full = name.trim()
        if (full.length < 2) return false
        val first = full.split(Regex("""\s+""")).first()
        return listOf(full, first).filter { it.length >= 3 || it == full }
            .any { Regex("""(?<![\p{L}\p{N}])${Regex.escape(it)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE).containsMatchIn(title) }
    }
}
