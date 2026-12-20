package com.wellsey.natter.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Event
import com.wellsey.natter.MainActivity
import com.wellsey.natter.R
import com.wellsey.natter.calls.CallActionReceiver
import com.wellsey.natter.calls.MissedCalls
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Tells you at 9am whose birthday it is, with buttons to ring or text them. Birthdays come from your contacts. */
object Birthdays {
    private const val CHANNEL = "birthdays"
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    /** Sets the next 9am check. Harmless to repeat. */
    fun schedule(ctx: Context) {
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(ctx, 60, Intent(ctx, BirthdayReceiver::class.java).setAction(BirthdayReceiver.CHECK), FLAGS)
        if (!SettingsStore.settings.value.birthdays) {
            alarms.cancel(intent)
            return
        }
        val today = LocalDate.now().atTime(LocalTime.of(9, 0))
        val next = if (java.time.LocalDateTime.now().isBefore(today)) today else today.plusDays(1)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intent)
    }

    /** "1990-06-21", "19900621", "--06-21" or "--0621": the year is optional. */
    fun dayOf(text: String): Pair<Int, Int>? {
        val m = Regex("""^(?:\d{4}-?|--)(\d{2})-?(\d{2})(?:T.*)?$""").find(text.trim()) ?: return null
        val month = m.groupValues[1].toInt()
        val day = m.groupValues[2].toInt()
        return if (month in 1..12 && day in 1..31) month to day else null
    }

    fun isOn(birthday: Pair<Int, Int>, d: LocalDate): Boolean =
        birthday == (d.monthValue to d.dayOfMonth) ||
            // People born on 29 February get 28 February most years
            (birthday == (2 to 29) && !d.isLeapYear && d.monthValue == 2 && d.dayOfMonth == 28)

    private fun today(ctx: Context): List<Contact> {
        if (!PhoneData.has(ctx, Manifest.permission.READ_CONTACTS)) return emptyList()
        val ids = HashSet<Long>()
        ctx.contentResolver.query(
            ContactsContract.Data.CONTENT_URI, arrayOf(Event.CONTACT_ID, Event.START_DATE),
            "${ContactsContract.Data.MIMETYPE}=? AND ${Event.TYPE}=${Event.TYPE_BIRTHDAY}", arrayOf(Event.CONTENT_ITEM_TYPE), null,
        )?.use { c ->
            while (c.moveToNext()) if (dayOf(c.getString(1).orEmpty())?.let { isOn(it, LocalDate.now()) } == true) ids += c.getLong(0)
        }
        return if (ids.isEmpty()) emptyList() else PhoneData.loadContacts(ctx).filter { it.id in ids }
    }

    @SuppressLint("MissingPermission")
    fun check(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Birthdays", NotificationManager.IMPORTANCE_DEFAULT))
        today(ctx).take(5).forEachIndexed { i, c ->
            val number = c.numbers.firstOrNull()?.number ?: return@forEachIndexed
            val first = c.name.trim().split(" ").first()
            val text = PendingIntent.getActivity(
                ctx, 70 + i,
                Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).setClass(ctx, MainActivity::class.java)
                    .putExtra("sms_body", "Happy birthday $first! ").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS,
            )
            runCatching {
                nm.notify(
                    7100 + i,
                    Notification.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_call).setColor(0xFF34D399.toInt())
                        .setContentTitle("It's ${c.name}'s birthday").setContentText("Ring or send a text").setContentIntent(text).setAutoCancel(true)
                        .addAction(MissedCalls.action(ctx, "Call", CallActionReceiver.CALL_BACK, number, 80 + i))
                        .addAction(Notification.Action.Builder(null, "Text", text).build()).build(),
                )
            }
        }
    }
}

class BirthdayReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != CHECK) {
            // Alarms are lost when the phone restarts or the app updates
            Birthdays.schedule(ctx)
            return
        }
        val wait = goAsync()
        Thread {
            try {
                if (SettingsStore.settings.value.birthdays) Birthdays.check(ctx)
                Birthdays.schedule(ctx)
            } catch (e: Exception) {
                // Tomorrow's check is already wanted, even if today's failed
                runCatching { Birthdays.schedule(ctx) }
            } finally {
                wait.finish()
            }
        }.start()
    }

    companion object { const val CHECK = "com.wellsey.natter.BIRTHDAYS" }
}
