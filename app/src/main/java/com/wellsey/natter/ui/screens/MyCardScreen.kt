package com.wellsey.natter.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.calls.Dialer
import com.wellsey.natter.data.MyCard
import com.wellsey.natter.data.MyCardStore
import com.wellsey.natter.ui.components.Palette
import com.wellsey.natter.ui.components.PhotoScrim
import com.wellsey.natter.ui.components.PosterImage
import com.wellsey.natter.ui.components.QrCode
import com.wellsey.natter.ui.components.blockTouches
import com.wellsey.natter.ui.components.glass
import com.wellsey.natter.ui.components.onPhoto
import com.wellsey.natter.ui.theme.LocalNatter
import com.wellsey.natter.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Name styles for the poster: label, font and weight. */
val NAME_STYLES = listOf(
    Triple("Bold", FontFamily.SansSerif, FontWeight.Black),
    Triple("Classic", FontFamily.Serif, FontWeight.Bold),
    Triple("Script", FontFamily.Cursive, FontWeight.Normal),
    Triple("Mono", FontFamily.Monospace, FontWeight.Bold),
)

val NAME_COLOURS = listOf(
    Color.White, Color(0xFF34D399), Color(0xFFFDE68A), Color(0xFFF9A8D4), Color(0xFF7DD3FC), Color(0xFF0B1020),
)

@Composable
fun MyCardScreen(startWithQr: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val card by MyCardStore.card.collectAsState()
    var editing by remember { mutableStateOf(card.name.isBlank()) }
    var showQr by remember { mutableStateOf(startWithQr && card.name.isNotBlank()) }
    val theme = LocalNatter.current
    val photo = card.photo

    Box(Modifier.fillMaxSize().background(theme.bg).blockTouches()) {
        if (photo != null) {
            PosterImage(photo, Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(theme.wordmark)))
        }
        PhotoScrim(Modifier.fillMaxSize())

        CompositionLocalProvider(LocalNatter provides theme.onPhoto()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Back", tint = Color.White) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { editing = true }) {
                        Icon(Icons.Rounded.Edit, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(20.dp))
                val (_, family, weight) = NAME_STYLES[card.nameStyle.coerceIn(0, NAME_STYLES.size - 1)]
                Text(
                    card.name.ifBlank { "Your name" },
                    color = NAME_COLOURS[card.nameColour.coerceIn(0, NAME_COLOURS.size - 1)],
                    fontFamily = family,
                    fontWeight = weight,
                    fontSize = 56.sp,
                    lineHeight = 58.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                if (card.tagline.isNotBlank()) {
                    Text(card.tagline, color = Palette.Dim, fontSize = 18.sp, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
                }
                Spacer(Modifier.weight(1f))

                if (card.phone.isNotBlank() || card.email.isNotBlank()) {
                    Column(Modifier.fillMaxWidth().glass().padding(vertical = 6.dp)) {
                        if (card.phone.isNotBlank()) DetailLine(Icons.Rounded.Phone, Fmt.pretty(card.phone))
                        if (card.email.isNotBlank()) DetailLine(Icons.Rounded.Email, card.email)
                    }
                    Spacer(Modifier.height(14.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    Pill(Icons.Rounded.QrCode2, "Show QR code", filled = true, modifier = Modifier.weight(1f)) {
                        if (card.name.isBlank()) editing = true else showQr = true
                    }
                    Pill(Icons.Rounded.Share, "Share card", filled = false, modifier = Modifier.weight(1f)) {
                        if (card.name.isBlank()) {
                            editing = true
                        } else {
                            scope.launch {
                                val intent = withContext(Dispatchers.IO) { MyCardStore.shareIntent(ctx) }
                                try {
                                    ctx.startActivity(intent)
                                } catch (e: Exception) {
                                    Dialer.toast(ctx, "Couldn't share your card")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showQr) QrOverlay(card) { showQr = false }
    }

    if (editing) EditCardDialog(card) { editing = false }
}

@Composable
private fun DetailLine(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Palette.Dim, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, color = Color.White, fontSize = 17.sp)
    }
}

@Composable
private fun Pill(icon: ImageVector, label: String, filled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val m = if (filled) {
        modifier.clip(RoundedCornerShape(50)).background(Color.White)
    } else {
        modifier.glass(RoundedCornerShape(50))
    }
    Row(
        m.clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val c = if (filled) Color(0xFF0B1020) else Color.White
        Icon(icon, null, tint = c, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = c, fontWeight = FontWeight.SemiBold)
    }
}

/** Full-brightness QR code that any phone camera can scan to save your details. */
@Composable
private fun QrOverlay(card: MyCard, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        val window = (ctx as? Activity)?.window
        val before = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window?.attributes = window?.attributes?.apply { screenBrightness = 1f }
        onDispose { window?.attributes = window?.attributes?.apply { screenBrightness = before } }
    }
    val text = remember(card) { MyCardStore.vcard(card) }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)).clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .padding(28.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color.White)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            QrCode(text, Modifier.size(260.dp))
            Spacer(Modifier.height(16.dp))
            Text(card.name, color = Color(0xFF0B1020), fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(
                "Scan with a phone camera to save my details",
                color = Color(0xFF5B6478), fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun EditCardDialog(card: MyCard, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(card) }
    val live by MyCardStore.card.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { MyCardStore.setPhoto(ctx, uri) }
                if (!ok) Dialer.toast(ctx, "Couldn't use that photo")
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDone,
        confirmButton = {
            TextButton(onClick = {
                MyCardStore.save(draft.copy(photo = MyCardStore.card.value.photo))
                onDone()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
        title = { Text("My card") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(draft.name, { draft = draft.copy(name = it) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    draft.tagline, { draft = draft.copy(tagline = it) }, label = { Text("Tagline") },
                    placeholder = { Text("Pharmacist · Leeds") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    draft.phone, { draft = draft.copy(phone = it) }, label = { Text("Phone") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    draft.email, { draft = draft.copy(email = it) }, label = { Text("Email") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth()
                )

                Text("Poster photo", color = Palette.Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text(if (live.photo == null) "Choose photo" else "Change photo")
                    }
                    if (live.photo != null) TextButton(onClick = { MyCardStore.removePhoto(ctx) }) { Text("Remove") }
                }

                Text("Name style", color = Palette.Dim, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NAME_STYLES.forEachIndexed { i, (label, family, weight) ->
                        val on = draft.nameStyle == i
                        Text(
                            label,
                            fontFamily = family, fontWeight = weight, fontSize = 13.sp,
                            color = if (on) Palette.OnAccent else Palette.Text,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (on) Palette.Mint else Palette.Wash.copy(alpha = 0.08f))
                                .clickable { draft = draft.copy(nameStyle = i) }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }

                Text("Name colour", color = Palette.Dim, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NAME_COLOURS.forEachIndexed { i, c ->
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(if (draft.nameColour == i) 3.dp else 1.dp, if (draft.nameColour == i) Palette.Mint else Palette.Wash.copy(alpha = 0.2f), CircleShape)
                                .clickable { draft = draft.copy(nameColour = i) }
                        )
                    }
                }
            }
        }
    )
}
