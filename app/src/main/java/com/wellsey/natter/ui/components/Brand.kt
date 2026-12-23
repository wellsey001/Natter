package com.wellsey.natter.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.R
import com.wellsey.natter.ui.theme.LocalNatter
import com.wellsey.natter.ui.theme.ThemeChoice
import com.wellsey.natter.ui.theme.ThemeStore
import com.wellsey.natter.ui.theme.colorsFor
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.sin

/** A few cheeky lines for the top of Favourites, picked by time of day. */
private fun greetings(): List<String> = if (com.wellsey.natter.Seasonal.christmas) festive() else when (LocalTime.now().hour) {
    in 5..11 -> listOf("Morning! Kettle's on.", "Morning! Who's up for a natter?", "Rise and chinwag.")
    in 12..17 -> listOf("Afternoon! Fancy a natter?", "Time for a quick catch-up?", "Who's due a ring?")
    in 18..23 -> listOf("Evening! Who's due a ring?", "Feet up. Ring someone.", "Perfect time for a proper natter.")
    else -> listOf("Bit late for a natter, isn't it?", "Night owl natter?")
}

/** Christmas lines, while the festive look is on. */
private fun festive(): List<String> {
    val d = java.time.LocalDate.now()
    return when {
        d.monthValue == 12 && d.dayOfMonth < 25 -> listOf("Merry Christmas! Fancy a festive natter?", "${25 - d.dayOfMonth} sleeps till Christmas!", "Ring someone you'll see at Christmas.")
        d.monthValue == 12 && d.dayOfMonth == 25 -> listOf("Merry Christmas! Ring the family.", "Happy Christmas! Who's had too much pud?")
        d.monthValue == 12 -> listOf("Still full of turkey?", "Who haven't you rung this Christmas?")
        else -> listOf("Happy New Year! Who's first on your list?", "New year, new natters.")
    }
}

/** The app's name as a logo: the "n" badge, a gradient wordmark and pulsing sound waves. */
@OptIn(ExperimentalTextApi::class)
@Composable
fun Wordmark(modifier: Modifier = Modifier, big: Boolean = false, showGreeting: Boolean = true) {
    val t = LocalNatter.current
    val ctxS = androidx.compose.ui.platform.LocalContext.current
    val lines = remember(com.wellsey.natter.Seasonal.mode.value) { com.wellsey.natter.Seasonal.load(ctxS); greetings().shuffled() }
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(lines) {
        while (true) {
            delay(7000)
            i = (i + 1) % lines.size
        }
    }
    val badge: Dp = if (big) 56.dp else 40.dp
    Column(modifier.padding(top = 8.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(badge)
                    .clip(if (t.bubbly) BubbleAvatarShape else RoundedCornerShape(badge * 0.32f))
                    .background(Brush.linearGradient(listOf(t.wordmark[0], t.wordmark[1]))),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painterResource(R.drawable.ic_launcher_foreground), null,
                    Modifier.requiredSize(badge * 1.5f)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                "natter",
                style = TextStyle(
                    brush = Brush.linearGradient(t.wordmark),
                    fontSize = if (big) 50.sp else 38.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.5).sp,
                )
            )
            SoundWaves(t.wordmark.last(), Modifier.padding(start = 2.dp, bottom = if (big) 26.dp else 20.dp).size(if (big) 26.dp else 20.dp))
        }
        if (showGreeting) {
            AnimatedContent(
                targetState = lines[i],
                transitionSpec = {
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
                },
                label = "greeting"
            ) { line ->
                Text(line, color = t.dim, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** Two arcs that pulse outwards, like the ones on the app icon. */
@Composable
private fun SoundWaves(color: Color, modifier: Modifier) {
    val tr = rememberInfiniteTransition(label = "waves")
    val p by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "p")
    Canvas(modifier) {
        val s = size.minDimension
        val stroke = Stroke(width = s * 0.14f, cap = StrokeCap.Round)
        listOf(0.45f to 0f, 0.85f to 0.3f).forEach { (r, lag) ->
            val wave = (sin(2 * PI * (p - lag)).toFloat() + 1f) / 2f
            val radius = s * r
            drawArc(
                color = color.copy(alpha = 0.35f + 0.65f * wave),
                startAngle = -90f, sweepAngle = 90f, useCenter = false,
                topLeft = Offset(-radius, s - radius),
                size = Size(radius * 2, radius * 2),
                style = stroke
            )
        }
    }
}

/** Pick a theme. Each option shows a little swatch of its colours. */
@Composable
fun ThemePickerDialog(onDismiss: () -> Unit) {
    val current by ThemeStore.choice.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        title = { Text("Theme") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ThemeChoice.entries.forEach { choice ->
                    val c = colorsFor(choice)
                    val on = choice == current
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (on) Palette.Mint.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { ThemeStore.set(choice) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(if (c.bubbly) BubbleAvatarShape else CircleShape)
                                .background(c.bg)
                                .border(1.dp, Palette.Wash.copy(alpha = 0.15f), if (c.bubbly) BubbleAvatarShape else CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(Brush.linearGradient(c.wordmark)))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(choice.label, color = Palette.Text, fontWeight = FontWeight.SemiBold)
                            Text(choice.blurb, color = Palette.Dim, fontSize = 13.sp)
                        }
                        if (on) Icon(Icons.Rounded.Check, null, tint = Palette.Mint)
                    }
                }
            }
        }
    )
}
