package com.wellsey.natter.ui.components

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Plays a GIF (or animated WebP) on a loop, filling the space. Still images work too. */
@Composable
fun GifView(file: File, modifier: Modifier = Modifier, fit: ImageView.ScaleType = ImageView.ScaleType.CENTER_CROP) {
    var drawable by remember(file.path, file.lastModified()) { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(file.path, file.lastModified()) {
        drawable = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) }.getOrNull()
        }
    }
    DisposableEffect(drawable) {
        val d = drawable
        if (d is AnimatedImageDrawable) {
            d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            d.start()
        }
        onDispose { (d as? AnimatedImageDrawable)?.stop() }
    }
    AndroidView(
        factory = { ctx -> ImageView(ctx).apply { scaleType = fit } },
        update = { it.setImageDrawable(drawable) },
        modifier = modifier,
    )
}
