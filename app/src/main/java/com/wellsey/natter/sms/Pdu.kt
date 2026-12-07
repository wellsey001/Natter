package com.wellsey.natter.sms

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Just enough of the MMS wire format (WAP-209 / WSP encoding) to read the "you've got a picture
 * message" notice, read a downloaded picture message, and write one to send.
 */
object Pdu {
    // Header fields (0x80 | code)
    private const val BCC = 0x81
    private const val CC = 0x82
    private const val CONTENT_LOCATION = 0x83
    private const val CONTENT_TYPE = 0x84
    private const val DATE = 0x85
    private const val FROM = 0x89
    private const val MESSAGE_ID = 0x8B
    private const val MESSAGE_TYPE = 0x8C
    private const val MMS_VERSION = 0x8D
    private const val MESSAGE_SIZE = 0x8E
    private const val SUBJECT = 0x96
    private const val TO = 0x97
    private const val TRANSACTION_ID = 0x98

    const val TYPE_SEND_REQ = 0x80
    const val TYPE_NOTIFICATION_IND = 0x82
    const val TYPE_NOTIFYRESP_IND = 0x83
    const val TYPE_RETRIEVE_CONF = 0x84

    class Part(val contentType: String, val name: String?, val charset: Int, val data: ByteArray, val contentId: String?, val location: String?) {
        val isText get() = contentType.startsWith("text/plain")
        val isSmil get() = contentType == "application/smil"
        fun text(): String = String(data, charsetOf(charset))
    }

    class Message(
        val type: Int,
        val transactionId: String?,
        val messageId: String?,
        val contentLocation: String?,
        val from: String?,
        val to: List<String>,
        val cc: List<String>,
        val subject: String?,
        val date: Long?,
        val size: Long?,
        val contentType: String?,
        val parts: List<Part>,
    )

    // ---------- reading ----------

    private class Reader(val b: ByteArray) {
        var i = 0
        val more get() = i < b.size
        fun peek() = b[i].toInt() and 0xFF
        fun byte() = b[i++].toInt() and 0xFF
        fun uintvar(): Long {
            var v = 0L
            while (true) {
                val c = byte()
                v = (v shl 7) or (c and 0x7F).toLong()
                if (c and 0x80 == 0) return v
            }
        }
        fun valueLength(): Int {
            val c = byte()
            return if (c < 31) c else if (c == 31) uintvar().toInt() else throw IllegalStateException("bad length")
        }
        fun text(): String {
            if (peek() == 0x7F) i++
            val start = i
            while (i < b.size && b[i].toInt() != 0) i++
            val s = String(b, start, i - start, Charsets.UTF_8)
            if (i < b.size) i++
            return s
        }
        fun longInt(): Long {
            val n = byte()
            var v = 0L
            repeat(n) { v = (v shl 8) or byte().toLong() }
            return v
        }
        fun integer(): Long = if (peek() >= 0x80) (byte() and 0x7F).toLong() else longInt()
        /** encoded-string-value: plain text, or a length + charset + text. */
        fun encodedString(): String {
            val c = peek()
            if (c >= 32) return text()
            if (c == 0) { i++; return "" }
            val len = valueLength()
            val stop = (i + len).coerceAtMost(b.size)
            val cs = integer().toInt()
            var q = i
            if (q < stop && (b[q].toInt() and 0xFF) == 0x7F) q++
            var e = q
            while (e < stop && b[e].toInt() != 0) e++
            val s = String(b, q, (e - q).coerceAtLeast(0), charsetOf(cs))
            i = stop
            return s
        }
        /** Skips any header value we don't care about, using WSP's general rules. */
        fun skipValue() {
            val c = peek()
            when {
                c < 31 -> { val n = valueLength(); i += n }
                c == 31 -> { i++; val n = uintvar().toInt(); i += n }
                c < 128 -> text()
                else -> i++
            }
        }
    }

