package com.wellsey.natter.ui.theme

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeChoice(val label: String, val blurb: String) {
    System("Match system", "Midnight when your phone is dark, Daylight when it's light"),
    Midnight("Midnight", "Dark navy glass with mint"),
    Daylight("Daylight", "Light, airy frosted glass"),
    Wallpaper("Wallpaper colours", "Picks its colours from your wallpaper"),
    Bubbly("Bubbly", "Bright and playful, with speech-bubble shapes"),
}

/** Every colour Natter's screens use. Swapped as a whole when the theme changes. */
@Immutable
data class NatterColors(
    val isLight: Boolean,
    val bg: Color,
    val glows: List<Color>,
    val text: Color,
    val dim: Color,
    val faint: Color,
    val accent: Color,
    val onAccent: Color,
    /** Overlay tint for pressed and selected states: white on dark themes, black on light ones. */
    val wash: Color,
    val card: Color,
    val edgeTop: Color,
    val edgeBottom: Color,
    val bar: Color,
    val popup: Color,
    val wordmark: List<Color>,
    val bubbly: Boolean = false,
)

val MidnightColors = NatterColors(
    isLight = false,
    bg = Color(0xFF070B16),
    glows = listOf(Color(0x5534D399), Color(0x4D8B5CF6), Color(0x4038BDF8)),
    text = Color.White,
    dim = Color(0xB3FFFFFF),
    faint = Color(0x73FFFFFF),
    accent = Color(0xFF34D399),
    onAccent = Color(0xFF0B1020),
    wash = Color.White,
    card = Color(0x14FFFFFF),
    edgeTop = Color(0x38FFFFFF),
    edgeBottom = Color(0x0AFFFFFF),
    bar = Color(0xE6131A2C),
    popup = Color(0xFF1A2340),
    wordmark = listOf(Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFFA78BFA)),
)

val DaylightColors = NatterColors(
    isLight = true,
    bg = Color(0xFFF2F5F3),
    glows = listOf(Color(0x6634D399), Color(0x40A78BFA), Color(0x4D7DD3FC)),
    text = Color(0xFF10241B),
    dim = Color(0xB310241B),
    faint = Color(0x8010241B),
    accent = Color(0xFF0F9B6C),
    onAccent = Color.White,
    wash = Color.Black,
    card = Color(0xA6FFFFFF),
    edgeTop = Color(0xFFFFFFFF),
    edgeBottom = Color(0x1A10241B),
    bar = Color(0xF2FFFFFF),
    popup = Color(0xFFFFFFFF),
    wordmark = listOf(Color(0xFF0F9B6C), Color(0xFF0EA5E9), Color(0xFF7C3AED)),
)

val BubblyColors = NatterColors(
    isLight = true,
    bg = Color(0xFFFFF4E8),
    glows = listOf(Color(0x66FF8FB1), Color(0x557C5CFF), Color(0x662EC4A6)),
    text = Color(0xFF3B1F4A),
    dim = Color(0xB33B1F4A),
    faint = Color(0x803B1F4A),
    accent = Color(0xFF7C5CFF),
    onAccent = Color.White,
    wash = Color(0xFF3B1F4A),
    card = Color(0xCCFFFFFF),
    edgeTop = Color(0xFFFFFFFF),
    edgeBottom = Color(0x263B1F4A),
    bar = Color(0xF2FFFFFF),
    popup = Color(0xFFFFFBF6),
    wordmark = listOf(Color(0xFFFF6B9A), Color(0xFF7C5CFF), Color(0xFF2EC4A6)),
    bubbly = true,
)

@Composable
fun wallpaperColors(dark: Boolean): NatterColors {
    val ctx = LocalContext.current
    val s = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    return NatterColors(
        isLight = !dark,
        bg = s.background,
        glows = listOf(s.primary.copy(alpha = 0.35f), s.tertiary.copy(alpha = 0.30f), s.secondary.copy(alpha = 0.30f)),
        text = s.onBackground,
        dim = s.onBackground.copy(alpha = 0.72f),
        faint = s.onBackground.copy(alpha = 0.48f),
        accent = s.primary,
        onAccent = s.onPrimary,
        wash = if (dark) Color.White else Color.Black,
        card = if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.65f),
        edgeTop = if (dark) Color.White.copy(alpha = 0.22f) else Color.White,
        edgeBottom = if (dark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.08f),
        bar = s.surfaceContainer.copy(alpha = 0.95f),
        popup = s.surfaceContainerHigh,
        wordmark = listOf(s.primary, s.tertiary, s.secondary),
    )
}

/** The colours a theme choice means right now (System and Wallpaper depend on the phone). */
@Composable
fun colorsFor(choice: ThemeChoice): NatterColors {
    val dark = isSystemInDarkTheme()
    return when (choice) {
        ThemeChoice.System -> if (dark) MidnightColors else DaylightColors
        ThemeChoice.Midnight -> MidnightColors
        ThemeChoice.Daylight -> DaylightColors
        ThemeChoice.Wallpaper -> wallpaperColors(dark)
        ThemeChoice.Bubbly -> BubblyColors
    }.let { c ->
        // The accent picked for every app in Knock-Off, if there is one
        val picked = com.wellsey.natter.Suite.accent(LocalContext.current)
        if (picked == 0) c else c.copy(accent = Color(com.wellsey.natter.Suite.tuned(picked, !c.isLight)))
    }
}

val LocalNatter = staticCompositionLocalOf { MidnightColors }

/** The chosen theme, saved on the phone. */
object ThemeStore {
    private var prefs: SharedPreferences? = null
    private val _choice = MutableStateFlow(ThemeChoice.Midnight)
    val choice: StateFlow<ThemeChoice> = _choice

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.getSharedPreferences("natter", Context.MODE_PRIVATE)
        prefs = p
        _choice.value = p.getString("theme", null)
            ?.let { name -> ThemeChoice.entries.firstOrNull { it.name == name } }
            ?: ThemeChoice.Midnight
    }

    fun set(c: ThemeChoice) {
        _choice.value = c
        prefs?.edit()?.putString("theme", c.name)?.apply()
    }
}

@Composable
fun NatterTheme(content: @Composable () -> Unit) {
    val choice by ThemeStore.choice.collectAsState()
    val colors = colorsFor(choice)
    val base = if (colors.isLight) lightColorScheme() else darkColorScheme()
    val scheme = base.copy(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        background = colors.bg,
        onBackground = colors.text,
        surface = colors.popup,
        onSurface = colors.text,
        onSurfaceVariant = colors.dim,
        surfaceContainerLow = colors.popup,
        surfaceContainer = colors.popup,
        surfaceContainerHigh = colors.popup,
        outline = colors.faint,
    )

    // Dark status-bar icons on light themes, light ones on dark themes.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            (view.context as? Activity)?.window?.let { w ->
                val c = WindowCompat.getInsetsController(w, view)
                c.isAppearanceLightStatusBars = colors.isLight
                c.isAppearanceLightNavigationBars = colors.isLight
            }
        }
    }

    CompositionLocalProvider(LocalNatter provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
