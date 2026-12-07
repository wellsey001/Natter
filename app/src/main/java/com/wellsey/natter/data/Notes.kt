package com.wellsey.natter.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Call notes, kept on the phone only. Saved per contact, or per number for people not in contacts. */
object Notes {
    private var prefs: SharedPreferences? = null
    private val _all = MutableStateFlow<Map<String, String>>(emptyMap())
    val all: StateFlow<Map<String, String>> = _all

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.getSharedPreferences("notes", Context.MODE_PRIVATE)
        prefs = p
        _all.value = p.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    }

    fun keyFor(lookupKey: String?, number: String): String =
        if (!lookupKey.isNullOrEmpty()) "c:$lookupKey" else "n:${numberKey(number)}"

    fun get(key: String): String = _all.value[key] ?: ""

    fun set(key: String, text: String) {
        val p = prefs ?: return
        if (text.isBlank()) {
            p.edit().remove(key).apply()
            _all.value = _all.value - key
        } else {
            p.edit().putString(key, text).apply()
            _all.value = _all.value + (key to text)
        }
    }
}
