package com.wellsey.natter.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A WhatsApp call Natter timed from WhatsApp's ongoing-call notification. */
data class AppCall(val name: String, val start: Long, val seconds: Long, val video: Boolean)

/**
 * WhatsApp calls, kept on the phone only. WhatsApp doesn't share its call history,
 * so these are only the calls Natter saw happen while "Count WhatsApp calls" was on.
 */
object WhatsAppCalls {
    /** Call-log types Natter uses for WhatsApp calls (Android's own types stop at 7). */
    const val VOICE_TYPE = 1001
    const val VIDEO_TYPE = 1002

    private const val MAX = 3000
    private var prefs: SharedPreferences? = null
    private val _calls = MutableStateFlow<List<AppCall>>(emptyList())
    val calls: StateFlow<List<AppCall>> = _calls

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.getSharedPreferences("whatsapp_calls", Context.MODE_PRIVATE)
        prefs = p
        _calls.value = (p.getString("log", "") ?: "").lineSequence().mapNotNull { line ->
            val parts = line.split('\t', limit = 4)
            if (parts.size < 4) null
            else AppCall(parts[3], parts[0].toLongOrNull() ?: return@mapNotNull null, parts[1].toLongOrNull() ?: 0, parts[2] == "1")
        }.toList()
    }

    @Synchronized
    fun add(ctx: Context, call: AppCall) {
        init(ctx)
        val list = (_calls.value + call).takeLast(MAX)
        _calls.value = list
        prefs?.edit()?.putString(
            "log",
            list.joinToString("\n") { "${it.start}\t${it.seconds}\t${if (it.video) 1 else 0}\t${it.name.replace('\n', ' ')}" }
        )?.apply()
    }

    fun hasAccess(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun isWhatsApp(type: Int) = type == VOICE_TYPE || type == VIDEO_TYPE

    /**
     * Phone calls plus WhatsApp calls with people in your contacts (matched by name, the way
     * WhatsApp shows them), newest first. WhatsApp calls take the contact's main number.
     */
    fun merge(phone: List<CallEntry>, contacts: List<Contact>, wa: List<AppCall>): List<CallEntry> {
        if (wa.isEmpty()) return phone
        val byName = HashMap<String, Contact>()
        for (c in contacts) byName.putIfAbsent(c.name.trim().lowercase(), c)
        val mapped = wa.mapNotNull { a ->
            val c = byName[a.name.trim().lowercase()] ?: return@mapNotNull null
            val number = c.primaryNumber ?: return@mapNotNull null
            CallEntry(-a.start, number, a.name, if (a.video) VIDEO_TYPE else VOICE_TYPE, a.start, a.seconds)
        }
        return (phone + mapped).sortedByDescending { it.date }
    }
}
