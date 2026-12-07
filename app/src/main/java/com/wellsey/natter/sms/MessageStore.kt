package com.wellsey.natter.sms

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** One conversation in the list. */
data class Convo(
    val threadId: Long,
    val addresses: List<String>,
    val snippet: String,
    val date: Long,
    val unread: Boolean,
    val count: Int,
) {
    val group: Boolean get() = addresses.size > 1
}

/** One text or picture message. */
data class Msg(
    val id: Long,
    val mms: Boolean,
    val incoming: Boolean,
    val address: String,
    val body: String,
    val date: Long,
    val images: List<Uri> = emptyList(),
    val failed: Boolean = false,
    val sending: Boolean = false,
) {
    val key: String get() = (if (mms) "m" else "s") + id
}

/**
 * Natter's view of the phone's message store (the same one every texting app uses).
 * As the default texting app, Natter also writes incoming and sent messages into it.
 */
object MessageStore {
    private val SMS = Telephony.Sms.CONTENT_URI
    private val MMS = Telephony.Mms.CONTENT_URI
    private val CONVERSATIONS = Uri.parse("content://mms-sms/conversations?simple=true")
    private val CANONICAL = Uri.parse("content://mms-sms/canonical-addresses")

    private val _convos = MutableStateFlow<List<Convo>>(emptyList())
    val convos: StateFlow<List<Convo>> = _convos
    /** Goes up whenever any message changes, so open chats can reload. */
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watching = false
    private var pending: Job? = null

