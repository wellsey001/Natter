package com.wellsey.natter.data

/** Keypad search: typing 5-3-5 finds "Jen", and digits also match inside numbers. */
object T9 {
    private val letters: Map<Char, Char> = buildMap {
        val groups = listOf("abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz")
        groups.forEachIndexed { i, g -> g.forEach { put(it, '2' + i) } }
    }

    fun digits(s: String): String = buildString {
        for (ch in s.lowercase()) {
            if (ch.isDigit()) append(ch) else letters[ch]?.let { append(it) }
        }
    }

    fun match(contacts: List<Contact>, typed: String): List<Pair<Contact, PhoneNumber>> {
        val q = typed.filter { it.isDigit() }
        if (q.isEmpty()) return emptyList()
        return contacts.mapNotNull { c ->
            val words = c.name.split(' ', '-', '.').filter { it.isNotBlank() }.map { digits(it) }
            val nameHit = words.any { it.startsWith(q) } || digits(c.name.replace(" ", "")).startsWith(q)
            val numberHit = c.numbers.firstOrNull { it.number.filter(Char::isDigit).contains(q) }
            when {
                nameHit -> c to c.numbers.first()
                numberHit != null -> c to numberHit
                else -> null
            }
        }
    }
}
