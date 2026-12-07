package com.wellsey.natter.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wellsey.natter.data.CallGifs
import com.wellsey.natter.data.Giphy
import com.wellsey.natter.data.GiphyGif
import com.wellsey.natter.data.SettingsStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Search GIPHY and tap a GIF to make it the call GIF for [key] (the default, or a contact).
 * Shows trending GIFs until you type.
 */
@Composable
fun GiphySearch(key: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by SettingsStore.settings.collectAsState()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<GiphyGif>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var endReached by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf<String?>(null) }
    val grid = rememberLazyGridState()

    suspend fun load(reset: Boolean) {
        if (loading) return
        loading = true
        try {
            val more = Giphy.search(settings.giphyKey, query, if (reset) 0 else results.size)
            results = if (reset) more else (results + more).distinctBy { it.id }
            endReached = more.isEmpty()
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Couldn't reach GIPHY"
        }
        loading = false
    }

    LaunchedEffect(query, settings.giphyKey) {
        if (settings.giphyKey.isBlank()) return@LaunchedEffect
        delay(if (query.isBlank()) 0 else 450) // wait until you stop typing
        results = emptyList()
        endReached = false
        load(reset = true)
    }
    // Load more as you scroll near the bottom.
    val nearEnd by remember { derivedStateOf { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 >= results.size - 9 } }
    LaunchedEffect(nearEnd, results.size) { if (nearEnd && results.isNotEmpty() && !endReached) load(reset = false) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        GlassBackground {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Search GIPHY", color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = Palette.Text) }
                }
                if (settings.giphyKey.isBlank()) {
                    KeySetup()
                    return@Column
                }
                SearchField(query, { query = it }, "Search for a GIF", Modifier.padding(vertical = 10.dp))
                error?.let { Hint(it, Modifier.padding(bottom = 8.dp)) }
                Box(Modifier.weight(1f)) {
                    LazyVerticalGrid(
                        GridCells.Fixed(3), state = grid,
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(results, key = { it.id }) { g ->
                            GiphyTile(g) {
                                if (saving != null) return@GiphyTile
                                saving = g.id
                                scope.launch {
                                    val err = CallGifs.saveFromUrl(ctx, key, g.full)
                                    saving = null
                                    Toast.makeText(ctx, err ?: "GIF set", Toast.LENGTH_SHORT).show()
                                    if (err == null) onClose()
                                }
                            }
                        }
                        if (loading) item(span = { GridItemSpan(3) }) {
                            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.Mint) }
                        }
                        if (!loading && results.isEmpty() && error == null) item(span = { GridItemSpan(3) }) {
                            Text("No GIFs found. Try another word.", color = Palette.Dim, modifier = Modifier.padding(20.dp))
                        }
                    }
                    if (saving != null) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = Palette.Mint)
                                Text("Downloading…", color = Color.White, modifier = Modifier.padding(top = 12.dp))
                            }
                        }
                    }
                }
                // GIPHY asks every app that uses it to show this.
                Text(
                    "Powered by GIPHY", color = Palette.Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun GiphyTile(g: GiphyGif, onClick: () -> Unit) {
    val ctx = LocalContext.current
    var file by remember(g.id) { mutableStateOf<File?>(null) }
    LaunchedEffect(g.id) {
        val f = File(File(ctx.cacheDir, "giphy"), g.id + ".webp")
        if (!f.exists()) runCatching { Giphy.download(g.preview, f, 3L * 1024 * 1024) }
        if (f.exists()) file = f
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio((g.width.toFloat() / g.height.coerceAtLeast(1)).coerceIn(0.6f, 1.8f))
            .clip(RoundedCornerShape(10.dp)).background(Palette.Text.copy(alpha = 0.06f)).clickable(onClick = onClick)
    ) {
        file?.let { GifView(it, Modifier.fillMaxSize()) }
    }
}

/** First time: how to get a free key, and somewhere to paste it. */
@Composable
private fun KeySetup() {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).glass().padding(18.dp)) {
        Text("GIPHY needs a free key", color = Palette.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(
            "1. Make a free account at developers.giphy.com\n2. Tap Create an App, choose API, give it any name\n3. Copy the API key it shows and paste it below",
            color = Palette.Dim, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            "Open developers.giphy.com", color = Palette.Mint, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            modifier = Modifier.padding(top = 10.dp).clickable {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://developers.giphy.com/dashboard/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.padding(vertical = 4.dp)
        )
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().glass(RoundedCornerShape(12.dp)).padding(14.dp)) {
            if (key.isEmpty()) Text("Paste your API key", color = Palette.Faint, fontSize = 15.sp)
            BasicTextField(
                key, { key = it.trim() }, singleLine = true,
                textStyle = TextStyle(color = Palette.Text, fontSize = 15.sp), cursorBrush = SolidColor(Palette.Mint),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Save key", color = Color(0xFF0B1A14), fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (key.length >= 20) Palette.Mint else Palette.Mint.copy(alpha = 0.4f))
                .clickable(enabled = key.length >= 20) { SettingsStore.update { it.copy(giphyKey = key) } }
                .padding(horizontal = 20.dp, vertical = 11.dp)
        )
    }
}
