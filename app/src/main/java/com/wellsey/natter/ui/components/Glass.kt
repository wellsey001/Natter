package com.wellsey.natter.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wellsey.natter.ui.theme.LocalNatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Palette {
    val Green = Color(0xFF30D158)
    val Red = Color(0xFFFF453A)

    // These follow the chosen theme.
    val Mint: Color @Composable @ReadOnlyComposable get() = LocalNatter.current.accent
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalNatter.current.onAccent
    val Text: Color @Composable @ReadOnlyComposable get() = LocalNatter.current.text
    val Dim: Color @Composable @ReadOnlyComposable get() = LocalNatter.current.dim
    val Faint: Color @Composable @ReadOnlyComposable get() = LocalNatter.current.faint
    val Wash: Color @Composable @ReadOnlyComposable get() = LocalNatter.current.wash
    val Bar: Color @Composable @ReadOnlyComposable get() = LocalNatter.current.bar
    val Bg: Color @Composable @ReadOnlyComposable get() = LocalNatter.current.bg

    /** Warning colour, darker on light themes so it stays readable. */
    val Amber: Color @Composable @ReadOnlyComposable
        get() = if (LocalNatter.current.isLight) Color(0xFFB45309) else Color(0xFFFFB020)
}

/** Bubbly's speech-bubble corner: rounded everywhere except bottom-left. */
val BubbleShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomEnd = 24.dp, bottomStart = 6.dp)
val BubbleAvatarShape = RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 14)

/**
 * A frosted-glass panel: a translucent fill with a soft top-lit edge.
 * Leave [shape] out for a card; it becomes a speech bubble in the Bubbly theme.
 */
@Composable
fun Modifier.glass(
    shape: Shape? = null,
    fill: Color = LocalNatter.current.card,
): Modifier {
    val t = LocalNatter.current
    val s = shape ?: if (t.bubbly) BubbleShape else RoundedCornerShape(22.dp)
    return this
        .clip(s)
        .background(fill)
        .border(1.dp, Brush.verticalGradient(listOf(t.edgeTop, t.edgeBottom)), s)
}

/** Stops taps falling through an overlay to the screen underneath. */
fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent()
    }
}

/** The theme's background with three slowly drifting colour glows behind the glass. */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val theme = LocalNatter.current
    val t = rememberInfiniteTransition(label = "bg")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift"
    )
    Box(
        modifier
            .fillMaxSize()
            .background(theme.bg)
            .drawBehind {
                val w = size.width
                val h = size.height
                fun glow(c: Color, x: Float, y: Float, r: Float) {
                    drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), center = Offset(x, y), radius = r), radius = r, center = Offset(x, y))
                }
                glow(theme.glows[0], w * (0.05f + 0.35f * p), h * 0.12f, w * 0.85f)
                glow(theme.glows[1], w * (1.0f - 0.3f * p), h * (0.45f + 0.1f * p), w * 0.9f)
                glow(theme.glows[2], w * (0.25f + 0.25f * p), h * 0.95f, w * 0.9f)
            },
        content = content
    )
}

@Composable
fun ScreenTitle(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 8.dp, bottom = 12.dp)) {
        Text(title, color = Palette.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = Palette.Dim, fontSize = 15.sp)
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        color = Palette.Faint,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        modifier = modifier.padding(top = 22.dp, bottom = 10.dp)
    )
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().glass().padding(16.dp)) {
        Text(text, color = Palette.Dim, fontSize = 14.sp)
    }
}

object Photos {
    private val cache = LruCache<String, ImageBitmap>(80)

    fun load(ctx: Context, uri: String): ImageBitmap? {
        cache.get(uri)?.let { return it }
        return try {
            ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }
                ?.asImageBitmap()?.also { cache.put(uri, it) }
        } catch (e: Exception) {
            null
        }
    }
}

private val avatarColours = listOf(
    Color(0xFF34D399) to Color(0xFF0EA5E9),
    Color(0xFFF472B6) to Color(0xFF8B5CF6),
    Color(0xFFFBBF24) to Color(0xFFF97316),
    Color(0xFF60A5FA) to Color(0xFF6366F1),
    Color(0xFFA3E635) to Color(0xFF14B8A6),
    Color(0xFFFB7185) to Color(0xFFEF4444),
)

fun initials(name: String): String =
    name.trim().split(Regex("\\s+"))
        .filter { it.firstOrNull()?.isLetter() == true }
        .take(2)
        .joinToString("") { it.first().uppercase() }

@Composable
fun Avatar(name: String, photoUri: String?, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val photo by produceState<ImageBitmap?>(null, photoUri) {
        value = photoUri?.let { withContext(Dispatchers.IO) { Photos.load(ctx, it) } }
    }
    val (a, b) = avatarColours[Math.floorMod(name.hashCode(), avatarColours.size)]
    val shape = if (LocalNatter.current.bubbly) BubbleAvatarShape else CircleShape
    Box(
        modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(a, b))),
        contentAlignment = Alignment.Center
    ) {
        val p = photo
        val letters = initials(name)
        when {
            p != null -> Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            letters.isNotEmpty() -> Text(letters, color = Color.White, fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.SemiBold)
            else -> Icon(Icons.Rounded.Person, null, tint = Color.White, modifier = Modifier.size(size * 0.55f))
        }
    }
}

/** A round button with a label underneath, used on the call screen and contact pages. */
@Composable
fun RoundAction(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 70.dp,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(if (active) Palette.Text else Palette.Wash.copy(alpha = 0.10f), label = "action")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(if (enabled) 1f else 0.35f)) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(bg)
                .border(1.dp, Palette.Wash.copy(alpha = 0.14f), CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = if (active) Palette.Bg else Palette.Text, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = Palette.Dim)
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, null, tint = Palette.Faint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = Palette.Faint, fontSize = 16.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Palette.Text, fontSize = 16.sp),
                cursorBrush = SolidColor(Palette.Mint),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close, "Clear", tint = Palette.Faint,
                modifier = Modifier.size(20.dp).clickable { onChange("") }
            )
        }
    }
}