    fun charsetOf(mib: Int): Charset = runCatching {
        when (mib) {
            0, 106 -> Charsets.UTF_8
            3 -> Charsets.US_ASCII
            4 -> Charsets.ISO_8859_1
            1000, 1015 -> Charsets.UTF_16BE
            1013 -> Charsets.UTF_16BE
            1014 -> Charsets.UTF_16LE
            113 -> Charset.forName("GBK")
            17 -> Charset.forName("Shift_JIS")
            else -> Charsets.UTF_8
        }
    }.getOrDefault(Charsets.UTF_8)

    private val WELL_KNOWN_TYPES = mapOf(
        0x00 to "*/*", 0x01 to "text/*", 0x02 to "text/html", 0x03 to "text/plain", 0x08 to "text/x-vcard",
        0x0A to "text/vnd.wap.wml", 0x1C to "image/*", 0x1D to "image/gif", 0x1E to "image/jpeg", 0x1F to "image/tiff",
        0x20 to "image/png", 0x21 to "image/vnd.wap.wbmp", 0x22 to "application/vnd.wap.multipart.*",
        0x23 to "application/vnd.wap.multipart.mixed", 0x26 to "application/vnd.wap.multipart.alternative",
        0x33 to "application/vnd.wap.multipart.related", 0x3E to "application/vnd.wap.mms-message",
    )

    private class ContentType(val type: String, val charset: Int, val name: String?)

    private fun Reader.contentType(): ContentType {
        val c = peek()
        if (c >= 0x80) return ContentType(WELL_KNOWN_TYPES[byte() and 0x7F] ?: "application/octet-stream", 106, null)
        if (c >= 32) return ContentType(text().lowercase(), 106, null)
        val len = valueLength()
        val end = i + len
        val type = if (peek() >= 0x80) WELL_KNOWN_TYPES[byte() and 0x7F] ?: "application/octet-stream"
        else if (peek() >= 32) text().lowercase() else { integer(); "application/octet-stream" }
        var charset = 106
        var name: String? = null
        while (i < end) {
            val p = peek()
            if (p >= 0x80) {
                when (byte() and 0x7F) {
                    0x01 -> charset = if (peek() >= 0x80) byte() and 0x7F else integer().toInt()
                    0x05, 0x17, 0x18 -> name = text()
                    else -> skipValue()
                }
            } else if (p >= 32) {
                val key = text().lowercase()
                if (key == "name" || key == "filename") name = text() else skipValue()
            } else skipValue()
        }
        i = end
        return ContentType(type, charset, name)
    }

    fun parse(bytes: ByteArray): Message {
        val r = Reader(bytes)
        var type = 0
        var tid: String? = null
        var mid: String? = null
        var loc: String? = null
        var from: String? = null
        val to = mutableListOf<String>()
        val cc = mutableListOf<String>()
        var subject: String? = null
        var date: Long? = null
        var size: Long? = null
        var ctype: String? = null
        var parts = emptyList<Part>()
        while (r.more) {
            val field = r.byte()
            if (field < 0x80) {
                // An application header: name and value as text.
                r.i--; r.text(); r.text(); continue
            }
            when (field) {
                MESSAGE_TYPE -> type = r.byte()
                TRANSACTION_ID -> tid = r.text()
                MESSAGE_ID -> mid = r.text()
                CONTENT_LOCATION -> loc = r.text()
                MMS_VERSION -> r.byte()
                DATE -> date = r.longInt()
                MESSAGE_SIZE -> size = r.integer()
                SUBJECT -> subject = r.encodedString()
                TO -> to += clean(r.encodedString())
                CC -> cc += clean(r.encodedString())
                BCC -> r.encodedString()
                FROM -> {
                    val len = r.valueLength()
                    val end = r.i + len
                    if (r.peek() == 0x80) {
                        r.i++
                        from = clean(r.encodedString())
                    }
                    r.i = end
                }
                CONTENT_TYPE -> {
                    ctype = r.contentType().type
                    // The body (the parts) follows the content type.
                    parts = runCatching { readParts(r) }.getOrDefault(emptyList())
                    break
                }
                else -> r.skipValue()
            }
        }
        return Message(type, tid, mid, loc, from, to, cc, subject, date, size, ctype, parts)
    }

