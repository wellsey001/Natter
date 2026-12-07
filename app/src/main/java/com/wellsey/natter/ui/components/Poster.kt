package com.wellsey.natter.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.ui.theme.LocalNatter
import com.wellsey.natter.ui.theme.NatterColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Colours for text and glass sitting on top of a photo: always light-on-dark. */
fun NatterColors.onPhoto(): NatterColors = copy(
    isLight = false,
    text = Color.White,
    dim = Color(0xD9FFFFFF),
    faint = Color(0x99FFFFFF),
    wash = Color.White,
    card = Color(0x29FFFFFF),
    edgeTop = Color(0x4DFFFFFF),
    edgeBottom = Color(0x14FFFFFF),
)

/** A photo filling its space, loaded off the main thread. Shows nothing until it's ready. */
@Composable
fun PosterImage(uri: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val photo by produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { Photos.load(ctx, uri) }
    }
    photo?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
}

/** Lets a child ignore its parent's side padding, so it can run edge to edge. */
fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = (horizontal * 2).roundToPx()
    val width = constraints.maxWidth + extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-horizontal.roundToPx(), 0) }
}

/** iOS-style contact poster: a big photo with the name over it, fading into the page. */
@Composable
fun PosterHeader(
    photo: String,
    name: String,
    subtitle: String,
    sidePadding: Dp,
    topBar: @Composable () -> Unit,
    below: @Composable () -> Unit = {},
) {
    val bg = LocalNatter.current.bg
    Box(Modifier.bleed(sidePadding).height(460.dp)) {
        PosterImage(photo, Modifier.matchParentSize())
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.40f),
                    0.25f to Color.Transparent,
                    0.55f to Color.Black.copy(alpha = 0.10f),
                    0.86f to Color.Black.copy(alpha = 0.62f),
                    1f to bg,
                )
            )
        )
        CompositionLocalProvider(LocalNatter provides LocalNatter.current.onPhoto()) {
            Box(Modifier.statusBarsPadding().padding(horizontal = sidePadding)) { topBar() }
            Column(
                Modifier.align(Alignment.BottomStart).padding(start = sidePadding + 4.dp, end = sidePadding, bottom = 56.dp)
            ) {
                Text(name, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold, lineHeight = 42.sp)
                if (subtitle.isNotBlank()) Text(subtitle, color = Palette.Dim, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                below()
            }
        }
    }
}

/** Darkens a full-screen photo so white text reads well on it. */
@Composable
fun PhotoScrim(modifier: Modifier = Modifier) {
    Box(
        modifier.background(
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = 0.50f), Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.72f))
            )
        )
    )
}
