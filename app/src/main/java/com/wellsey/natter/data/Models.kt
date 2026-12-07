package com.wellsey.natter.data

/** The last 9 digits of a number, so "+44 7700 900123" and "07700 900123" count as the same. */
fun numberKey(number: String): String {
    val digits = number.filter { it.isDigit() }
    return if (digits.length > 9) digits.takeLast(9) else digits
}

data class PhoneNumber(val number: String, val label: String) {
    val key: String = numberKey(number)
}

data class Contact(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photoUri: String?,
    val starred: Boolean,
    val numbers: List<PhoneNumber>,
    /** Full-size photo, for posters. */
    val photoFull: String? = null,
) {
    val primaryNumber: String? get() = numbers.firstOrNull()?.number
}

data class CallEntry(
    val id: Long,
    val number: String,
    val cachedName: String?,
    val type: Int,
    val date: Long,
    val duration: Long,
)

/** Back-to-back calls with the same number on the same day, shown as one row in Recents. */
data class RecentGroup(val number: String, val entries: List<CallEntry>) {
    val latest: CallEntry get() = entries.first()
    val key: String get() = numberKey(number)
}

/** How much you've talked to someone over the past year. */
data class Natter(val contact: Contact, val calls: Int, val talkSeconds: Long, val lastCall: Long?)

/** Who's on the other end of a live call, looked up from their number. */
data class Caller(val contactId: Long, val name: String, val photoUri: String?, val lookupKey: String, val label: String)
