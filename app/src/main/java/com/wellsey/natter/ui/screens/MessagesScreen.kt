package com.wellsey.natter.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.data.Contact
import com.wellsey.natter.data.numberKey
import com.wellsey.natter.sms.Convo
import com.wellsey.natter.sms.MessageStore
import com.wellsey.natter.sms.Msg
import com.wellsey.natter.sms.Sms
import com.wellsey.natter.ui.components.Avatar
import com.wellsey.natter.ui.components.GlassBackground
import com.wellsey.natter.ui.components.Hint
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.ScreenTitle
import com.wellsey.natter.ui.components.SearchField
import com.wellsey.natter.ui.components.SectionHeader
import com.wellsey.natter.ui.components.blockTouches
import com.wellsey.natter.ui.components.glass
import com.wellsey.natter.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which chat to show: an existing conversation, or the people to start one with. */
data class ThreadTarget(val threadId: Long, val addresses: List<String>, val draft: String = "")

private fun nameFor(address: String, byKey: Map<String, Contact>) = byKey[numberKey(address)]?.name ?: Fmt.pretty(address)
private fun title(addresses: List<String>, byKey: Map<String, Contact>) = when (addresses.size) {
    0 -> "New message"
    1 -> nameFor(addresses[0], byKey)
    else -> addresses.joinToString(", ") { nameFor(it, byKey).substringBefore(' ') }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessagesScreen(
    convos: List<Convo>,
    byKey: Map<String, Contact>,
    isSmsDefault: Boolean,
    onMakeSmsDefault: () -> Unit,
    onOpen: (ThreadTarget) -> Unit,
    onNew: () -> Unit,
) {
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Convo?>(null) }
    val shown = remember(convos, query, byKey) {
        if (query.isBlank()) convos else convos.filter { c ->
            title(c.addresses, byKey).contains(query, true) || c.snippet.contains(query, true) || c.addresses.any { it.contains(query) }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            ScreenTitle("Messages", null, Modifier.padding(top = 12.dp))
            if (!isSmsDefault) {
                Column(Modifier.padding(top = 10.dp).fillMaxWidth().glass(fill = Palette.Mint.copy(alpha = 0.12f)).padding(16.dp)) {
                    Text("Make Natter your texting app", color = Palette.Text, fontWeight = FontWeight.SemiBold)
                    Text(
                        "So texts arrive here and you can reply. Your messages stay put, and you can switch back any time. RCS chat features (typing dots, read receipts) only work in Google Messages.",
                        color = Palette.Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        "Set as texting app", color = Color(0xFF0B1A14), fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(50)).background(Palette.Mint).clickable(onClick = onMakeSmsDefault)
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
            if (convos.isNotEmpty()) SearchField(query, { query = it }, "Search messages", Modifier.padding(top = 12.dp))
            if (convos.isEmpty() && Sms.canRead(ctx)) Hint("No messages yet. Tap the pencil to start one.")
            LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 150.dp)) {
                items(shown, key = { it.threadId }) { c ->
                    val first = c.addresses.firstOrNull() ?: ""
                    val contact = if (c.group) null else byKey[numberKey(first)]
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .combinedClickable(onClick = { onOpen(ThreadTarget(c.threadId, c.addresses)) }, onLongClick = { deleting = c })
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(title(c.addresses, byKey), contact?.photoUri, 50.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    title(c.addresses, byKey), color = Palette.Text, fontSize = 16.sp,
                                    fontWeight = if (c.unread) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(Fmt.whenShort(c.date), color = if (c.unread) Palette.Mint else Palette.Faint, fontSize = 12.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    c.snippet, color = if (c.unread) Palette.Text else Palette.Dim, fontSize = 14.sp, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                )
                                if (c.unread) Box(Modifier.padding(start = 8.dp).size(9.dp).clip(CircleShape).background(Palette.Mint))
                            }
                        }
                    }
                }
            }
        }
        if (isSmsDefault) {
            Row(
                Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 96.dp)
                    .clip(RoundedCornerShape(50)).background(Palette.Mint).clickable(onClick = onNew).padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Edit, null, tint = Color(0xFF0B1A14))
                Spacer(Modifier.width(8.dp))
                Text("New", color = Color(0xFF0B1A14), fontWeight = FontWeight.Bold)
            }
        }
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this conversation?") },
            text = { Text("All messages with ${title(c.addresses, byKey)} will be deleted from your phone.") },
            confirmButton = { TextButton(onClick = { MessageStore.deleteThread(ctx, c.threadId); MessageStore.refreshSoon(ctx); deleting = null }) { Text("Delete", color = Palette.Red) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

/** Picking who to text: contacts or a typed number. Several makes a group. */
@Composable
fun NewMessageScreen(contacts: List<Contact>, onStart: (List<String>) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf(listOf<String>()) }
    BackHandler(onBack = onBack)
    val rows = remember(contacts, query) {
        contacts.flatMap { c -> c.numbers.map { n -> c to n } }
            .filter { (c, n) -> query.isBlank() || c.name.contains(query, true) || n.number.filter { it.isDigit() }.contains(query.filter { it.isDigit() }.ifEmpty { "\u0000" }) }
            .take(80)
    }
    val typed = query.filter { it.isDigit() || it == '+' }
    GlassBackground(Modifier.blockTouches()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Palette.Text) }
                Text("New message", color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (picked.isNotEmpty()) {
                    Text(
                        "Next", color = Color(0xFF0B1A14), fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Palette.Mint).clickable { onStart(picked) }.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            if (picked.isNotEmpty()) {
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    picked.take(4).forEach { a ->
                        Row(
                            Modifier.glass(RoundedCornerShape(50)).clickable { picked = picked - a }.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(contacts.firstOrNull { c -> c.numbers.any { numberKey(it.number) == numberKey(a) } }?.name?.substringBefore(' ') ?: a, color = Palette.Text, fontSize = 13.sp)
                            Icon(Icons.Rounded.Close, "Remove", tint = Palette.Dim, modifier = Modifier.padding(start = 4.dp).size(16.dp))
                        }
                    }
                    if (picked.size > 4) Text("+${picked.size - 4}", color = Palette.Dim, modifier = Modifier.padding(top = 6.dp))
                }
            }
            SearchField(query, { query = it }, "Name or number", Modifier.padding(top = 10.dp))
            LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                if (typed.length >= 3) item {
                    Row(Modifier.fillMaxWidth().clickable { picked = (picked + typed).distinct(); query = "" }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(typed, null, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Text ${Fmt.pretty(typed)}", color = Palette.Text, fontWeight = FontWeight.SemiBold)
                    }
                }
                items(rows, key = { (c, n) -> c.lookupKey + n.number }) { (c, n) ->
                    val on = picked.any { numberKey(it) == numberKey(n.number) }
                    Row(
                        Modifier.fillMaxWidth().clickable { picked = if (on) picked.filter { numberKey(it) != numberKey(n.number) } else picked + n.number; query = "" }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(c.name, c.photoUri, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, color = Palette.Text, fontWeight = FontWeight.Medium)
                            Text(listOf(n.label, Fmt.pretty(n.number)).filter { it.isNotBlank() }.joinToString(" · "), color = Palette.Dim, fontSize = 13.sp)
                        }
                        if (on) Box(Modifier.size(22.dp).clip(CircleShape).background(Palette.Mint), contentAlignment = Alignment.Center) {
                            Text("✓", color = Color(0xFF0B1A14), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/** One conversation: bubbles, pictures and a box to reply. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThreadScreen(target: ThreadTarget, byKey: Map<String, Contact>, onBack: () -> Unit, onCall: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val changes by MessageStore.changes.collectAsState()
    var threadId by remember(target) { mutableStateOf(target.threadId) }
    var messages by remember(target) { mutableStateOf<List<Msg>?>(null) }
    var text by rememberSaveable(target) { mutableStateOf(target.draft) }
    var picture by remember(target) { mutableStateOf<Uri?>(null) }
    var menu by remember { mutableStateOf<Msg?>(null) }
    val listState = rememberLazyListState()
    val isDefault = Sms.isDefault(ctx)
    val addresses = target.addresses
    val group = addresses.size > 1
    val single = addresses.firstOrNull()
    val contact = if (!group && single != null) byKey[numberKey(single)] else null
    BackHandler(onBack = onBack)

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) picture = uri }

    LaunchedEffect(target, changes) {
        val loaded = withContext(Dispatchers.IO) {
            if (threadId <= 0 && addresses.isNotEmpty()) threadId = runCatching { MessageStore.threadFor(ctx, addresses) }.getOrDefault(-1)
            if (threadId > 0) MessageStore.messages(ctx, threadId) else emptyList()
        }
        val grew = (messages?.size ?: 0) < loaded.size
        messages = loaded
        if (threadId > 0 && loaded.any { it.incoming }) withContext(Dispatchers.IO) { MessageStore.markRead(ctx, threadId) }
        if (grew && loaded.isNotEmpty()) listState.animateScrollToItem(loaded.size - 1)
    }

    GlassBackground(Modifier.blockTouches()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Palette.Text) }
                Avatar(title(addresses, byKey), contact?.photoUri, 38.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title(addresses, byKey), color = Palette.Text, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!group && contact != null && single != null) Text(Fmt.pretty(single), color = Palette.Dim, fontSize = 12.sp)
                    if (group) Text("${addresses.size} people", color = Palette.Dim, fontSize = 12.sp)
                }
                if (!group && single != null) IconButton(onClick = { onCall(single) }) { Icon(Icons.Rounded.Call, "Call", tint = Palette.Mint) }
            }
            val list = messages.orEmpty()
            LazyColumn(Modifier.weight(1f).padding(horizontal = 14.dp), state = listState, contentPadding = PaddingValues(vertical = 8.dp)) {
                if (messages != null && list.isEmpty()) item { Hint("Say hello.") }
                items(list.size, key = { list[it].key }) { i ->
                    val m = list[i]
                    val prev = list.getOrNull(i - 1)
                    val next = list.getOrNull(i + 1)
                    if (prev == null || Fmt.dayLabel(prev.date) != Fmt.dayLabel(m.date)) SectionHeader(Fmt.dayLabel(m.date), Modifier.fillMaxWidth())
                    val showName = group && m.incoming && (prev == null || prev.address != m.address || !prev.incoming)
                    val lastOfRun = next == null || next.incoming != m.incoming || next.address != m.address || next.date - m.date > 5 * 60_000
                    Bubble(m, if (showName) nameFor(m.address, byKey) else null, lastOfRun, onLong = { menu = m }) {
                        if (m.failed) Sms.retry(ctx, m, threadId)
                    }
                }
            }
            picture?.let { p ->
                Box(Modifier.padding(start = 16.dp, top = 6.dp)) {
                    UriImage(p, Modifier.size(84.dp).clip(RoundedCornerShape(14.dp)))
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable { picture = null },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Close, "Remove picture", tint = Color.White, modifier = Modifier.size(16.dp)) }
                }
            }
            if (!isDefault) {
                Text(
                    "Make Natter your texting app (Messages tab) to reply here.", color = Palette.Dim, fontSize = 13.sp,
                    modifier = Modifier.navigationBarsPadding().padding(16.dp)
                )
            } else Row(
                Modifier.navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                IconButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Icon(Icons.Rounded.AddPhotoAlternate, "Add a picture", tint = Palette.Dim)
                }
                Box(Modifier.weight(1f).glass(RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (text.isEmpty()) Text(if (group) "Message the group" else "Text message", color = Palette.Faint, fontSize = 16.sp)
                    BasicTextField(
                        text, { text = it }, textStyle = TextStyle(color = Palette.Text, fontSize = 16.sp),
                        cursorBrush = SolidColor(Palette.Mint), maxLines = 6, modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(8.dp))
                val ready = text.isNotBlank() || picture != null
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(if (ready) Palette.Mint else Palette.Wash.copy(alpha = 0.12f))
                        .clickable(enabled = ready) {
                            val body = text.trim()
                            val pic = picture
                            text = ""
                            picture = null
                            scope.launch {
                                val to = if (addresses.isNotEmpty()) addresses else withContext(Dispatchers.IO) { MessageStore.recipients(ctx, threadId) }
                                Sms.send(ctx, to, body, pic)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.ArrowUpward, "Send", tint = if (ready) Color(0xFF0B1A14) else Palette.Faint) }
            }
        }
    }

    menu?.let { m ->
        AlertDialog(
            onDismissRequest = { menu = null },
            title = { Text(if (m.failed) "Not sent" else "Message") },
            text = { Text(m.body.ifBlank { "Picture" }, maxLines = 4, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                Row {
                    if (m.failed) TextButton(onClick = { Sms.retry(ctx, m, threadId); menu = null }) { Text("Send again") }
                    if (m.body.isNotBlank()) TextButton(onClick = {
                        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Message", m.body))
                        menu = null
                    }) { Text("Copy") }
                }
            },
            dismissButton = { TextButton(onClick = { MessageStore.deleteMessage(ctx, m); MessageStore.refreshSoon(ctx); menu = null }) { Text("Delete", color = Palette.Red) } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(m: Msg, name: String?, showTime: Boolean, onLong: () -> Unit, onTap: () -> Unit) {
    val mine = !m.incoming
    Column(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        name?.let { Text(it, color = Palette.Dim, fontSize = 12.sp, modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 2.dp)) }
        Column(
            Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(20.dp))
                .background(if (mine) (if (m.failed) Palette.Red.copy(alpha = 0.35f) else Palette.Mint) else Palette.Wash.copy(alpha = 0.12f))
                .combinedClickable(onClick = onTap, onLongClick = onLong)
        ) {
            m.images.forEach { uri -> UriImage(uri, Modifier.widthIn(max = 290.dp).heightIn(max = 340.dp).clip(RoundedCornerShape(20.dp))) }
            if (m.body.isNotBlank()) {
                Text(
                    m.body, color = if (mine && !m.failed) Color(0xFF0B1A14) else Palette.Text, fontSize = 16.sp, lineHeight = 21.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }
        }
        if (showTime || m.failed || m.sending) {
            Text(
                when {
                    m.failed -> "Not sent · tap to try again"
                    m.sending -> "Sending…"
                    else -> Fmt.clock(m.date)
                },
                color = if (m.failed) Palette.Red else Palette.Faint, fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

/** A picture from a message or the photo picker, shrunk to a sensible size. */
@Composable
private fun UriImage(uri: Uri, modifier: Modifier) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                    val s = (900f / maxOf(info.size.width, info.size.height)).coerceAtMost(1f)
                    d.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    val i = img
    if (i != null) Image(i, "Picture", modifier, contentScale = ContentScale.Crop)
    else Box(modifier.size(160.dp).background(Palette.Wash.copy(alpha = 0.1f)))
}
