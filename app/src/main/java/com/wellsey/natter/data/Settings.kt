package com.wellsey.natter.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class NatterSettings(
    val showOverdue: Boolean = true,
    val overdueWeeks: Int = 2,
    val showTopNatters: Boolean = true,
    val spamWarnings: Boolean = true,
    val noteAfterCalls: Boolean = true,
    val keypadVibration: Boolean = true,
    val countWhatsApp: Boolean = false,
    /** Incoming calls take over the whole screen, even when you're using the phone. */
    val fullScreenCalls: Boolean = true,
    /** Your own GIPHY API key, for searching GIFs. */
    val giphyKey: String = "",
)

/** Natter's own settings, saved on the phone. */
object SettingsStore {
    private var prefs: SharedPreferences? = null
    private val _settings = MutableStateFlow(NatterSettings())
    val settings: StateFlow<NatterSettings> = _settings

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        val d = NatterSettings()
        _settings.value = NatterSettings(
            showOverdue = p.getBoolean("show_overdue", d.showOverdue),
            overdueWeeks = p.getInt("overdue_weeks", d.overdueWeeks),
            showTopNatters = p.getBoolean("show_top_natters", d.showTopNatters),
            spamWarnings = p.getBoolean("spam_warnings", d.spamWarnings),
            noteAfterCalls = p.getBoolean("note_after_calls", d.noteAfterCalls),
            keypadVibration = p.getBoolean("keypad_vibration", d.keypadVibration),
            countWhatsApp = p.getBoolean("count_whatsapp", d.countWhatsApp),
            fullScreenCalls = p.getBoolean("full_screen_calls", d.fullScreenCalls),
            giphyKey = p.getString("giphy_key", "") ?: "",
        )
    }

    fun update(change: (NatterSettings) -> NatterSettings) {
        val s = change(_settings.value)
        _settings.value = s
        prefs?.edit()
            ?.putBoolean("show_overdue", s.showOverdue)
            ?.putInt("overdue_weeks", s.overdueWeeks)
            ?.putBoolean("show_top_natters", s.showTopNatters)
            ?.putBoolean("spam_warnings", s.spamWarnings)
            ?.putBoolean("note_after_calls", s.noteAfterCalls)
            ?.putBoolean("keypad_vibration", s.keypadVibration)
            ?.putBoolean("count_whatsapp", s.countWhatsApp)
            ?.putBoolean("full_screen_calls", s.fullScreenCalls)
            ?.putString("giphy_key", s.giphyKey)
            ?.apply()
    }
}
