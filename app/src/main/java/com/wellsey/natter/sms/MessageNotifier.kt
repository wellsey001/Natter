package com.wellsey.natter.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import com.wellsey.natter.MainActivity
import com.wellsey.natter.R
import com.wellsey.natter.data.PhoneData
import com.wellsey.natter.util.Fmt
import kotlinx.coroutines.launch

/** Notifications for new texts, with Reply and Mark as read. */
object MessageNotifier {
    const val CHANNEL = "messages"
    const val EXTRA_THREAD = "com.wellsey.natter.THREAD"
    private const val KEY_REPLY = "reply"

    fun createChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Messages", NotificationManager.IMPORTANCE_HIGH).apply { description = "New texts and picture messages" }
        )
    }

    private fun allowed(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun id(threadId: Long) = (threadId % Int.MAX_VALUE).toInt() + 5000

    fun cancel(ctx: Context, threadId: Long) = NotificationManagerCompat.from(ctx).cancel(id(threadId))

    fun openIntent(ctx: Context, threadId: Long): PendingIntent = PendingIntent.getActivity(
        ctx, id(threadId),
        Intent(ctx, MainActivity::class.java).putExtra(EXTRA_THREAD, threadId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Shows (or updates) the notification for a conversation with its unread messages. */
    fun show(ctx: Context, threadId: Long) {
        if (!allowed(ctx)) return
        val unread = MessageStore.messages(ctx, threadId, 40).filter { it.incoming }.takeLast(6)
        if (unread.isEmpty()) return
        val people = HashMap<String, Person>()
        fun person(address: String): Person = people.getOrPut(address) {
            val c = PhoneData.lookup(ctx, address)
            val b = Person.Builder().setName(c?.name ?: Fmt.pretty(address)).setKey(address)
            c?.photoUri?.let { uri ->
                runCatching { ctx.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
                    ?.let { b.setIcon(IconCompat.createWithBitmap(it)) }
            }
            b.build()
        }
        val me = Person.Builder().setName("You").build()
        val recipients = MessageStore.recipients(ctx, threadId)
        val style = NotificationCompat.MessagingStyle(me)
        if (recipients.size > 1) style.setConversationTitle(recipients.joinToString(", ") { person(it).name ?: it }).setGroupConversation(true)
        unread.forEach { m ->
            val text = when {
                m.body.isNotBlank() -> m.body
                m.images.isNotEmpty() -> "Picture"
                else -> "Message"
            }
            style.addMessage(text, m.date, person(m.address.ifBlank { recipients.firstOrNull() ?: "" }))
        }
        val reply = NotificationCompat.Action.Builder(
            R.drawable.ic_stat_message, "Reply",
            PendingIntent.getBroadcast(
                ctx, id(threadId), Intent(ctx, MessageActionReceiver::class.java).setAction("reply").putExtra(EXTRA_THREAD, threadId),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        ).addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY).setAllowGeneratedReplies(true).build()
        val read = NotificationCompat.Action.Builder(
            R.drawable.ic_stat_message, "Mark as read",
            PendingIntent.getBroadcast(
                ctx, id(threadId) + 1, Intent(ctx, MessageActionReceiver::class.java).setAction("read").putExtra(EXTRA_THREAD, threadId),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        ).setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).setShowsUserInterface(false).build()
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setLargeIcon(com.wellsey.natter.ui.components.echoBitmap(ctx, R.drawable.echo_message))
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(openIntent(ctx, threadId))
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .addAction(reply)
            .addAction(read)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id(threadId), n)
        } catch (_: SecurityException) {
        }
    }

    fun failedPicture(ctx: Context, from: String?) {
        if (!allowed(ctx)) return
        val name = from?.let { PhoneData.lookup(ctx, it)?.name ?: Fmt.pretty(it) } ?: "someone"
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle("A picture message didn't download")
            .setContentText("From $name. Check mobile data is on; it'll try again if they resend it.")
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify((System.currentTimeMillis() % 100000).toInt() + 90000, n)
        } catch (_: SecurityException) {
        }
    }

    fun replyText(intent: Intent): String? = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString()
}

/** Reply and Mark as read, straight from the notification. */
class MessageActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val thread = intent.getLongExtra(MessageNotifier.EXTRA_THREAD, -1)
        if (thread < 0) return
        val done = goAsync()
        Sms.io.launch {
            try {
                when (intent.action) {
                    "reply" -> {
                        val text = MessageNotifier.replyText(intent)
                        if (!text.isNullOrBlank()) Sms.send(ctx, MessageStore.recipients(ctx, thread), text)
                        MessageStore.markRead(ctx, thread)
                    }
                    "read" -> MessageStore.markRead(ctx, thread)
                }
            } finally {
                done.finish()
            }
        }
    }
}
