package com.wellsey.natter.calls

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.telecom.Call
import com.wellsey.natter.R

/**
 * The incoming-call notification (which also opens the call screen over the lock screen)
 * and the ongoing-call notification with a hang-up button.
 */
object CallNotifier {
    private const val INCOMING = "incoming_calls"
    private const val ONGOING = "ongoing_calls"
    private const val ID = 7001
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        // Android plays the ringtone itself, so the channels stay silent.
        nm.createNotificationChannel(
            NotificationChannel(INCOMING, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(ONGOING, "Ongoing calls", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(MissedCalls.CHANNEL, "Missed calls", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun update(ctx: Context, calls: List<CallUi>) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val c = CallManager.primary(calls)
        if (c == null) {
            nm.cancel(ID)
            return
        }
        val open = PendingIntent.getActivity(
            ctx, 10, Intent(ctx, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS
        )
        try {
            nm.notify(ID, if (c.isRinging) incoming(ctx, c, open) else ongoing(ctx, c, open))
        } catch (_: Exception) {
        }
    }

    private fun incoming(ctx: Context, c: CallUi, open: PendingIntent): Notification {
        val answer = PendingIntent.getActivity(
            ctx, 11,
            Intent(ctx, InCallActivity::class.java).setAction(InCallActivity.ACTION_ANSWER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            FLAGS
        )
        val decline = broadcast(ctx, CallActionReceiver.DECLINE, 13)
        val builder = Notification.Builder(ctx, INCOMING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setColor(0xFF34D399.toInt())
            .setContentTitle(c.title)
            .setContentText(c.spam?.let { "${it.label} · Incoming call" } ?: "Incoming call")
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
        return try {
            val person = Person.Builder().setName(c.title).setImportant(true).build()
            val style = Notification.CallStyle.forIncomingCall(person, decline, answer)
            c.spam?.let { style.setVerificationText("${it.label}: ${it.reason}") }
            builder.setStyle(style).build()
        } catch (e: Exception) {
            builder.setStyle(null)
                .addAction(Notification.Action.Builder(null, "Decline", decline).build())
                .addAction(Notification.Action.Builder(null, "Answer", answer).build())
                .build()
        }
    }

    private fun ongoing(ctx: Context, c: CallUi, open: PendingIntent): Notification {
        val hangup = broadcast(ctx, CallActionReceiver.HANG_UP, 12)
        val text = when (c.state) {
            Call.STATE_ACTIVE -> "On a call"
            Call.STATE_HOLDING -> "On hold"
            Call.STATE_SELECT_PHONE_ACCOUNT -> "Choose a SIM"
            else -> "Calling…"
        }
        val builder = Notification.Builder(ctx, ONGOING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setColor(0xFF34D399.toInt())
            .setContentTitle(c.title)
            .setContentText(text)
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Hang up", hangup).build())
        if (c.state == Call.STATE_ACTIVE && c.connectTime > 0) {
            builder.setUsesChronometer(true).setWhen(c.connectTime).setShowWhen(true)
        }
        return builder.build()
    }

    private fun broadcast(ctx: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, CallActionReceiver::class.java).setAction(action), FLAGS)
}