    private fun readParts(r: Reader): List<Part> {
        if (!r.more) return emptyList()
        val n = r.uintvar().toInt()
        val out = mutableListOf<Part>()
        repeat(n) {
            val hLen = r.uintvar().toInt()
            val dLen = r.uintvar().toInt()
            val hEnd = r.i + hLen
            val ct = r.contentType()
            var cid: String? = null
            var location: String? = null
            while (r.i < hEnd) {
                val f = r.peek()
                if (f >= 0x80) {
                    when (r.byte()) {
                        0xC0 -> cid = r.text().trim('"', '<', '>')
                        0x8E -> location = r.text()
                        else -> r.skipValue()
                    }
                } else { r.text(); r.text() }
            }
            r.i = hEnd
            val data = bytesCopy(r.b, r.i, dLen)
            r.i += dLen
            out += Part(ct.type, ct.name ?: location, ct.charset, data, cid, location)
        }
        return out
    }

    private fun bytesCopy(b: ByteArray, from: Int, len: Int) = b.copyOfRange(from, (from + len).coerceAtMost(b.size))

    /** Addresses come as "+447700900123/TYPE=PLMN". */
    fun clean(a: String): String = a.substringBefore("/TYPE=").trim()

    // ---------- writing ----------

    private fun ByteArrayOutputStream.uintvar(v: Long) {
        val tmp = mutableListOf<Int>()
        var x = v
        tmp += (x and 0x7F).toInt()
        x = x shr 7
        while (x > 0) { tmp += ((x and 0x7F) or 0x80).toInt(); x = x shr 7 }
        tmp.reversed().forEach { write(it) }
    }
    private fun ByteArrayOutputStream.text(s: String) { write(s.toByteArray(Charsets.UTF_8)); write(0) }
    private fun ByteArrayOutputStream.valueLength(n: Int) { if (n < 31) write(n) else { write(31); uintvar(n.toLong()) } }

    class Outgoing(val contentType: String, val name: String, val data: ByteArray)

    /** Builds an M-Send.req for [to] with [parts] (text and pictures). */
    fun sendRequest(to: List<String>, parts: List<Outgoing>, subject: String? = null): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(MESSAGE_TYPE); o.write(TYPE_SEND_REQ)
        o.write(TRANSACTION_ID); o.text("T" + java.lang.Long.toHexString(System.currentTimeMillis()))
        o.write(MMS_VERSION); o.write(0x92) // 1.2
        o.write(FROM); o.write(0x01); o.write(0x81) // filled in by the network
        to.forEach { o.write(TO); o.text("$it/TYPE=PLMN") }
        if (!subject.isNullOrBlank()) { o.write(SUBJECT); o.text(subject) }
        o.write(CONTENT_TYPE); o.write(0xA3) // multipart/mixed
        o.uintvar(parts.size.toLong())
        parts.forEachIndexed { idx, p ->
            val h = ByteArrayOutputStream()
            if (p.contentType == "text/plain") {
                // Content-type text/plain; charset=utf-8
                h.valueLength(3); h.write(0x83); h.write(0x81); h.write(0xEA)
            } else {
                val ct = ByteArrayOutputStream()
                ct.text(p.contentType)
                ct.write(0x85); ct.text(p.name)
                h.valueLength(ct.size()); h.write(ct.toByteArray())
            }
            h.write(0xC0); h.write(0x22); h.text("<part$idx>")
            h.write(0x8E); h.text(p.name)
            val hb = h.toByteArray()
            o.uintvar(hb.size.toLong())
            o.uintvar(p.data.size.toLong())
            o.write(hb)
            o.write(p.data)
        }
        return o.toByteArray()
    }
}
