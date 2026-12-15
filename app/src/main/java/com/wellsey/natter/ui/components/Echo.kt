package com.wellsey.natter.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wellsey.natter.R
import kotlin.math.PI
import kotlin.math.sin

/** Echo's still poses, for the moments Echo turns up in Natter. */
enum class EchoPose(val res: Int, val label: String) {
    Missed(R.drawable.echo_missed, "Echo looking sad about a missed call"),
    Asleep(R.drawable.echo_asleep, "Echo asleep, hanging upside down"),
    Message(R.drawable.echo_message, "Echo holding up a new message"),
    Chat(R.drawable.echo_chat, "Echo chatting on the phone"),
}

/**
 * Echo the bat, Natter's mascot: says hello, then looks around, winks, dances and so on now and then.
 * Tap for a spin and bow; long-press to see every move in turn.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Echo(size: Dp, modifier: Modifier = Modifier) {
    var taps by remember { mutableIntStateOf(0) }
    var shows by remember { mutableIntStateOf(0) }
    ActingRig(
        EchoRig.echo, size, tap = taps, show = shows, seed = 11,
        modifier = modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onLongClick = { shows++ }, onClick = { taps++ }
        )
    )
}

/** Echo on the incoming call screen: flapping, ears up, sonar pulsing. */
@Composable
fun EchoRinging(size: Dp, modifier: Modifier = Modifier) {
    val anim = rememberInfiniteTransition(label = "ring")
    val p by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(Move.Ring.ms, easing = LinearEasing), RepeatMode.Restart), label = "p")
    MovingMascot(EchoRig.echo, Move.Ring, p, size, modifier = modifier)
}

/** Echo in a pose, with a gentle loop and (for missed calls and messages) a number badge. */
@Composable
fun EchoPoseView(pose: EchoPose, size: Dp, count: Int = 0, modifier: Modifier = Modifier) {
    val anim = rememberInfiniteTransition(label = "pose")
    val t by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val wave = sin(t * 2 * PI.toFloat())
    Box(modifier.size(size)) {
        Image(
            painterResource(pose.res), pose.label,
            Modifier.size(size).graphicsLayer {
                when (pose) {
                    // Swinging gently from the perch.
                    EchoPose.Asleep -> { transformOrigin = TransformOrigin(0.5f, 0.07f); rotationZ = wave * 3f }
                    // A slow, glum sway.
                    EchoPose.Missed -> { transformOrigin = TransformOrigin(0.5f, 0.95f); rotationZ = wave * 2f }
                    // Bouncing with excitement.
                    EchoPose.Message -> { translationY = -kotlin.math.abs(wave) * size.toPx() * 0.04f }
                    EchoPose.Chat -> { transformOrigin = TransformOrigin(0.5f, 0.95f); rotationZ = wave * 1.5f }
                }
            }
        )
        when (pose) {
            EchoPose.Asleep -> repeat(2) { k ->
                val q = (t * 1.2f + k * 0.5f) % 1f
                Text(
                    "z", color = Color(0xFF34D399).copy(alpha = sin(q * PI.toFloat())), fontWeight = FontWeight.Bold,
                    fontSize = (size.value * (0.16f - k * 0.04f)).sp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = size * 0.04f, bottom = size * (0.18f + k * 0.12f))
                        .graphicsLayer { translationX = q * 10f; translationY = -q * 18f }
                )
            }
            EchoPose.Chat -> Row(
                Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(50)).background(Color(0xFFE7FBF3)).padding(horizontal = size * 0.04f, vertical = size * 0.03f),
                horizontalArrangement = Arrangement.spacedBy(size * 0.025f)
            ) {
                repeat(3) { k ->
                    val q = ((t * 2.5f - k * 0.15f) % 1f + 1f) % 1f
                    Box(Modifier.size(size * 0.045f).graphicsLayer { translationY = -sin(q * PI.toFloat()) * 4f; alpha = 0.35f + 0.65f * sin(q * PI.toFloat()) }.clip(CircleShape).background(Color(0xFF0F9B6C)))
                }
            }
            else -> {}
        }
        if (count > 0 && (pose == EchoPose.Missed || pose == EchoPose.Message)) Box(
            Modifier.align(Alignment.TopEnd).size(size * 0.24f).clip(CircleShape).background(Color(0xFFFF6B6B)),
            contentAlignment = Alignment.Center
        ) {
            Text(if (count > 99) "99+" else "$count", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * (if (count > 9) 0.09f else 0.12f)).sp)
        }
    }
}

/** A friendly banner with Echo: for missed calls, new messages, Do not disturb and so on. */
@Composable
fun EchoBanner(pose: EchoPose, title: String, text: String, count: Int = 0, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().glass().then(if (onClick != null) Modifier.combinedClickableCompat(onClick) else Modifier).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EchoPoseView(pose, 64.dp, count)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(title, color = Palette.Text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(text, color = Palette.Dim, fontSize = 13.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier =
    this.combinedClickable(onClick = onClick)

/** Echo as a picture, for notifications. */
fun echoBitmap(ctx: Context, res: Int, px: Int = 192): Bitmap? = runCatching {
    val d = ContextCompat.getDrawable(ctx, res) ?: return null
    val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(b)
    d.setBounds(0, 0, px, px)
    d.draw(c)
    b
}.getOrNull()

/** Echo's empty-page look: Echo, a line of text underneath. */
@Composable
fun EchoEmpty(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Echo(132.dp)
        Text(text, color = Palette.Dim, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
