package com.wellsey.natter.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.BlockedNumberContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import java.time.Instant
import java.time.ZoneId

/** Reads and writes the phone's own contacts, call log and blocked numbers. */
object PhoneData {
    private const val DAY = 86_400_000L

    fun has(ctx: Context, permission: String) =
        ctx.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private class Builder(val id: Long, val lookup: String, val name: String, val photo: String?, val starred: Boolean, val photoFull: String?) {
        val numbers = mutableListOf<PhoneNumber>()
    }

    /** Everyone with at least one phone number, A to Z. */
    fun loadContacts(ctx: Context): List<Contact> {
        if (!has(ctx, Manifest.permission.READ_CONTACTS)) return emptyList()
        val byId = LinkedHashMap<Long, Builder>()
        val projection = arrayOf(
            Phone.CONTACT_ID, Phone.LOOKUP_KEY, Phone.DISPLAY_NAME_PRIMARY, Phone.PHOTO_THUMBNAIL_URI,
            Phone.STARRED, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.IS_SUPER_PRIMARY, Phone.PHOTO_URI,
        )
        try {
            ctx.contentResolver.query(
                Phone.CONTENT_URI, projection, null, null,
                "${Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val number = c.getString(5)
                    if (number.isNullOrBlank()) continue
                    val id = c.getLong(0)
                    val b = byId.getOrPut(id) {
                        Builder(id, c.getString(1) ?: "", c.getString(2) ?: number, c.getString(3), c.getInt(4) == 1, c.getString(9))
                    }
                    val label = Phone.getTypeLabel(ctx.resources, c.getInt(6), c.getString(7)).toString()
                    val pn = PhoneNumber(number, label)
                    if (b.numbers.none { it.key == pn.key }) {
                        if (c.getInt(8) == 1) b.numbers.add(0, pn) else b.numbers.add(pn)
                    }
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return byId.values.map { Contact(it.id, it.lookup, it.name, it.photo, it.starred, it.numbers.toList(), it.photoFull) }
    }

    /** Newest first. */
    fun loadCalls(ctx: Context, limit: Int = 3000): List<CallEntry> {
        if (!has(ctx, Manifest.permission.READ_CALL_LOG)) return emptyList()
        val out = ArrayList<CallEntry>()
        val projection = arrayOf(
            CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION,
        )
        try {
            ctx.contentResolver.query(CallLog.Calls.CONTENT_URI, projection, null, null, "${CallLog.Calls.DATE} DESC")
                ?.use { c ->
                    while (c.moveToNext() && out.size < limit) {
                        out.add(CallEntry(c.getLong(0), c.getString(1) ?: "", c.getString(2), c.getInt(3), c.getLong(4), c.getLong(5)))
                    }
                }
        } catch (_: Exception) {
        }
        return out
    }

    fun indexByNumber(contacts: List<Contact>): Map<String, Contact> {
        val out = HashMap<String, Contact>()
        for (c in contacts) for (n in c.numbers) {
            if (n.key.isNotEmpty() && n.key !in out) out[n.key] = c
        }
        return out
    }

    fun isMissed(type: Int) = type == CallLog.Calls.MISSED_TYPE

    private fun sameDay(a: Long, b: Long): Boolean {
        val z = ZoneId.systemDefault()
        return Instant.ofEpochMilli(a).atZone(z).toLocalDate() == Instant.ofEpochMilli(b).atZone(z).toLocalDate()
    }

    fun group(calls: List<CallEntry>): List<RecentGroup> {
        val out = ArrayList<RecentGroup>()
        var current = ArrayList<CallEntry>()
        for (e in calls) {
            val last = current.lastOrNull()
            if (last != null && (numberKey(last.number) != numberKey(e.number) ||
                    isMissed(last.type) != isMissed(e.type) || !sameDay(last.date, e.date))
            ) {
                out.add(RecentGroup(current[0].number, current))
                current = ArrayList()
            }
            current.add(e)
        }
        if (current.isNotEmpty()) out.add(RecentGroup(current[0].number, current))
        return out
    }

    /** Calls that connected in the past year, per contact. */
    fun natters(calls: List<CallEntry>, byKey: Map<String, Contact>, now: Long = System.currentTimeMillis()): Map<Long, Natter> {
        val since = now - 365 * DAY
        val acc = HashMap<Long, Natter>()
        for (e in calls) {
            if (e.duration <= 0) continue
            val c = byKey[numberKey(e.number)] ?: continue
            val prev = acc[c.id] ?: Natter(c, 0, 0, null)
            val inYear = e.date >= since
            acc[c.id] = prev.copy(
                calls = prev.calls + (if (inYear) 1 else 0),
                talkSeconds = prev.talkSeconds + (if (inYear) e.duration else 0L),
                lastCall = maxOf(prev.lastCall ?: 0L, e.date),
            )
        }
        return acc
    }

    /** Favourites and regulars you haven't spoken to for [days] or more, longest first. */
    fun overdue(
        contacts: List<Contact>,
        stats: Map<Long, Natter>,
        days: Int = 14,
        now: Long = System.currentTimeMillis(),
    ): List<Pair<Contact, Long?>> =
        contacts
            .filter { it.starred || (stats[it.id]?.calls ?: 0) >= 4 }
            .map { it to stats[it.id]?.lastCall }
            .filter { (_, last) -> last == null || now - last >= days * DAY }
            .sortedBy { it.second ?: 0L }
            .take(8)

    fun setStarred(ctx: Context, contactId: Long, starred: Boolean): Boolean = try {
        val v = ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0) }
        ctx.contentResolver.update(
            ContactsContract.Contacts.CONTENT_URI, v,
            "${ContactsContract.Contacts._ID}=?", arrayOf(contactId.toString())
        ) > 0
    } catch (e: Exception) {
        false
    }

    // Blocking only works while Natter is the default phone app.
    fun isBlocked(ctx: Context, number: String): Boolean = try {
        number.isNotBlank() && BlockedNumberContract.isBlocked(ctx, number)
    } catch (e: Exception) {
        false
    }

    fun block(ctx: Context, number: String): Boolean = try {
        val v = ContentValues().apply { put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) }
        ctx.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, v) != null
    } catch (e: Exception) {
        false
    }

    fun unblock(ctx: Context, number: String): Boolean = try {
        BlockedNumberContract.unblock(ctx, number) > 0
    } catch (e: Exception) {
        false
    }

    fun lookup(ctx: Context, number: String): Caller? {
        if (number.isBlank() || !has(ctx, Manifest.permission.READ_CONTACTS)) return null
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val projection = arrayOf(
            PhoneLookup._ID, PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_URI,
            PhoneLookup.LOOKUP_KEY, PhoneLookup.TYPE, PhoneLookup.LABEL,
        )
        return try {
            ctx.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                if (!c.moveToFirst()) null
                else Caller(
                    contactId = c.getLong(0),
                    name = c.getString(1) ?: number,
                    photoUri = c.getString(2),
                    lookupKey = c.getString(3) ?: "",
                    label = Phone.getTypeLabel(ctx.resources, c.getInt(4), c.getString(5)).toString(),
                )
            }
        } catch (e: Exception) {
            null
        }
    }
}
