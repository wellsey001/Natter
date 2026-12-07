package com.wellsey.natter.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.data.CallGifs
import kotlinx.coroutines.launch

/** Pick, preview and remove the GIF that plays when someone rings. */
@Composable
fun GifPickerRow(key: String, title: String, emptyText: String, setText: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by CallGifs.version.collectAsState()
    val file = remember(key, version) { CallGifs.file(ctx, key) }
    var saving by remember { mutableStateOf(false) }
    var giphy by remember { mutableStateOf(false) }
    if (giphy) GiphySearch(key) { giphy = false }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        saving = true
        scope.launch {
            val err = CallGifs.save(ctx, key, uri)
            saving = false
            Toast.makeText(ctx, err ?: "GIF set", Toast.LENGTH_SHORT).show()
        }
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(width = 58.dp, height = 84.dp).clip(RoundedCornerShape(12.dp)).background(Palette.Text.copy(alpha = 0.08f))
                .clickable { pick.launch(arrayOf("image/gif", "image/webp")) },
            contentAlignment = Alignment.Center
        ) {
            if (file != null) GifView(file, Modifier.size(width = 58.dp, height = 84.dp))
            else Icon(Icons.Rounded.Gif, null, tint = Palette.Faint, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.Text, fontWeight = FontWeight.SemiBold)
            Text(if (saving) "Saving…" else if (file != null) setText else emptyText, color = Palette.Dim, fontSize = 13.sp)
            Row(Modifier.padding(top = 8.dp)) {
                Text(
                    "From phone", color = Palette.Mint, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { pick.launch(arrayOf("image/gif", "image/webp")) }.padding(vertical = 4.dp, horizontal = 2.dp)
                )
                Spacer(Modifier.width(18.dp))
                Text(
                    "Search GIPHY", color = Palette.Mint, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { giphy = true }.padding(vertical = 4.dp, horizontal = 2.dp)
                )
                if (file != null) {
                    Spacer(Modifier.width(18.dp))
                    Text(
                        "Remove", color = Palette.Dim, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { CallGifs.remove(ctx, key) }.padding(vertical = 4.dp, horizontal = 2.dp)
                    )
                }
            }
        }
    }
}
