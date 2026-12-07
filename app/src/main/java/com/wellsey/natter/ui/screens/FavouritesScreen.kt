package com.wellsey.natter.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.collectAsState
import com.wellsey.natter.data.SettingsStore
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wellsey.natter.ui.components.Wordmark
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.data.CallEntry
import com.wellsey.natter.data.Contact
import com.wellsey.natter.data.PhoneData
import com.wellsey.natter.ui.components.Avatar
import com.wellsey.natter.ui.components.Hint
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.SectionHeader
import com.wellsey.natter.ui.components.glass
import com.wellsey.natter.util.Fmt

@Composable
fun FavouritesScreen(
    contacts: List<Contact>,
    calls: List<CallEntry>,
    byKey: Map<String, Contact>,
    isDefault: Boolean,
    onMakeDefault: () -> Unit,
    onOpenSettings: () -> Unit,
    onCall: (String) -> Unit,
    onOpen: (DetailTarget) -> Unit,
) {
    val settings by SettingsStore.settings.collectAsState()
    val favourites = remember(contacts) { contacts.filter { it.starred } }
    val stats = remember(calls, byKey) { PhoneData.natters(calls, byKey) }
    val overdue = remember(contacts, stats, settings.showOverdue, settings.overdueWeeks) {
        if (settings.showOverdue) PhoneData.overdue(contacts, stats, settings.overdueWeeks * 7) else emptyList()
    }
    val top = remember(stats, settings.showTopNatters) {
        if (!settings.showTopNatters) emptyList()
        else stats.values.filter { it.talkSeconds > 0 }.sortedByDescending { it.talkSeconds }.take(5)
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 130.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.Top) {
                Wordmark(Modifier.weight(1f))
                IconButton(onClick = onOpenSettings, modifier = Modifier.padding(top = 10.dp)) {
                    Icon(Icons.Rounded.Settings, "Settings", tint = Palette.Dim)
                }
            }
        }

        if (!isDefault) item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .glass(fill = Palette.Mint.copy(alpha = 0.16f))
                    .clickable(onClick = onMakeDefault)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Phone, null, tint = Palette.Mint)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Make Natter your phone app", color = Palette.Text, fontWeight = FontWeight.SemiBold)
                    Text("So calls ring in Natter instead of the stock dialer", color = Palette.Dim, fontSize = 13.sp)
                }
            }
        }

        item { SectionHeader("Favourites") }
        if (favourites.isEmpty()) {
            item { Hint("Tap the star on someone's page to pin them here. Tap a favourite to ring them; hold for their page.") }
        } else {
            items(favourites.chunked(4)) { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    row.forEach { c ->
                        FavouriteTile(
                            c, Modifier.weight(1f),
                            onClick = { c.primaryNumber?.let(onCall) },
                            onLongClick = { onOpen(DetailTarget(c, c.primaryNumber ?: "")) }
                        )
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        if (overdue.isNotEmpty()) {
            item { SectionHeader("Overdue a natter") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(overdue, key = { it.first.id }) { (c, last) ->
                        Column(
                            Modifier
                                .width(144.dp)
                                .glass()
                                .clickable { onOpen(DetailTarget(c, c.primaryNumber ?: "")) }
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Avatar(c.name, c.photoUri, 56.dp)
                            Spacer(Modifier.height(8.dp))
                            Text(c.name.substringBefore(' '), color = Palette.Text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (last == null) "Never called" else Fmt.ago(last).replaceFirstChar { it.uppercase() },
                                color = Palette.Dim, fontSize = 12.sp, maxLines = 1
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                Modifier
                                    .clip(CircleShape)
                                    .background(Palette.Green)
                                    .clickable { c.primaryNumber?.let(onCall) }
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Call, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ring", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        if (top.isNotEmpty()) {
            item { SectionHeader("Top natters this year") }
            items(top.size) { i ->
                val n = top[i]
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .glass()
                        .clickable { onOpen(DetailTarget(n.contact, n.contact.primaryNumber ?: "")) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${i + 1}", color = Palette.Mint, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(26.dp))
                    Avatar(n.contact.name, n.contact.photoUri, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(n.contact.name, color = Palette.Text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${n.calls} ${if (n.calls == 1) "call" else "calls"}", color = Palette.Dim, fontSize = 13.sp)
                    }
                    Text(Fmt.duration(n.talkSeconds), color = Palette.Text, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavouriteTile(c: Contact, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Avatar(c.name, c.photoUri, 64.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            c.name.substringBefore(' '), color = Palette.Text, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
