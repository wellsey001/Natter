package com.wellsey.natter.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/** A scannable QR code: dark squares on white, with a quiet border so any camera can read it. */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier, dark: Color = Color(0xFF0B1020)) {
    val matrix = remember(text) {
        try {
            val hints = if (text.all { it.code < 128 }) emptyMap() else mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
            Encoder.encode(text, ErrorCorrectionLevel.M, hints).matrix
        } catch (e: Exception) {
            null
        }
    }
    Canvas(modifier) {
        drawRoundRect(Color.White, cornerRadius = CornerRadius(size.minDimension * 0.06f))
        val m = matrix ?: return@Canvas
        val quiet = 3
        val cells = m.width + quiet * 2
        val cell = size.minDimension / cells
        for (y in 0 until m.height) for (x in 0 until m.width) {
            if (m.get(x, y).toInt() == 1) {
                // A hair of overlap so neighbouring squares join up without seams.
                drawRect(
                    dark,
                    topLeft = Offset((x + quiet) * cell, (y + quiet) * cell),
                    size = Size(cell + 0.6f, cell + 0.6f)
                )
            }
        }
    }
}
