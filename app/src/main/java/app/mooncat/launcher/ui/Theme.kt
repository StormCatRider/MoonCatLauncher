package app.mooncat.launcher.ui

import androidx.compose.material.LocalContentColor
import androidx.compose.material.MaterialTheme
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.mooncat.launcher.core.ThemeSpec
import app.mooncat.launcher.core.Themes

@Immutable
data class MoonColors(
    val background: Color,
    val surface: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val divider: Color,
    val isDark: Boolean,
) {
    companion object {
        fun from(t: ThemeSpec) = MoonColors(
            background = Color(t.background),
            surface = Color(t.surface),
            text = Color(t.text),
            textMuted = Color(t.textMuted),
            accent = Color(t.accent),
            onAccent = Color(t.onAccent),
            divider = Color(t.divider),
            isDark = t.isDark,
        )
    }
}

val LocalMoon = staticCompositionLocalOf { MoonColors.from(Themes.LUNAR) }

/** True when animations should be skipped (setting or Android's "remove animations"). */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun MoonTheme(theme: ThemeSpec, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val c = MoonColors.from(theme)
    val material = if (c.isDark) {
        darkColors(
            primary = c.accent, primaryVariant = c.accent, secondary = c.accent, secondaryVariant = c.accent,
            background = c.background, surface = c.surface, onPrimary = c.onAccent, onSecondary = c.onAccent,
            onBackground = c.text, onSurface = c.text,
        )
    } else {
        lightColors(
            primary = c.accent, primaryVariant = c.accent, secondary = c.accent, secondaryVariant = c.accent,
            background = c.background, surface = c.surface, onPrimary = c.onAccent, onSecondary = c.onAccent,
            onBackground = c.text, onSurface = c.text,
        )
    }
    CompositionLocalProvider(LocalMoon provides c, LocalReduceMotion provides reduceMotion) {
        MaterialTheme(colors = material) {
            CompositionLocalProvider(LocalContentColor provides c.text, content = content)
        }
    }
}