    /** Starts keeping the conversation list up to date. Safe to call more than once. */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        if (!Sms.canRead(app)) return
        if (!watching) {
            watching = true
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = refreshSoon(app)
            }
            runCatching { app.contentResolver.registerContentObserver(Uri.parse("content://mms-sms/"), true, observer) }
            runCatching { app.contentResolver.registerContentObserver(SMS, true, observer) }
        }
        refreshSoon(app, 0)
    }

    fun refreshSoon(ctx: Context, wait: Long = 250) {
        pending?.cancel()
        pending = scope.launch {
            delay(wait)
            _convos.value = runCatching { conversations(ctx) }.getOrDefault(_convos.value)
            _changes.value++
        }
    }

    private fun canonical(ctx: Context): Map<Long, String> {
        val out = HashMap<Long, String>()
        ctx.contentResolver.query(CANONICAL, arrayOf("_id", "address"), null, null, null)?.use { c ->
            while (c.moveToNext()) out[c.getLong(0)] = c.getString(1) ?: ""
        }
        return out
    }

    fun conversations(ctx: Context): List<Convo> {
        val addr = canonical(ctx)
        val out = mutableListOf<Convo>()
        ctx.contentResolver.query(
            CONVERSATIONS, arrayOf("_id", "date", "message_count", "recipient_ids", "snippet", "read", "has_attachment"),
            null, null, "date DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                val count = c.getInt(2)
                if (count == 0) continue
                val ids = (c.getString(3) ?: "").split(" ").mapNotNull { it.toLongOrNull() }
                val snippet = c.getString(4)?.takeIf { it.isNotBlank() } ?: if (c.getInt(6) == 1) "Picture" else ""
                out += Convo(c.getLong(0), ids.mapNotNull { addr[it] }.filter { it.isNotBlank() }, snippet, c.getLong(1), c.getInt(5) == 0, count)
            }
        }
        return out
    }

    fun recipients(ctx: Context, threadId: Long): List<String> =
        _convos.value.firstOrNull { it.threadId == threadId }?.addresses
            ?: runCatching { conversations(ctx).firstOrNull { it.threadId == threadId }?.addresses }.getOrNull()
            ?: emptyList()

    fun threadFor(ctx: Context, addresses: Collection<String>): Long =
        Telephony.Threads.getOrCreateThreadId(ctx, addresses.toSet())

    /** The latest [limit] messages in a conversation, oldest first. */
    fun messages(ctx: Context, threadId: Long, limit: Int = 400): List<Msg> {
        val out = mutableListOf<Msg>()
        ctx.contentResolver.query(
            SMS, arrayOf("_id", "address", "body", "date", "type"), "thread_id=?", arrayOf("$threadId"), "date DESC LIMIT $limit"
        )?.use { c ->
            while (c.moveToNext()) {
                val type = c.getInt(4)
                out += Msg(
                    c.getLong(0), false, type == Telephony.Sms.MESSAGE_TYPE_INBOX, c.getString(1) ?: "", c.getString(2) ?: "", c.getLong(3),
                    failed = type == Telephony.Sms.MESSAGE_TYPE_FAILED,
                    sending = type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED,
                )
            }
        }
        val mms = mutableListOf<Triple<Long, Long, Int>>()
        ctx.contentResolver.query(MMS, arrayOf("_id", "date", "msg_box"), "thread_id=?", arrayOf("$threadId"), "date DESC LIMIT $limit")?.use { c ->
            while (c.moveToNext()) mms += Triple(c.getLong(0), c.getLong(1) * 1000, c.getInt(2))
        }
        if (mms.isNotEmpty()) {
            val texts = HashMap<Long, StringBuilder>()
            val images = HashMap<Long, MutableList<Uri>>()
            val ids = mms.joinToString(",") { it.first.toString() }
            ctx.contentResolver.query(Uri.parse("content://mms/part"), arrayOf("_id", "mid", "ct", "text"), "mid IN ($ids)", null, "seq ASC")?.use { c ->
                while (c.moveToNext()) {
                    val mid = c.getLong(1)
                    val ct = c.getString(2) ?: ""
                    when {
                        ct == "text/plain" -> texts.getOrPut(mid) { StringBuilder() }.apply { if (isNotEmpty()) append("\n"); append(c.getString(3) ?: "") }
                        ct.startsWith("image/") -> images.getOrPut(mid) { mutableListOf() } += Uri.parse("content://mms/part/${c.getLong(0)}")
                    }
                }
            }
            mms.forEach { (id, date, box) ->
                val incoming = box == Telephony.Mms.MESSAGE_BOX_INBOX
                out += Msg(
                    id, true, incoming, if (incoming) mmsSender(ctx, id) else "", texts[id]?.toString() ?: "", date, images[id].orEmpty(),
                    failed = box == 5, sending = box == Telephony.Mms.MESSAGE_BOX_OUTBOX,
                )
            }
        }
        return out.sortedBy { it.date }.takeLast(limit)
    }

    private fun mmsSender(ctx: Context, id: Long): String {
        ctx.contentResolver.query(Uri.parse("content://mms/$id/addr"), arrayOf("address"), "type=137", null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0) ?: ""
        }
        return ""
    }

    fun markRead(ctx: Context, threadId: Long) {
        val v = ContentValues().apply { put("read", 1); put("seen", 1) }
        runCatching { ctx.contentResolver.update(SMS, v, "thread_id=? AND (read=0 OR seen=0)", arrayOf("$threadId")) }
        runCatching { ctx.contentResolver.update(MMS, v, "thread_id=? AND (read=0 OR seen=0)", arrayOf("$threadId")) }
        MessageNotifier.cancel(ctx, threadId)
    }

    fun deleteThread(ctx: Context, threadId: Long) {
        runCatching { ctx.contentResolver.delete(Uri.parse("content://mms-sms/conversations/$threadId"), null, null) }
        MessageNotifier.cancel(ctx, threadId)
    }

    fun deleteMessage(ctx: Context, m: Msg) {
        runCatching { ctx.contentResolver.delete(Uri.parse(if (m.mms) "content://mms/${m.id}" else "content://sms/${m.id}"), null, null) }
    }

    // ---------- writing (the default texting app's job) ----------

    fun saveIncomingSms(ctx: Context, address: String, body: String, sentAt: Long, subId: Int): Uri? {
        val v = ContentValues().apply {
            put("address", address); put("body", body); put("date", System.currentTimeMillis()); put("date_sent", sentAt)
            put("read", 0); put("seen", 0); put("type", Telephony.Sms.MESSAGE_TYPE_INBOX); put("sub_id", subId)
        }
        return runCatching { ctx.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, v) }.getOrNull()
    }

    fun saveOutgoingSms(ctx: Context, address: String, body: String, threadId: Long, subId: Int): Uri? {
        val v = ContentValues().apply {
            put("address", address); put("body", body); put("date", System.currentTimeMillis()); put("thread_id", threadId)
            put("read", 1); put("seen", 1); put("type", Telephony.Sms.MESSAGE_TYPE_OUTBOX); put("sub_id", subId)
        }
        return runCatching { ctx.contentResolver.insert(Telephony.Sms.Outbox.CONTENT_URI, v) }.getOrNull()
    }

    fun setSmsType(ctx: Context, uri: Uri, type: Int) {
        runCatching { ctx.contentResolver.update(uri, ContentValues().apply { put("type", type) }, null, null) }
    }

    /** Saves a picture message (incoming, or one we're sending). Returns its uri. */
    fun saveMms(
        ctx: Context, box: Int, threadId: Long, from: String?, to: List<String>, cc: List<String>,
        parts: List<Pdu.Part>, date: Long, subject: String?, transactionId: String?, messageId: String?,
    ): Uri? = runCatching {
        val v = ContentValues().apply {
            put("thread_id", threadId); put("date", date / 1000); put("date_sent", date / 1000)
            put("msg_box", box); put("read", if (box == Telephony.Mms.MESSAGE_BOX_INBOX) 0 else 1); put("seen", if (box == Telephony.Mms.MESSAGE_BOX_INBOX) 0 else 1)
            put("m_type", if (box == Telephony.Mms.MESSAGE_BOX_INBOX) 132 else 128); put("v", 18)
            put("ct_t", "application/vnd.wap.multipart.related"); put("m_cls", "personal")
            if (!subject.isNullOrBlank()) { put("sub", subject); put("sub_cs", 106) }
            transactionId?.let { put("tr_id", it) }
            messageId?.let { put("m_id", it) }
            put("text_only", if (parts.none { !it.isText && !it.isSmil }) 1 else 0)
        }
        val uri = ctx.contentResolver.insert(MMS, v) ?: return@runCatching null
        val id = uri.lastPathSegment!!
        parts.forEachIndexed { seq, p ->
            if (p.isSmil) return@forEachIndexed
            val pv = ContentValues().apply {
                put("mid", id); put("seq", seq); put("ct", p.contentType)
                put("name", p.name ?: "part$seq"); put("cl", p.location ?: p.name ?: "part$seq"); put("cid", "<${p.contentId ?: "part$seq"}>")
                if (p.isText) { put("chset", 106); put("text", p.text()) }
            }
            val partUri = ctx.contentResolver.insert(Uri.parse("content://mms/$id/part"), pv)
            if (!p.isText && partUri != null) ctx.contentResolver.openOutputStream(partUri)?.use { it.write(p.data) }
        }
        fun addr(a: String, type: Int) = ctx.contentResolver.insert(
            Uri.parse("content://mms/$id/addr"), ContentValues().apply { put("address", a); put("type", type); put("charset", 106); put("msg_id", id) }
        )
        addr(from ?: "insert-address-token", 137)
        to.forEach { addr(it, 151) }
        cc.forEach { addr(it, 130) }
        uri
    }.getOrNull()

    fun setMmsBox(ctx: Context, uri: Uri, box: Int) {
        runCatching { ctx.contentResolver.update(uri, ContentValues().apply { put("msg_box", box) }, null, null) }
    }
}
