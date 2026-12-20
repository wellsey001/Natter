package com.wellsey.natter.calls

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.draggable
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.TelecomManager
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.MainActivity
import com.wellsey.natter.data.Caller
import com.wellsey.natter.data.Notes
import com.wellsey.natter.data.PhoneData
import com.wellsey.natter.data.SettingsStore
import com.wellsey.natter.data.Spam
import com.wellsey.natter.ui.components.Avatar
import com.wellsey.natter.ui.components.DialKey
import com.wellsey.natter.ui.components.GlassBackground
import com.wellsey.natter.ui.components.KEYS
import com.wellsey.natter.ui.components.NoteDialog
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.PhotoScrim
import com.wellsey.natter.ui.components.PosterImage
import com.wellsey.natter.ui.components.onPhoto
import com.wellsey.natter.ui.theme.LocalNatter
import androidx.compose.runtime.CompositionLocalProvider
import com.wellsey.natter.ui.components.RoundAction
import com.wellsey.natter.ui.components.glass
import com.wellsey.natter.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val QUICK_REPLIES = listOf(
    "Can't talk now, I'll ring you back",
    "On my way",
    "Can you text me instead?",
)

@Composable
fun InCallScreen(onFinish: () -> Unit, onProximity: (Boolean) -> Unit) {
    val calls by CallManager.state.collectAsState()
    val ended by CallManager.ended.collectAsState()
    val audio by CallManager.audio.collectAsState()
    val primary = CallManager.primary(calls)
    val route = audio?.route ?: CallAudioState.ROUTE_EARPIECE
    val atEar = primary != null && !primary.isRinging &&
        primary.state != Call.STATE_SELECT_PHONE_ACCOUNT && route == CallAudioState.ROUTE_EARPIECE
    LaunchedEffect(atEar) { onProximity(atEar) }

    GlassBackground {
        val endedCall = ended
        val caller by rememberCaller(primary?.number ?: endedCall?.number ?: "")
        val photo = caller?.photoUri
        val ctx = LocalContext.current
        val gifVersion by com.wellsey.natter.data.CallGifs.version.collectAsState()
        // While it rings: the caller's own GIF, or the default one, fills the screen.
        val gif = remember(caller?.lookupKey, gifVersion, primary?.isRinging) {
            if (primary?.isRinging == true) com.wellsey.natter.data.CallGifs.forCaller(ctx, caller?.lookupKey) else null
        }
        if (gif != null) {
            com.wellsey.natter.ui.components.GifView(gif, Modifier.fillMaxSize())
            PhotoScrim(Modifier.fillMaxSize())
        } else if (photo != null) {
            // Callers with a photo get it full screen behind the call, like a contact poster.
            PosterImage(photo, Modifier.fillMaxSize())
            PhotoScrim(Modifier.fillMaxSize())
        }
        val theme = LocalNatter.current
        CompositionLocalProvider(LocalNatter provides if (photo != null || gif != null) theme.onPhoto() else theme) {
            when {
                primary != null -> when {
                    primary.isRinging -> RingingView(primary, caller, calls, echo = gif == null)
                    primary.state == Call.STATE_SELECT_PHONE_ACCOUNT -> PickSimView(primary, caller)
                    else -> ActiveView(primary, caller, calls, audio)
                }
                endedCall != null -> EndedView(endedCall, caller, onFinish)
                else -> LaunchedEffect(Unit) { onFinish() }
            }
        }
    }
}

@Composable
private fun rememberCaller(number: String): State<Caller?> {
    val ctx = LocalContext.current
    return produceState<Caller?>(null, number) {
        value = withContext(Dispatchers.IO) { PhoneData.lookup(ctx, number) }
    }
}

