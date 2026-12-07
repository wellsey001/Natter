package com.wellsey.natter.sms

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.FileProvider
import com.wellsey.natter.data.numberKey
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Picture and group messages. Android's MMS service does the network part; as the default
 * texting app Natter builds and reads the messages, and saves them itself.
 */
object Mms {
    /** The system apps that move MMS data need to read and write our temporary files. */
    private val SYSTEM_PACKAGES = listOf("com.android.phone", "com.android.mms.service")

    private fun dir(ctx: Context) = File(ctx.cacheDir, "mms").apply { mkdirs() }
    private fun share(ctx: Context, f: File): Uri {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        SYSTEM_PACKAGES.forEach {
            runCatching { ctx.grantUriPermission(it, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        return uri
    }

    private fun maxSize(ctx: Context): Int = runCatching {
        Sms.manager(ctx).carrierConfigValues.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, 300 * 1024)
    }.getOrDefault(300 * 1024).coerceIn(100 * 1024, 1024 * 1024)

    /** Shrinks a photo to fit the network's picture-message limit. */
    private fun jpeg(ctx: Context, picture: Uri, limit: Int): ByteArray {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, picture)) { d, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = (1280f / maxOf(w, h)).coerceAtMost(1f)
            d.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        var b = bmp
        var q = 85
        while (true) {
            val out = ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.JPEG, q, out)
            if (out.size() <= limit || (q <= 35 && b.width <= 480)) return out.toByteArray()
            if (q > 45) q -= 10 else b = Bitmap.createScaledBitmap(b, (b.width * 0.75f).toInt(), (b.height * 0.75f).toInt(), true)
        }
    }

    fun send(ctx: Context, to: List<String>, text: String, picture: Uri?) {
        val limit = maxSize(ctx)
        val parts = mutableListOf<Pdu.Outgoing>()
        val saved = mutableListOf<Pdu.Part>()
        if (picture != null) {
            val img = runCatching { jpeg(ctx, picture, (limit * 0.85).toInt()) }.getOrNull()
            if (img != null) {
                parts += Pdu.Outgoing("image/jpeg", "image0.jpg", img)
                saved += Pdu.Part("image/jpeg", "image0.jpg", 106, img, "image0", "image0.jpg")
            }
        }
        if (text.isNotBlank()) {
            val bytes = text.toByteArray(Charsets.UTF_8)
            parts += Pdu.Outgoing("text/plain", "text0.txt", bytes)
            saved += Pdu.Part("text/plain", "text0.txt", 106, bytes, "text0", "text0.txt")
        }
        if (parts.isEmpty()) return
        val thread = MessageStore.threadFor(ctx, to)
        val uri = MessageStore.saveMms(ctx, Telephony.Mms.MESSAGE_BOX_OUTBOX, thread, null, to, emptyList(), saved, System.currentTimeMillis(), null, null, null)
        val file = File(dir(ctx), "send-${System.nanoTime()}.pdu")
        file.writeBytes(Pdu.sendRequest(to, parts))
        val sent = PendingIntent.getBroadcast(
            ctx, (System.nanoTime() and 0xFFFFFF).toInt(),
            Intent(ctx, MmsSentReceiver::class.java).putExtra("uri", uri?.toString()).putExtra("file", file.path),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT
        )
        try {
            Sms.manager(ctx).sendMultimediaMessage(ctx, share(ctx, file), null, null, sent)
        } catch (e: Exception) {
            uri?.let { MessageStore.setMmsBox(ctx, it, 5) }
            file.delete()
        }
    }

    /** A "picture message waiting" notice has arrived: fetch the message. */
    fun download(ctx: Context, notice: Pdu.Message, subId: Int) {
        val location = notice.contentLocation ?: return
        // Networks sometimes send the same notice twice.
        val prefs = ctx.getSharedPreferences("mms", Context.MODE_PRIVATE)
        val key = notice.transactionId ?: location
        val seen = prefs.getStringSet("seen", emptySet())!!
        if (key in seen) return
        prefs.edit().putStringSet("seen", (seen + key).toList().takeLast(200).toSet()).apply()

        val file = File(dir(ctx), "get-${System.nanoTime()}.pdu")
        file.createNewFile()
        val done = PendingIntent.getBroadcast(
            ctx, (System.nanoTime() and 0xFFFFFF).toInt(),
            Intent(ctx, MmsDownloadedReceiver::class.java).putExtra("file", file.path).putExtra("from", notice.from),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT
        )
        try {
            Sms.manager(ctx, subId).downloadMultimediaMessage(ctx, location, share(ctx, file), null, done)
        } catch (e: Exception) {
            file.delete()
            MessageNotifier.failedPicture(ctx, notice.from)
        }
    }

    /** Saves a downloaded picture message into the right conversation. */
    fun saveDownloaded(ctx: Context, bytes: ByteArray) {
        val m = Pdu.parse(bytes)
        if (m.type != Pdu.TYPE_RETRIEVE_CONF) return
        val mine = Sms.ownNumbers(ctx)
        val from = m.from ?: ""
        val others = (m.to + m.cc).filter { numberKey(it) !in mine && numberKey(it) != numberKey(from) }
        // With only one "to" (that's us), it's a one-to-one message; otherwise a group.
        val people = if (m.to.size + m.cc.size <= 1) listOf(from) else listOf(from) + others
        val thread = MessageStore.threadFor(ctx, people.filter { it.isNotBlank() }.ifEmpty { listOf(from) })
        MessageStore.saveMms(
            ctx, Telephony.Mms.MESSAGE_BOX_INBOX, thread, from, m.to, m.cc, m.parts,
            (m.date ?: (System.currentTimeMillis() / 1000)) * 1000, m.subject, m.transactionId, m.messageId,
        )
        MessageNotifier.show(ctx, thread)
        MessageStore.refreshSoon(ctx)
    }
}

/** Android hands "picture message waiting" notices to the default texting app here. */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val data = intent.getByteArrayExtra("data") ?: return
        val subId = intent.getIntExtra("subscription", SubscriptionManager.getDefaultSmsSubscriptionId())
        val done = goAsync()
        Sms.io.launch {
            try {
                val notice = runCatching { Pdu.parse(data) }.getOrNull()
                if (notice?.type == Pdu.TYPE_NOTIFICATION_IND) Mms.download(ctx.applicationContext, notice, subId)
            } finally {
                done.finish()
            }
        }
    }
}

class MmsDownloadedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val file = intent.getStringExtra("file")?.let { File(it) } ?: return
        val ok = resultCode == Activity.RESULT_OK
        val from = intent.getStringExtra("from")
        val done = goAsync()
        Sms.io.launch {
            try {
                if (ok && file.length() > 0) runCatching { Mms.saveDownloaded(ctx.applicationContext, file.readBytes()) }
                    .onFailure { MessageNotifier.failedPicture(ctx, from) }
                else MessageNotifier.failedPicture(ctx, from)
            } finally {
                file.delete()
                done.finish()
            }
        }
    }
}

class MmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        intent.getStringExtra("uri")?.let { Uri.parse(it) }?.let {
            MessageStore.setMmsBox(ctx, it, if (resultCode == Activity.RESULT_OK) Telephony.Mms.MESSAGE_BOX_SENT else 5)
        }
        intent.getStringExtra("file")?.let { File(it).delete() }
        MessageStore.refreshSoon(ctx)
    }
}
