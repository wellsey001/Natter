package com.wellsey.natter.ui.screens

import kotlinx.coroutines.withContext
import android.provider.CallLog
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Videocam
import com.wellsey.natter.data.WhatsAppCalls
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.wellsey.natter.calls.MissedCalls
import com.wellsey.natter.data.SettingsStore
import com.wellsey.natter.data.Spam
import com.wellsey.natter.data.SpamInfo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.data.CallEntry
import com.wellsey.natter.data.Contact
import com.wellsey.natter.data.PhoneData
import com.wellsey.natter.data.RecentGroup
import com.wellsey.natter.ui.components.Avatar
import com.wellsey.natter.ui.components.Hint
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.ScreenTitle
import com.wellsey.natter.ui.components.SectionHeader
import com.wellsey.natter.ui.components.glass
import com.wellsey.natter.util.Fmt

private sealed interface RecentRow {
    data class Header(val label: String) : RecentRow
    data class Item(val group: RecentGroup) : RecentRow
}

fun callTypeIcon(type: Int): ImageVector = when (type) {
    CallLog.Calls.OUTGOING_TYPE -> Icons.Rounded.CallMade
    CallLog.Calls.MISSED_TYPE -> Icons.Rounded.CallMissed
    CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE -> Icons.Rounded.Block
    CallLog.Calls.VOICEMAIL_TYPE -> Icons.Rounded.Voicemail
    WhatsAppCalls.VOICE_TYPE -> Icons.Rounded.Forum
    WhatsAppCalls.VIDEO_TYPE -> Icons.Rounded.Videocam
    else -> Icons.Rounded.CallReceived
}

fun callTypeLabel(type: Int): String = when (type) {
    CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
    CallLog.Calls.MISSED_TYPE -> "Missed"
    CallLog.Calls.REJECTED_TYPE -> "Declined"
    CallLog.Calls.BLOCKED_TYPE -> "Blocked"
    CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail"
    WhatsAppCalls.VOICE_TYPE -> "WhatsApp call"
    WhatsAppCalls.VIDEO_TYPE -> "WhatsApp video call"
    else -> "Incoming"
}

@Composable
fun RecentsScreen(
    calls: List<CallEntry>,
    byKey: Map<String, Contact>,
    onCall: (String) -> Unit,
    onOpen: (DetailTarget) -> Unit,
) {
    val ctx = LocalContext.current
    var missedOnly by rememberSaveable { mutableStateOf(false) }
    // Looking at Recents counts as seeing your missed calls.
    LaunchedEffect(calls) { MissedCalls.clear(ctx) }
    val marks by Spam.marks.collectAsState()
    val settings by SettingsStore.settings.collectAsState()
    val spamByKey = remember(calls, byKey, marks, settings.spamWarnings) { Spam.evaluateAll(calls, byKey, marks) }
    val rows = remember(calls, missedOnly) {
        val src = if (missedOnly) calls.filter { PhoneData.isMissed(it.type) } else calls
        val out = ArrayList<RecentRow>()
        var lastLabel: String? = null
        for (g in PhoneData.group(src)) {
            val label = Fmt.dayLabel(g.latest.date)
            if (label != lastLabel) {
                out.add(RecentRow.Header(label))
                lastLabel = label
            }
            out.add(RecentRow.Item(g))
        }
        out
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle("Recents", null, Modifier.weight(1f))
            Row(Modifier.glass(RoundedCornerShape(50)).padding(4.dp)) {
                FilterChip("All", !missedOnly) { missedOnly = false }
                FilterChip("Missed", missedOnly) { missedOnly = true }
            }
        }
        // Echo's notes: Do not disturb, and missed calls you haven't looked at yet.
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var missedNew by remember { mutableStateOf(0) }
        var dnd by remember { mutableStateOf(false) }
        LaunchedEffect(rows.size) {
            missedNew = withContext(kotlinx.coroutines.Dispatchers.IO) { com.wellsey.natter.calls.MissedCalls.unseenCount(ctx) }
            dnd = (ctx.getSystemService(android.app.NotificationManager::class.java)?.currentInterruptionFilter ?: 1) > android.app.NotificationManager.INTERRUPTION_FILTER_ALL
        }
        if (dnd) com.wellsey.natter.ui.components.EchoBanner(
            com.wellsey.natter.ui.components.EchoPose.Asleep, "Do not disturb is on", "Calls are being silenced. Echo's having a nap.",
            modifier = Modifier.padding(top = 12.dp)
        )
        if (missedNew > 0 && !missedOnly) com.wellsey.natter.ui.components.EchoBanner(
            com.wellsey.natter.ui.components.EchoPose.Missed, if (missedNew == 1) "You missed a call" else "You missed $missedNew calls",
            "Tap to see who rang", missedNew, Modifier.padding(top = 12.dp)
        ) { missedOnly = true }
        if (rows.isEmpty()) com.wellsey.natter.ui.components.EchoEmpty(if (missedOnly) "No missed calls. Nice one." else "No calls yet.")
        LazyColumn(contentPadding = PaddingValues(bottom = 130.dp)) {
            items(rows.size) { i ->
                when (val r = rows[i]) {
                    is RecentRow.Header -> SectionHeader(r.label)
                    is RecentRow.Item -> RecentItem(r.group, byKey[r.group.key], spamByKey[r.group.key], onCall, onOpen)
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, on: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Palette.Wash.copy(alpha = 0.18f) else Color.Transparent, label = "chip")
    Text(
        label,
        color = if (on) Palette.Text else Palette.Dim,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
private fun RecentItem(
    g: RecentGroup,
    contact: Contact?,
    spam: SpamInfo?,
    onCall: (String) -> Unit,
    onOpen: (DetailTarget) -> Unit,
) {
    val e = g.latest
    val missed = PhoneData.isMissed(e.type)
    val name = when {
        e.number.isBlank() -> "Private number"
        contact != null -> contact.name
        !e.cachedName.isNullOrBlank() -> e.cachedName
        else -> Fmt.pretty(e.number)
    }
    val label = contact?.numbers?.firstOrNull { it.key == g.key }?.label ?: callTypeLabel(e.type)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = e.number.isNotBlank()) { onCall(e.number) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(name, contact?.photoUri, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name + if (g.entries.size > 1) "  (${g.entries.size})" else "",
                color = if (missed) Palette.Red else Palette.Text,
                fontSize = 16.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    callTypeIcon(e.type), null,
                    tint = if (missed) Palette.Red.copy(alpha = 0.8f) else Palette.Faint,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                if (spam != null) {
                    Icon(Icons.Rounded.Warning, null, tint = Palette.Amber, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(spam.label, color = Palette.Amber, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                } else {
                    Text(label, color = Palette.Faint, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
        Text(Fmt.whenShort(e.date), color = Palette.Faint, fontSize = 13.sp)
        IconButton(onClick = { onOpen(DetailTarget(contact, e.number)) }) {
            Icon(Icons.Rounded.Info, "Details", tint = Palette.Dim)
        }
    }
}
