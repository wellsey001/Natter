package com.wellsey.natter.ui.screens

import android.provider.CallLog
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.calls.Dialer
import com.wellsey.natter.data.CallEntry
import com.wellsey.natter.data.Contact
import com.wellsey.natter.data.SettingsStore
import com.wellsey.natter.data.T9
import com.wellsey.natter.data.numberKey
import com.wellsey.natter.ui.components.Avatar
import com.wellsey.natter.ui.components.DialKey
import com.wellsey.natter.ui.components.KEYS
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.glass
import com.wellsey.natter.ui.components.rememberDtmf
import com.wellsey.natter.util.Fmt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeypadScreen(
    text: String,
    onText: (String) -> Unit,
    contacts: List<Contact>,
    calls: List<CallEntry>,
    onCall: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val tones = rememberDtmf()
    val matches = remember(text, contacts) { T9.match(contacts, text).take(3) }
    val lastDialled = remember(calls) { calls.firstOrNull { it.type == CallLog.Calls.OUTGOING_TYPE && it.number.isNotBlank() }?.number }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
            matches.forEach { (c, n) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .glass()
                        .clickable { onCall(n.number) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(c.name, c.photoUri, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Palette.Text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${n.label} · ${Fmt.pretty(n.number)}", color = Palette.Dim, fontSize = 13.sp, maxLines = 1)
                    }
                    Icon(Icons.Rounded.Call, "Call", tint = Palette.Green, modifier = Modifier.size(20.dp))
                }
            }
        }

        Text(
            if (text.isEmpty()) " " else Fmt.pretty(text),
            color = Palette.Text,
            fontSize = if (text.length > 13) 28.sp else 36.sp,
            fontWeight = FontWeight.Light,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp)
        )
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
            if (text.length >= 3 && matches.none { it.second.key == numberKey(text) }) {
                Text(
                    "Add to contacts", color = Palette.Mint, fontSize = 14.sp,
                    modifier = Modifier.clickable { Dialer.addContact(ctx, text) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        KEYS.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                row.forEach { (d, letters) ->
                    val long: (() -> Unit)? = when (d) {
                        "0" -> ({ onText(text + "+") })
                        "1" -> ({ Dialer.voicemail(ctx) })
                        else -> null
                    }
                    DialKey(
                        d, letters,
                        onPress = {
                            tones.start(d[0])
                            if (SettingsStore.settings.value.keypadVibration) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onRelease = { tones.stop() },
                        onTap = { onText(text + d) },
                        onLongPress = long,
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 10.dp)
        ) {
            Spacer(Modifier.size(76.dp))
            Box(
                Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(Palette.Green)
                    .clickable {
                        // Like most phones: tapping call with nothing typed brings back the last number you rang.
                        if (text.isNotBlank()) onCall(text) else lastDialled?.let(onText)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Call, "Call", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                if (text.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Backspace, "Delete", tint = Palette.Dim,
                        modifier = Modifier
                            .clip(CircleShape)
                            .combinedClickable(onClick = { onText(text.dropLast(1)) }, onLongClick = { onText("") })
                            .padding(12.dp)
                            .size(26.dp)
                    )
                }
            }
        }
    }
}
