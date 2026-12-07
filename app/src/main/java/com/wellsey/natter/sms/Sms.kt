package com.wellsey.natter.sms

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.wellsey.natter.data.numberKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Sending texts, and the bits of Android plumbing a texting app needs. */
object Sms {
    const val ACTION_SENT = "com.wellsey.natter.SMS_SENT"
    internal val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Asks Android's role list first (some phones, like ColorOS, report the old setting wrongly). */
    fun isDefault(ctx: Context): Boolean =
        runCatching { ctx.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_SMS) == true }.getOrDefault(false) ||
            Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName
    fun canRead(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    fun manager(ctx: Context, subId: Int = SubscriptionManager.getDefaultSmsSubscriptionId()): SmsManager {
        val m = ctx.getSystemService(SmsManager::class.java)
        return if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) m.createForSubscriptionId(subId) else m
    }

    /** Your own number(s), so they're left out of group chats. */
    fun ownNumbers(ctx: Context): Set<String> = runCatching {
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS) != PackageManager.PERMISSION_GRANTED) return emptySet()
        val sm = ctx.getSystemService(SubscriptionManager::class.java)
        sm.activeSubscriptionInfoList.orEmpty().mapNotNull { info ->
            if (Build.VERSION.SDK_INT >= 33) sm.getPhoneNumber(info.subscriptionId) else @Suppress("DEPRECATION") info.number
        }.filter { it.isNotBlank() }.map { numberKey(it) }.toSet()
    }.getOrDefault(emptySet())

    /**
     * Sends [text] (and an optional picture) to a conversation. One person and no picture is a
     * plain text; groups and pictures go as a picture message (MMS).
     */
    fun send(ctx: Context, recipients: List<String>, text: String, picture: Uri? = null) {
        val app = ctx.applicationContext
        val to = recipients.filter { it.isNotBlank() }.distinct()
        if (to.isEmpty() || (text.isBlank() && picture == null)) return
        io.launch {
            if (to.size == 1 && picture == null) sendText(app, to[0], text)
            else Mms.send(app, to, text, picture)
            MessageStore.refreshSoon(app)
        }
    }

    private fun sendText(ctx: Context, to: String, text: String) {
        val subId = SubscriptionManager.getDefaultSmsSubscriptionId()
        val thread = MessageStore.threadFor(ctx, listOf(to))
        val uri = MessageStore.saveOutgoingSms(ctx, to, text, thread, subId)
        val sm = manager(ctx, subId)
        val parts = sm.divideMessage(text)
        val sent = ArrayList<PendingIntent>()
        parts.forEachIndexed { i, _ ->
            sent += PendingIntent.getBroadcast(
                ctx, (System.nanoTime() and 0xFFFFFF).toInt() + i,
                Intent(ACTION_SENT, null, ctx, SmsSentReceiver::class.java).putExtra("uri", uri?.toString()).putExtra("last", i == parts.size - 1),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
            )
        }
        try {
            if (parts.size == 1) sm.sendTextMessage(to, null, text, sent[0], null)
            else sm.sendMultipartTextMessage(to, null, parts, sent, null)
        } catch (e: Exception) {
            uri?.let { MessageStore.setSmsType(ctx, it, Telephony.Sms.MESSAGE_TYPE_FAILED) }
        }
    }

    /** Sends a failed message again. */
    fun retry(ctx: Context, m: Msg, threadId: Long) {
        val to = MessageStore.recipients(ctx, threadId)
        MessageStore.deleteMessage(ctx, m)
        send(ctx, to, m.body, m.images.firstOrNull())
    }
}

/** Marks a text as sent (or failed) once the network has it. */
class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val uri = intent.getStringExtra("uri")?.let { Uri.parse(it) } ?: return
        if (resultCode != Activity.RESULT_OK) MessageStore.setSmsType(ctx, uri, Telephony.Sms.MESSAGE_TYPE_FAILED)
        else if (intent.getBooleanExtra("last", true)) MessageStore.setSmsType(ctx, uri, Telephony.Sms.MESSAGE_TYPE_SENT)
        MessageStore.refreshSoon(ctx)
    }
}

/** Android hands every incoming text to the default texting app here. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return
        val address = parts[0].displayOriginatingAddress ?: parts[0].originatingAddress ?: return
        val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
        val subId = intent.getIntExtra("subscription", SubscriptionManager.getDefaultSmsSubscriptionId())
        val done = goAsync()
        Sms.io.launch {
            try {
                MessageStore.saveIncomingSms(ctx, address, body, parts[0].timestampMillis, subId)
                val thread = MessageStore.threadFor(ctx, listOf(address))
                MessageNotifier.show(ctx, thread)
                MessageStore.refreshSoon(ctx)
            } finally {
                done.finish()
            }
        }
    }
}

/** "Reply with a message" when declining a call: Android asks the default texting app to send it. */
class RespondViaMessageService : android.app.Service() {
    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val number = intent?.data?.schemeSpecificPart?.substringBefore("?")
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (!number.isNullOrBlank() && !text.isNullOrBlank()) Sms.send(this, listOf(Uri.decode(number)), text)
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