@Composable
private fun CallerHeader(call: CallUi, caller: Caller?, status: String, pulse: Boolean = false) {
    val name = caller?.name ?: call.title
    val sub = when {
        call.number.isBlank() || call.restricted -> ""
        caller != null -> listOf(caller.label, Fmt.pretty(call.number)).filter { it.isNotBlank() }.joinToString(" · ")
        call.name != null -> Fmt.pretty(call.number)
        else -> ""
    }
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(status, color = Palette.Dim, fontSize = 16.sp)
        Spacer(Modifier.height(20.dp))
        val poster = caller?.photoUri != null
        if (!poster) {
            Box(contentAlignment = Alignment.Center) {
                if (pulse) PulseRing(124.dp)
                Avatar(name, caller?.photoUri, 120.dp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            name, color = Palette.Text, fontSize = if (poster) 44.sp else 32.sp, fontWeight = if (poster) FontWeight.Bold else FontWeight.SemiBold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        if (sub.isNotBlank()) Text(sub, color = Palette.Dim, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
        val ctx = LocalContext.current
        val plan by produceState<String?>(null, caller?.name) {
            value = caller?.name?.let { withContext(Dispatchers.IO) { com.wellsey.natter.data.Plans.next(ctx, it) } }
        }
        plan?.let {
            Text(
                it, color = Palette.Text, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp).glass(RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun PulseRing(size: Dp) {
    val t = rememberInfiniteTransition(label = "pulse")
    val p by t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1600, easing = LinearOutSlowInEasing), RepeatMode.Restart), label = "p"
    )
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                scaleX = 1f + p * 0.6f
                scaleY = 1f + p * 0.6f
                alpha = 1f - p
            }
            .border(2.dp, Palette.Mint, CircleShape)
    )
}

@Composable
private fun BigButton(icon: ImageVector, label: String, colour: Color, bounce: Boolean = false, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "bounce")
    val y by t.animateFloat(0f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "y")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .graphicsLayer { translationY = if (bounce) -y * 10f * density else 0f }
                .size(76.dp)
                .clip(CircleShape)
                .background(colour)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = Color.White, modifier = Modifier.size(34.dp))
        }
        if (label.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(label, color = Palette.Dim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RingingView(call: CallUi, caller: Caller?, all: List<CallUi>, echo: Boolean = true) {
    val ctx = LocalContext.current
    val waiting = all.any { it.call != call.call && it.state == Call.STATE_ACTIVE }
    val spam = call.spam
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CallerHeader(call, caller, if (waiting) "Call waiting" else "Incoming call", pulse = spam == null)
        if (spam != null) {
            Row(
                Modifier
                    .padding(top = 18.dp)
                    .fillMaxWidth()
                    .glass(fill = Palette.Amber.copy(alpha = 0.16f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Warning, null, tint = Palette.Amber)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(spam.label, color = Palette.Amber, fontWeight = FontWeight.SemiBold)
                    Text(spam.reason, color = Palette.Dim, fontSize = 13.sp)
                }
            }
        }
        // Echo, flapping and pinging, fills the space between the caller and the buttons (not over a call GIF).
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (echo && spam == null) com.wellsey.natter.ui.components.EchoRinging(150.dp)
        }
        if (caller == null && call.number.isNotBlank() && !call.restricted) {
            Text(
                "Decline and block",
                color = if (spam != null) Palette.Amber else Palette.Dim,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        CallManager.decline(call)
                        val blocked = Spam.mark(ctx, call.number)
                        Dialer.toast(ctx, if (blocked) "Blocked and marked as spam" else "Marked as spam")
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
            Spacer(Modifier.height(10.dp))
        }
        if (waiting) {
            Text("Answering puts your current call on hold", color = Palette.Dim, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
        }
        Text("Or reply with a message", color = Palette.Faint, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QUICK_REPLIES.forEach { msg ->
                Text(
                    msg, color = Palette.Text, fontSize = 14.sp,
                    modifier = Modifier
                        .glass(RoundedCornerShape(50))
                        .clickable { CallManager.declineWithMessage(call, msg) }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                )
            }
        }
        Spacer(Modifier.height(36.dp))
        SwipeToAnswer(onAnswer = { CallManager.answer(call) }, onDecline = { CallManager.decline(call) })
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PickSimView(call: CallUi, caller: Caller?) {
    val ctx = LocalContext.current
    val telecom = remember { ctx.getSystemService(TelecomManager::class.java) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CallerHeader(call, caller, "Which SIM?")
        Spacer(Modifier.weight(1f))
        if (call.accounts.isEmpty()) Text("No SIMs available", color = Palette.Dim)
        call.accounts.forEach { handle ->
            key(handle) {
                val label = remember(handle) {
                    try {
                        telecom.getPhoneAccount(handle)?.label?.toString()
                    } catch (e: Exception) {
                        null
                    } ?: "SIM"
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .glass()
                        .clickable { CallManager.selectAccount(call, handle) }
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.SimCard, null, tint = Palette.Mint)
                    Spacer(Modifier.width(14.dp))
                    Text(label, color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        BigButton(Icons.Rounded.CallEnd, "Cancel", Palette.Red) { CallManager.hangup(call) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ActiveView(call: CallUi, caller: Caller?, all: List<CallUi>, audio: CallAudioState?) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            now = System.currentTimeMillis()
        }
    }
    var showKeypad by remember { mutableStateOf(false) }
    var showNote by remember { mutableStateOf(false) }
    var audioMenu by remember { mutableStateOf(false) }
    val other = all.firstOrNull { it.call != call.call && it.state != Call.STATE_DISCONNECTED }
    val muted = audio?.isMuted == true
    val route = audio?.route ?: CallAudioState.ROUTE_EARPIECE
    val mask = audio?.supportedRouteMask ?: 0
    val hasBluetooth = (mask and CallAudioState.ROUTE_BLUETOOTH) != 0
    val holding = call.state == Call.STATE_HOLDING

    val status = when (call.state) {
        Call.STATE_ACTIVE -> if (call.connectTime > 0) Fmt.clock(now - call.connectTime) else "Connected"
        Call.STATE_HOLDING -> "On hold"
        Call.STATE_DISCONNECTING -> "Ending…"
        Call.STATE_DISCONNECTED -> "Call ended"
        else -> "Calling…"
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showKeypad) {
            Text(caller?.name ?: call.title, color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp))
            Text(status, color = Palette.Dim, fontSize = 15.sp)
        } else {
            CallerHeader(call, caller, status)
            // Echo keeps you company while you chat.
            if (call.state == Call.STATE_ACTIVE && other == null) com.wellsey.natter.ui.components.EchoPoseView(
                com.wellsey.natter.ui.components.EchoPose.Chat, 76.dp, modifier = Modifier.padding(top = 12.dp)
            )
        }

        if (other != null) {
            Row(
                Modifier
                    .padding(top = 20.dp)
                    .fillMaxWidth()
                    .glass()
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(other.title, color = Palette.Text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (other.state == Call.STATE_HOLDING) "On hold" else "Waiting", color = Palette.Dim, fontSize = 13.sp)
                }
                if (other.state == Call.STATE_HOLDING) {
                    TextButton(onClick = { CallManager.swapTo(other) }) {
                        Icon(Icons.Rounded.SwapCalls, null, tint = Palette.Mint)
                        Spacer(Modifier.width(6.dp))
                        Text("Swap", color = Palette.Mint)
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        if (showKeypad) {
            InCallKeypad(call)
            TextButton(onClick = { showKeypad = false }) { Text("Hide keypad", color = Palette.Mint) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundAction(if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, if (muted) "Unmute" else "Mute", active = muted) {
                    CallManager.setMuted(!muted)
                }
                RoundAction(Icons.Rounded.Dialpad, "Keypad") { showKeypad = true }
                Box {
                    val onSpeaker = route == CallAudioState.ROUTE_SPEAKER
                    val onBluetooth = route == CallAudioState.ROUTE_BLUETOOTH
                    RoundAction(
                        if (onBluetooth) Icons.Rounded.Bluetooth else Icons.Rounded.VolumeUp,
                        if (hasBluetooth) "Audio" else "Speaker",
                        active = onSpeaker || onBluetooth
                    ) {
                        if (hasBluetooth) audioMenu = true
                        else CallManager.setRoute(if (onSpeaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
                    }
                    DropdownMenu(expanded = audioMenu, onDismissRequest = { audioMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Phone") },
                            leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, null) },
                            onClick = { CallManager.setRoute(CallAudioState.ROUTE_WIRED_OR_EARPIECE); audioMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Speaker") },
                            leadingIcon = { Icon(Icons.Rounded.VolumeUp, null) },
                            onClick = { CallManager.setRoute(CallAudioState.ROUTE_SPEAKER); audioMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Bluetooth") },
                            leadingIcon = { Icon(Icons.Rounded.Bluetooth, null) },
                            onClick = { CallManager.setRoute(CallAudioState.ROUTE_BLUETOOTH); audioMenu = false }
                        )
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundAction(Icons.Rounded.Pause, if (holding) "Resume" else "Hold", active = holding, enabled = call.canHold) {
                    CallManager.toggleHold(call)
                }
                RoundAction(Icons.Rounded.PersonAdd, "Add call", enabled = other == null) {
                    ctx.startActivity(
                        Intent(Intent.ACTION_DIAL).setClass(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                RoundAction(Icons.Rounded.EditNote, "Note") { showNote = true }
            }
        }
        Spacer(Modifier.height(30.dp))
        BigButton(Icons.Rounded.CallEnd, "", Palette.Red) { CallManager.hangup(call) }
        Spacer(Modifier.height(16.dp))
    }

    if (showNote) {
        NoteDialog(Notes.keyFor(caller?.lookupKey, call.number), caller?.name ?: call.title) { showNote = false }
    }
}

@Composable
private fun InCallKeypad(call: CallUi) {
    var typed by remember { mutableStateOf("") }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(typed, color = Palette.Text, fontSize = 28.sp, maxLines = 1, modifier = Modifier.height(40.dp))
        KEYS.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                row.forEach { (d, letters) ->
                    DialKey(
                        d, letters, size = 68.dp,
                        onPress = { CallManager.startTone(call, d[0]) },
                        onRelease = { CallManager.stopTone(call) },
                        onTap = { typed = (typed + d).takeLast(20) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EndedView(call: CallUi, caller: Caller?, onFinish: () -> Unit) {
    var noteOpen by remember { mutableStateOf(false) }
    val connected = call.connectTime > 0 && call.endedAt > call.connectTime
    val offerNote = connected && SettingsStore.settings.value.noteAfterCalls
    LaunchedEffect(Unit) {
        delay(if (offerNote) 4000 else 1500)
        if (!noteOpen) onFinish()
    }
    val status = when {
        connected -> "Call ended · ${Fmt.clock(call.endedAt - call.connectTime)}"
        !call.disconnectLabel.isNullOrBlank() -> call.disconnectLabel
        else -> "Call ended"
    }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CallerHeader(call, caller, status)
        Spacer(Modifier.weight(1f))
        if (offerNote) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Add a note", color = Palette.OnAccent, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Palette.Mint)
                        .clickable { noteOpen = true }.padding(horizontal = 22.dp, vertical = 12.dp)
                )
                Text(
                    "Done", color = Palette.Text, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.glass(RoundedCornerShape(50))
                        .clickable { onFinish() }.padding(horizontal = 22.dp, vertical = 12.dp)
                )
            }
        }
        Spacer(Modifier.height(48.dp))
    }
    if (noteOpen) {
        NoteDialog(Notes.keyFor(caller?.lookupKey, call.number), caller?.name ?: call.title) {
            noteOpen = false
            onFinish()
        }
    }
}


/**
 * Slide right to answer, left to decline, so a call can't be picked up in your pocket.
 * The handle nudges towards Answer every couple of seconds as a hint.
 */
@Composable
private fun SwipeToAnswer(onAnswer: () -> Unit, onDecline: () -> Unit) {
    val scope = rememberCoroutineScope()
    val offset = remember { androidx.compose.animation.core.Animatable(0f) }
    var max by remember { mutableStateOf(1f) }
    var done by remember { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val handle = 68.dp
    // A gentle nudge to show which way to slide.
    LaunchedEffect(Unit) {
        while (!done) {
            kotlinx.coroutines.delay(1800)
            if (offset.value == 0f && !done) {
                offset.animateTo(max * 0.14f, androidx.compose.animation.core.tween(260))
                offset.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.4f))
            }
        }
    }
    val progress = (offset.value / max).coerceIn(-1f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(handle + 12.dp)
            .clip(RoundedCornerShape(50))
            .background(
                when {
                    progress > 0 -> Palette.Green.copy(alpha = 0.18f + 0.5f * progress)
                    progress < 0 -> Palette.Red.copy(alpha = 0.18f + 0.5f * -progress)
                    else -> Color.White.copy(alpha = 0.14f)
                }
            )
            .onSizeChanged { max = ((it.width - with(density) { (handle + 12.dp).toPx() }) / 2f).coerceAtLeast(1f) }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Answer") { onAnswer(); true },
                    CustomAccessibilityAction("Decline") { onDecline(); true },
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CallEnd, null, tint = Palette.Red, modifier = Modifier.size(26.dp))
            Text("Decline", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
            Spacer(Modifier.weight(1f))
            Text("Answer", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.padding(end = 6.dp))
            Icon(Icons.Rounded.Call, null, tint = Palette.Green, modifier = Modifier.size(26.dp))
        }
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(offset.value.toInt(), 0) }
                .size(handle)
                .clip(CircleShape)
                .background(
                    when {
                        progress > 0.05f -> Palette.Green
                        progress < -0.05f -> Palette.Red
                        else -> Color.White
                    }
                )
                .draggable(
                    orientation = androidx.compose.foundation.gestures.Orientation.Horizontal,
                    state = androidx.compose.foundation.gestures.rememberDraggableState { d ->
                        scope.launch { offset.snapTo((offset.value + d).coerceIn(-max, max)) }
                    },
                    onDragStopped = {
                        when {
                            offset.value > max * 0.6f -> { done = true; offset.animateTo(max); onAnswer() }
                            offset.value < -max * 0.6f -> { done = true; offset.animateTo(-max); onDecline() }
                            else -> offset.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.5f))
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (progress < -0.05f) Icons.Rounded.CallEnd else Icons.Rounded.Call, "Slide right to answer, left to decline",
                tint = if (progress > 0.05f || progress < -0.05f) Color.White else Color(0xFF1A1D29), modifier = Modifier.size(30.dp)
            )
        }
    }
}


/**
 * What an incoming call looks like, without a real call: the caller's GIF (or the default),
 * their name and photo, the ringtone and the slide control. Sliding either way ends the preview.
 */
@Composable
fun CallPreview(name: String, number: String, lookupKey: String?, photoUri: String?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val gifVersion by com.wellsey.natter.data.CallGifs.version.collectAsState()
    val gif = remember(lookupKey, gifVersion) { com.wellsey.natter.data.CallGifs.forCaller(ctx, lookupKey) }
    var ringing by remember { mutableStateOf(true) }
    // Play the phone's ringtone, like a real call (it stays quiet if the phone is on silent).
    androidx.compose.runtime.DisposableEffect(ringing) {
        val tone = if (ringing) runCatching {
            android.media.RingtoneManager.getRingtone(ctx, android.media.RingtoneManager.getActualDefaultRingtoneUri(ctx, android.media.RingtoneManager.TYPE_RINGTONE))
                ?.apply { isLooping = true; play() }
        }.getOrNull() else null
        onDispose { tone?.stop() }
    }
    androidx.activity.compose.BackHandler { onClose() }
    GlassBackground {
        if (gif != null) {
            com.wellsey.natter.ui.components.GifView(gif, Modifier.fillMaxSize())
            PhotoScrim(Modifier.fillMaxSize())
        } else if (photoUri != null) {
            PosterImage(photoUri, Modifier.fillMaxSize())
            PhotoScrim(Modifier.fillMaxSize())
        }
        val theme = LocalNatter.current
        CompositionLocalProvider(LocalNatter provides if (photoUri != null || gif != null) theme.onPhoto() else theme) {
            Column(
                Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Preview · nobody's really calling", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 12.dp, vertical = 6.dp)
                )
                Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Incoming call", color = Palette.Dim, fontSize = 16.sp)
                    Spacer(Modifier.height(20.dp))
                    if (photoUri == null || gif != null) {
                        Box(contentAlignment = Alignment.Center) {
                            PulseRing(124.dp)
                            Avatar(name, photoUri, 120.dp)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(name, color = Palette.Text, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2)
                    if (number.isNotBlank()) Text(Fmt.pretty(number), color = Palette.Dim, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.weight(1f))
                if (gif == null) {
                    Text("No GIF set yet. Pick one in Settings, or on this person's contact page.", color = Palette.Dim, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                }
                Text("Or reply with a message", color = Palette.Faint, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QUICK_REPLIES.forEach { msg ->
                        Text(msg, color = Palette.Text, fontSize = 14.sp, modifier = Modifier.glass(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                }
                Spacer(Modifier.height(36.dp))
                SwipeToAnswer(
                    onAnswer = { ringing = false; Dialer.toast(ctx, "That's how answering feels. Preview over!"); onClose() },
                    onDecline = { ringing = false; onClose() },
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
