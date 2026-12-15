package com.wellsey.natter.calls

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CallLog
import android.telecom.TelecomManager
import com.wellsey.natter.MainActivity
import com.wellsey.natter.R
import com.wellsey.natter.data.PhoneData
import com.wellsey.natter.data.Spam
import com.wellsey.natter.util.Fmt

/** Natter's own missed-call notification, with Call back and Text (or Block, for likely spam). */
object MissedCalls {
    const val CHANNEL = "missed_calls"
    private const val ID = 7002
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private data class Missed(val number: String, val date: Long)

    /** How many missed calls you haven't seen yet. */
    fun unseenCount(ctx: Context): Int = unseen(ctx).size

    /** Missed calls you haven't seen yet, newest first. */
    private fun unseen(ctx: Context): List<Missed> {
        if (!PhoneData.has(ctx, Manifest.permission.READ_CALL_LOG)) return emptyList()
        val out = ArrayList<Missed>()
        try {
            ctx.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DATE),
                "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.NEW} = 1",
                arrayOf(CallLog.Calls.MISSED_TYPE.toString()),
                "${CallLog.Calls.DATE} DESC"
            )?.use { c ->
                while (c.moveToNext() && out.size < 20) out.add(Missed(c.getString(0) ?: "", c.getLong(1)))
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun nameFor(ctx: Context, number: String): String =
        PhoneData.lookup(ctx, number)?.name ?: if (number.isBlank()) "Private number" else Fmt.pretty(number)

    /** Runs off the main thread: it reads the call log and contacts. */
    fun show(ctx: Context, count: Int, number: String?) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (count <= 0) {
            nm.cancel(ID)
            return
        }
        val list = unseen(ctx).ifEmpty { listOf(Missed(number ?: "", System.currentTimeMillis())) }
        val total = maxOf(count, 1)

        val open = PendingIntent.getActivity(
            ctx, 20,
            Intent(ctx, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_RECENTS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            FLAGS
        )
        val clear = PendingIntent.getBroadcast(
            ctx, 21, Intent(ctx, CallActionReceiver::class.java).setAction(CallActionReceiver.CLEAR_MISSED), FLAGS
        )
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_missed)
            .setColor(0xFFFF453A.toInt())
            .setCategory(Notification.CATEGORY_MISSED_CALL)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setDeleteIntent(clear)
            .setWhen(list.first().date)
            .setShowWhen(true)
            .setNumber(total)
            .also { nb -> com.wellsey.natter.ui.components.echoBitmap(ctx, R.drawable.echo_missed)?.let { nb.setLargeIcon(android.graphics.drawable.Icon.createWithBitmap(it)) } }

        if (total == 1) {
            val m = list.first()
            val caller = PhoneData.lookup(ctx, m.number)
            val name = caller?.name ?: if (m.number.isBlank()) "Private number" else Fmt.pretty(m.number)
            val spam = if (caller == null) Spam.check(ctx, m.number) else null
            b.setContentTitle(if (spam != null) "Missed call · ${spam.label.lowercase()}" else "Missed call")
            b.setContentText(if (spam != null) "$name · ${spam.reason}" else name)
            if (m.number.isNotBlank()) {
                b.addAction(action(ctx, "Call back", CallActionReceiver.CALL_BACK, m.number, 22))
                if (spam != null) {
                    b.addAction(action(ctx, "Block", CallActionReceiver.BLOCK, m.number, 23))
                } else {
                    val sms = PendingIntent.getActivity(
                        ctx, 24,
                        Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", m.number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        FLAGS
                    )
                    b.addAction(Notification.Action.Builder(null, "Text", sms).build())
                }
            }
        } else {
            val lines = list.take(6).map { nameFor(ctx, it.number) to it.date }
            val style = Notification.InboxStyle()
            lines.forEach { (n, d) -> style.addLine("$n · ${Fmt.whenShort(d)}") }
            b.setContentTitle("$total missed calls")
                .setContentText(lines.map { it.first }.distinct().joinToString(", "))
                .setStyle(style)
        }
        try {
            nm.notify(ID, b.build())
        } catch (_: Exception) {
        }
    }

    private fun action(ctx: Context, title: String, act: String, number: String, code: Int): Notification.Action {
        val pi = PendingIntent.getBroadcast(
            ctx, code,
            Intent(ctx, CallActionReceiver::class.java).setAction(act).putExtra(CallActionReceiver.EXTRA_NUMBER, number),
            FLAGS
        )
        return Notification.Action.Builder(null, title, pi).build()
    }

    /** Clears the notification and tells Android the missed calls have been seen. */
    @SuppressLint("MissingPermission")
    fun clear(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).cancel(ID)
        try {
            ctx.getSystemService(TelecomManager::class.java).cancelMissedCallsNotification()
        } catch (_: Exception) {
        }
    }
}

/**
 * When Natter is the default phone app and has this receiver, Android hands missed calls
 * to Natter instead of showing its own notification.
 */
class MissedCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        val count = intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, 0)
        val number = intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER)
        val pending = goAsync()
        Thread {
            try {
                MissedCalls.show(context.applicationContext, count, number)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
