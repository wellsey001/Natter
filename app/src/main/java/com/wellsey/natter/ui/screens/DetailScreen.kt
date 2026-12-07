package com.wellsey.natter.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import com.wellsey.natter.data.SettingsStore
import com.wellsey.natter.data.Spam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.calls.Dialer
import com.wellsey.natter.data.CallEntry
import com.wellsey.natter.data.Contact
import com.wellsey.natter.data.Notes
import com.wellsey.natter.data.PhoneData
import com.wellsey.natter.data.numberKey
import com.wellsey.natter.ui.PhoneViewModel
import com.wellsey.natter.ui.components.Avatar
import com.wellsey.natter.ui.components.PosterHeader
import com.wellsey.natter.ui.components.GlassBackground
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.RoundAction
import com.wellsey.natter.ui.components.SectionHeader
import com.wellsey.natter.ui.components.blockTouches
import com.wellsey.natter.ui.components.glass
import com.wellsey.natter.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DetailScreen(
    target: DetailTarget,
    contacts: List<Contact>,
    calls: List<CallEntry>,
    byKey: Map<String, Contact>,
    vm: PhoneViewModel,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit = {},
) {
    val ctx = LocalContext.current
    val contact = remember(target, contacts, byKey) {
        target.contact?.let { t -> contacts.firstOrNull { it.id == t.id } } ?: byKey[numberKey(target.number)]
    }
    val number = contact?.primaryNumber ?: target.number
    val name = contact?.name ?: if (target.number.isBlank()) "Private number" else Fmt.pretty(target.number)
    val keys = remember(contact, target) {
        ((contact?.numbers?.map { it.key } ?: emptyList()) + numberKey(target.number)).filter { it.isNotEmpty() }.toSet()
    }
    val history = remember(calls, keys) { calls.filter { numberKey(it.number) in keys } }
    val connected = remember(history) { history.filter { it.duration > 0 } }
    val talk = remember(connected) { connected.sumOf { it.duration } }
    val noteKey = Notes.keyFor(contact?.lookupKey, number)
    var noteText by remember(noteKey) { mutableStateOf(Notes.get(noteKey)) }
    var blocked by remember(number) { mutableStateOf(false) }
    LaunchedEffect(number) { blocked = withContext(Dispatchers.IO) { PhoneData.isBlocked(ctx, number) } }
    var menu by remember { mutableStateOf(false) }
    val poster = contact?.photoFull
    val marks by Spam.marks.collectAsState()
    val settings by SettingsStore.settings.collectAsState()
    val spam = remember(contact, number, history, marks, settings.spamWarnings) {
        if (contact != null) null else Spam.evaluate(number, history, inContacts = false, marks = marks)
    }
    val markedSpam = numberKey(number) in marks.spam

    GlassBackground(Modifier.blockTouches()) {
        LazyColumn(
            Modifier.fillMaxSize().then(if (poster == null) Modifier.statusBarsPadding() else Modifier),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 48.dp)
        ) {
            item {
                val topBar: @Composable () -> Unit = {
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Palette.Text) }
                        Spacer(Modifier.weight(1f))
                        if (contact != null) {
                            IconButton(onClick = { vm.setStarred(contact, !contact.starred) }) {
                                Icon(
                                    if (contact.starred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    if (contact.starred) "Remove from favourites" else "Add to favourites",
                                    tint = if (contact.starred) Palette.Mint else Palette.Text
                                )
                            }
                        }
                        if (number.isNotBlank()) {
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More", tint = Palette.Text) }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (blocked) "Unblock number" else "Block number") },
                                        leadingIcon = { Icon(Icons.Rounded.Block, null) },
                                        onClick = {
                                            menu = false
                                            val ok = if (blocked) PhoneData.unblock(ctx, number) else PhoneData.block(ctx, number)
                                            if (ok) blocked = !blocked
                                            else Dialer.toast(ctx, "Blocking only works when Natter is your phone app")
                                        }
                                    )
                                    if (contact == null) {
                                        DropdownMenuItem(
                                            text = { Text(if (markedSpam) "Not spam" else "Mark as spam") },
                                            leadingIcon = { Icon(Icons.Rounded.Warning, null) },
                                            onClick = {
                                                menu = false
                                                if (markedSpam) {
                                                    Spam.notSpam(number)
                                                } else {
                                                    if (Spam.mark(ctx, number)) blocked = true
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                val stats = if (connected.isEmpty()) "No natters yet"
                else "${connected.size} ${if (connected.size == 1) "call" else "calls"} · ${Fmt.duration(talk)} · last ${Fmt.ago(connected.first().date)}"
                if (poster != null) {
                    PosterHeader(poster, name, stats, sidePadding = 20.dp, topBar = topBar) {
                        if (blocked) Text("Blocked", color = Palette.Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                    }
                } else {
                    Column {
                        topBar()
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Avatar(name, contact?.photoUri, 112.dp)
                            Spacer(Modifier.height(14.dp))
                            Text(name, color = Palette.Text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            Text(stats, color = Palette.Dim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                            if (blocked) Text("Blocked", color = Palette.Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }

            if (spam != null) item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                        .glass(fill = Palette.Amber.copy(alpha = 0.14f))
                        .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Warning, null, tint = Palette.Amber)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(spam.label, color = Palette.Amber, fontWeight = FontWeight.SemiBold)
                        Text(spam.reason, color = Palette.Dim, fontSize = 13.sp)
                    }
                    TextButton(onClick = { Spam.notSpam(number) }) { Text("Not spam", color = Palette.Text) }
                }
            }

            if (number.isNotBlank()) item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 22.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RoundAction(Icons.Rounded.Call, "Call", size = 60.dp) { onCall(number) }
                    RoundAction(Icons.Rounded.Sms, "Message", size = 60.dp) { onMessage(number) }
                    if (contact != null) RoundAction(Icons.Rounded.Edit, "Edit", size = 60.dp) { Dialer.editContact(ctx, contact) }
                    else RoundAction(Icons.Rounded.PersonAdd, "Save", size = 60.dp) { Dialer.addContact(ctx, number) }
                }
            }

            if (contact != null && contact.numbers.isNotEmpty()) {
                item { SectionHeader("Numbers") }
                items(contact.numbers) { n ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .glass()
                            .clickable { onCall(n.number) }
                            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(n.label, color = Palette.Dim, fontSize = 13.sp)
                            Text(Fmt.pretty(n.number), color = Palette.Text, fontSize = 17.sp)
                        }
                        IconButton(onClick = { onMessage(n.number) }) {
                            Icon(Icons.Rounded.Sms, "Message", tint = Palette.Dim)
                        }
                    }
                }
            }

            contact?.let { c ->
                item { SectionHeader("When they ring") }
                item {
                    Box(Modifier.fillMaxWidth().glass()) {
                        com.wellsey.natter.ui.components.GifPickerRow(
                            c.lookupKey, "Their call GIF",
                            "Uses your default GIF. Pick one just for ${c.name.substringBefore(' ')}.",
                            "Plays full screen when ${c.name.substringBefore(' ')} rings."
                        )
                    }
                    Text(
                        "Preview their call", color = Palette.Mint, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        modifier = Modifier.padding(top = 10.dp, start = 4.dp).clickable {
                            com.wellsey.natter.calls.CallPreviewActivity.start(ctx, c.name, c.numbers.firstOrNull()?.number ?: "", c.lookupKey, c.photoUri)
                        }.padding(vertical = 6.dp)
                    )
                }
            }

            item { SectionHeader("Notes") }
            item {
                Box(Modifier.fillMaxWidth().glass().padding(16.dp)) {
                    if (noteText.isEmpty()) {
                        Text(
                            "Birthdays, what you talked about, things to ask next time…",
                            color = Palette.Faint, fontSize = 15.sp
                        )
                    }
                    BasicTextField(
                        value = noteText,
                        onValueChange = {
                            noteText = it
                            Notes.set(noteKey, it)
                        },
                        textStyle = TextStyle(color = Palette.Text, fontSize = 15.sp, lineHeight = 21.sp),
                        cursorBrush = SolidColor(Palette.Mint),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                    )
                }
            }

            if (history.isNotEmpty()) {
                item { SectionHeader("History") }
                items(history.take(60), key = { it.id }) { e ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            callTypeIcon(e.type), null,
                            tint = if (PhoneData.isMissed(e.type)) Palette.Red else Palette.Faint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Fmt.whenFull(e.date), color = Palette.Text, fontSize = 15.sp)
                            Text(callTypeLabel(e.type), color = Palette.Faint, fontSize = 13.sp)
                        }
                        if (e.duration > 0) Text(Fmt.duration(e.duration), color = Palette.Dim, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}
