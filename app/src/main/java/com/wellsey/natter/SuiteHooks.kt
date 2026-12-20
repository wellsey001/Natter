package com.wellsey.natter

import android.content.Context
import android.content.Intent
import android.Manifest
import android.net.Uri
import android.provider.Telephony
import com.wellsey.natter.data.PhoneData
import com.wellsey.natter.sms.MessageNotifier
import com.wellsey.natter.sms.Sms
import com.wellsey.natter.ui.theme.ThemeChoice
import com.wellsey.natter.ui.theme.ThemeStore

/** What this app adds to its link with Knock-Off. Suite.java checks who's asking. */
object SuiteHooks : SuiteBase() {
    override fun searches() = true

    override fun search(ctx: Context, text: String): List<Suite.Hit> {
        val out = ArrayList<Suite.Hit>()
        val contacts = PhoneData.loadContacts(ctx)
        val digits = text.filter { it.isDigit() }
        contacts.filter { c -> c.name.contains(text, ignoreCase = true) || (digits.length >= 4 && c.numbers.any { n -> n.number.filter { it.isDigit() }.contains(digits) }) }.take(8).forEach { c ->
            val number = c.numbers.firstOrNull()?.number ?: return@forEach
            out += Suite.Hit(c.name, number, 0, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).setClass(ctx, MainActivity::class.java))
        }
        if (Sms.canRead(ctx)) {
            val safe = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            ctx.contentResolver.query(
                Telephony.Sms.CONTENT_URI, arrayOf("thread_id", "address", "body", "date"), "body LIKE ? ESCAPE '\\'", arrayOf("%$safe%"), "date DESC",
            )?.use { q ->
                val names = PhoneData.indexByNumber(contacts)
                while (q.moveToNext() && out.size < 20) {
                    val from = q.getString(1).orEmpty()
                    out += Suite.Hit(q.getString(2).orEmpty().take(160), names[com.wellsey.natter.data.numberKey(from)]?.name ?: from, q.getLong(3),
                        Intent(ctx, MainActivity::class.java).putExtra(MessageNotifier.EXTRA_THREAD, q.getLong(0)))
                }
            }
        }
        return out
    }

    override fun look(ctx: Context, mode: Int, accent: Int) {
        // Android switches this app to light or dark, so its own theme needs to follow the system
        if (mode != 0) ThemeStore.set(ThemeChoice.System)
    }
}
