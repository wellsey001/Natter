package com.wellsey.natter.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.collectAsState
import com.wellsey.natter.data.MyCardStore
import com.wellsey.natter.ui.components.glass
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.calls.Dialer
import com.wellsey.natter.data.Contact
import com.wellsey.natter.ui.components.Avatar
import com.wellsey.natter.ui.components.Hint
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.ScreenTitle
import com.wellsey.natter.ui.components.SearchField
import kotlinx.coroutines.launch

private sealed interface ContactRow {
    data class Header(val letter: Char) : ContactRow
    data class Item(val contact: Contact) : ContactRow
}

private fun letterOf(name: String): Char {
    val c = name.trim().firstOrNull()?.uppercaseChar() ?: '#'
    return if (c.isLetter()) c else '#'
}

@Composable
fun ContactsScreen(contacts: List<Contact>, onOpen: (DetailTarget) -> Unit, onOpenMyCard: (showQr: Boolean) -> Unit) {
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(contacts, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) contacts
        else {
            val digits = q.filter { it.isDigit() }
            contacts.filter { c ->
                c.name.lowercase().contains(q) ||
                    (digits.length >= 3 && c.numbers.any { it.number.filter(Char::isDigit).contains(digits) })
            }
        }
    }
    val (rows, index) = remember(filtered) {
        val out = ArrayList<ContactRow>()
        val idx = LinkedHashMap<Char, Int>()
        for (c in filtered) {
            val l = letterOf(c.name)
            if (l !in idx) {
                idx[l] = out.size
                out.add(ContactRow.Header(l))
            }
            out.add(ContactRow.Item(c))
        }
        out to idx
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle("Contacts", "${contacts.size} people", Modifier.weight(1f))
            IconButton(onClick = { Dialer.addContact(ctx, null) }) {
                Icon(Icons.Rounded.PersonAdd, "Add contact", tint = Palette.Text)
            }
        }
        MyCardRow(onOpenMyCard)
        Spacer(Modifier.height(10.dp))
        SearchField(query, { query = it }, "Search names or numbers")
        if (contacts.isEmpty()) Hint("No contacts with phone numbers yet.", Modifier.padding(top = 12.dp))
        Box(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(end = 18.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 130.dp)
            ) {
                items(rows.size) { i ->
                    when (val r = rows[i]) {
                        is ContactRow.Header -> Text(
                            r.letter.toString(), color = Palette.Mint, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp)
                        )
                        is ContactRow.Item -> ContactItem(r.contact) {
                            onOpen(DetailTarget(r.contact, r.contact.primaryNumber ?: ""))
                        }
                    }
                }
            }
            if (query.isBlank() && index.size > 1) {
                LetterRail(index.keys.toList(), Modifier.align(Alignment.CenterEnd)) { letter ->
                    index[letter]?.let { scope.launch { listState.scrollToItem(it) } }
                }
            }
        }
    }
}

@Composable
private fun MyCardRow(onOpen: (showQr: Boolean) -> Unit) {
    val card by MyCardStore.card.collectAsState()
    Row(
        Modifier.fillMaxWidth().glass().clickable { onOpen(false) }.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(card.name.ifBlank { "Me" }, card.photo, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(card.name.ifBlank { "Set up my card" }, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(if (card.name.isBlank()) "A poster and QR code for sharing your details" else "My card", color = Palette.Dim, fontSize = 13.sp)
        }
        IconButton(onClick = { onOpen(true) }) { Icon(Icons.Rounded.QrCode2, "Show my QR code", tint = Palette.Mint) }
    }
}

@Composable
private fun ContactItem(c: Contact, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(c.name, c.photoUri, 42.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            c.name, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        if (c.starred) Icon(Icons.Rounded.Star, "Favourite", tint = Palette.Mint, modifier = Modifier.size(16.dp))
    }
}

/** A–Z strip down the right edge: tap or slide to jump. */
@Composable
private fun LetterRail(letters: List<Char>, modifier: Modifier, onLetter: (Char) -> Unit) {
    var height by remember { mutableIntStateOf(1) }
    fun pick(y: Float) {
        val i = (y / height * letters.size).toInt().coerceIn(0, letters.size - 1)
        onLetter(letters[i])
    }
    Column(
        modifier
            .onSizeChanged { height = it.height.coerceAtLeast(1) }
            .pointerInput(letters) { detectTapGestures { pick(it.y) } }
            .pointerInput(letters) { detectVerticalDragGestures { change, _ -> pick(change.position.y) } },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        letters.forEach {
            Text(
                it.toString(), fontSize = 11.sp, color = Palette.Mint, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}
