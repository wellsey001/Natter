package com.wellsey.natter.data

import android.content.Context
import android.content.SharedPreferences
import android.provider.CallLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** Why a number looks dodgy. Strong = very likely spam; weak = worth a second look. */
data class SpamInfo(val reason: String, val strong: Boolean) {
    val label: String get() = if (strong) "Likely spam" else "Be careful"
}

/** Numbers you've marked as spam, or told Natter are fine. Stored as number keys. */
data class SpamMarks(val spam: Set<String> = emptySet(), val notSpam: Set<String> = emptySet())

/**
 * Spam warnings worked out on the phone from your own call history: no online lookups.
 * People in your contacts, and anyone you've actually spoken to, are never flagged.
 */
object Spam {
    private const val DAY = 86_400_000L
    private var prefs: SharedPreferences? = null
    private val _marks = MutableStateFlow(SpamMarks())
    val marks: StateFlow<SpamMarks> = _marks

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.getSharedPreferences("spam", Context.MODE_PRIVATE)
        prefs = p
        _marks.value = SpamMarks(
            p.getStringSet("spam", emptySet())?.toSet() ?: emptySet(),
            p.getStringSet("not_spam", emptySet())?.toSet() ?: emptySet(),
        )
    }

    private fun save(m: SpamMarks) {
        _marks.value = m
        prefs?.edit()?.putStringSet("spam", m.spam)?.putStringSet("not_spam", m.notSpam)?.apply()
    }

    /** Marks the number as spam and blocks it. Returns whether the block worked. */
    fun mark(ctx: Context, number: String): Boolean {
        val key = numberKey(number)
        if (key.isEmpty()) return false
        val m = _marks.value
        save(SpamMarks(m.spam + key, m.notSpam - key))
        return PhoneData.block(ctx, number)
    }

    fun notSpam(number: String) {
        val key = numberKey(number)
        if (key.isEmpty()) return
        val m = _marks.value
        save(SpamMarks(m.spam - key, m.notSpam + key))
    }

    private val inUk: Boolean get() = Locale.getDefault().country.let { it == "GB" || it.isEmpty() }

    /** UK numbers in their 0-prefixed form, so prefixes are easy to check. */
    private fun national(number: String): String {
        val n = number.filter { it.isDigit() || it == '+' }
        return when {
            n.startsWith("+44") -> "0" + n.drop(3)
            n.startsWith("0044") -> "0" + n.drop(4)
            else -> n
        }
    }

    /** [history] is this number's calls, newest first. */
    fun evaluate(
        number: String,
        history: List<CallEntry>,
        inContacts: Boolean,
        marks: SpamMarks = _marks.value,
        now: Long = System.currentTimeMillis(),
    ): SpamInfo? {
        if (!SettingsStore.settings.value.spamWarnings) return null
        val key = numberKey(number)
        if (number.isBlank() || key.isEmpty() || inContacts || key in marks.notSpam) return null
        if (key in marks.spam) return SpamInfo("You marked this number as spam", true)

        val everTalked = history.any { it.duration > 0 || it.type == CallLog.Calls.OUTGOING_TYPE }
        if (everTalked) return null

        val unanswered = history.count { it.date >= now - 30 * DAY && it.type != CallLog.Calls.OUTGOING_TYPE }
        if (unanswered >= 3) return SpamInfo("Rang $unanswered times this month, never answered", true)

        if (inUk) {
            val n = national(number)
            when {
                n.startsWith("09") -> return SpamInfo("Premium-rate 09 number", false)
                n.startsWith("0871") || n.startsWith("0872") || n.startsWith("0873") ->
                    return SpamInfo("Pricey 087 number", false)
                n.startsWith("070") -> return SpamInfo("070 numbers are often used by scammers", false)
                n.startsWith("+") || n.startsWith("00") -> return SpamInfo("International number you've never rung", false)
            }
        }
        return null
    }

    /** Warnings for every number in the call log, keyed by number key. */
    fun evaluateAll(calls: List<CallEntry>, byKey: Map<String, Contact>, marks: SpamMarks): Map<String, SpamInfo> {
        val out = HashMap<String, SpamInfo>()
        for ((key, list) in calls.groupBy { numberKey(it.number) }) {
            if (key.isEmpty()) continue
            evaluate(list.first().number, list, byKey.containsKey(key), marks)?.let { out[key] = it }
        }
        return out
    }

    /** One-off check for a single number, e.g. an incoming call. Reads contacts and the call log. */
    fun check(ctx: Context, number: String): SpamInfo? {
        if (number.isBlank()) return null
        if (PhoneData.lookup(ctx, number) != null) return null
        val key = numberKey(number)
        val history = PhoneData.loadCalls(ctx, 1500).filter { numberKey(it.number) == key }
        return evaluate(number, history, inContacts = false)
    }
}
