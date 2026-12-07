package com.wellsey.natter.ui.components

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val KEYS = listOf(
    "1" to "", "2" to "ABC", "3" to "DEF",
    "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
    "*" to "", "0" to "+", "#" to "",
)

@Composable
fun DialKey(
    digit: String,
    letters: String,
    size: Dp = 76.dp,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLongPress)
    var pressed by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        if (pressed) Palette.Wash.copy(alpha = 0.30f) else Palette.Wash.copy(alpha = 0.09f),
        animationSpec = tween(110), label = "key"
    )
    Column(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, Palette.Wash.copy(alpha = 0.12f), CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        press()
                        tryAwaitRelease()
                        release()
                        pressed = false
                    },
                    onTap = { tap() },
                    onLongPress = { long?.invoke() ?: tap() },
                )
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(digit, color = Palette.Text, fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.Light)
        if (letters.isNotEmpty()) {
            Text(letters, color = Palette.Dim, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** Keypad beeps, following the phone's "Dial pad tones" setting. */
class Dtmf(ctx: Context) {
    private val enabled = Settings.System.getInt(ctx.contentResolver, Settings.System.DTMF_TONE_WHEN_DIALING, 1) == 1
    private val gen: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_DTMF, 70)
    } catch (e: Exception) {
        null
    }

    fun start(c: Char) {
        if (!enabled) return
        val tone = when (c) {
            in '0'..'9' -> ToneGenerator.TONE_DTMF_0 + (c - '0')
            '*' -> ToneGenerator.TONE_DTMF_S
            '#' -> ToneGenerator.TONE_DTMF_P
            else -> return
        }
        gen?.startTone(tone, 150)
    }

    fun stop() {
        gen?.stopTone()
    }

    fun release() {
        gen?.release()
    }
}

@Composable
fun rememberDtmf(): Dtmf {
    val ctx = LocalContext.current
    val d = remember { Dtmf(ctx) }
    DisposableEffect(Unit) { onDispose { d.release() } }
    return d
}
