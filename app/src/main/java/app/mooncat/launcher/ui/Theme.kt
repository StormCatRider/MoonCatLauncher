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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import app.mooncat.launcher.R
import app.mooncat.launcher.core.FontChoice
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
    /** Home is drawn over the wallpaper: texts get a shadow so they stay readable. */
    val overWallpaper: Boolean = false,
    /** Texts drawn on home (and the see-through drawer): theme text or the user's color. */
    val homeText: Color = text,
    val homeTextMuted: Color = textMuted,
    val homeBold: Boolean = false,
) {
    /** Opaque background for full screens (drawer, settings) even with see-through themes. */
    val screen: Color get() = if (background.alpha < 1f) Color(0xF20E0F17) else background

    /** Opaque panel color for dialogs. */
    val panel: Color get() = if (surface.alpha < 0.9f) Color(0xFF1A1B26) else surface

    companion object {
        fun from(t: ThemeSpec, overWallpaper: Boolean = false, homeTextColor: Int? = null, homeBold: Boolean = false) = MoonColors(
            background = Color(t.background),
            surface = Color(t.surface),
            text = Color(t.text),
            textMuted = Color(t.textMuted),
            accent = Color(t.accent),
            onAccent = Color(t.onAccent),
            divider = Color(t.divider),
            isDark = t.isDark,
            overWallpaper = overWallpaper,
            homeText = homeTextColor?.let { Color(it) } ?: Color(t.text),
            homeTextMuted = homeTextColor?.let { Color(it).copy(alpha = Color(it).alpha * 0.8f) } ?: Color(t.textMuted),
            homeBold = homeBold,
        )
    }
}

val LocalMoon = staticCompositionLocalOf { MoonColors.from(Themes.LUNAR) }

/** True when animations should be skipped (setting or Android's "remove animations"). */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Icon pack package in use, or null. */
val LocalIconPack = staticCompositionLocalOf<String?> { null }

/** Fonts for home and drawer texts. */
val LocalHomeFont = staticCompositionLocalOf<FontFamily?> { null }
val LocalDrawerFont = staticCompositionLocalOf<FontFamily?> { null }

private val bundled = mapOf(
    FontChoice.OUTFIT to R.font.outfit,
    FontChoice.WORK_SANS to R.font.work_sans,
    FontChoice.LORA to R.font.lora,
    FontChoice.YOUNG_SERIF to R.font.young_serif,
    FontChoice.JURA to R.font.jura,
    FontChoice.POIRET_ONE to R.font.poiret_one,
    FontChoice.JETBRAINS_MONO to R.font.jetbrains_mono,
    FontChoice.PIXELIFY to R.font.pixelify_sans,
    FontChoice.BIG_SHOULDERS to R.font.big_shoulders,
)

/** Null means the system font. */
fun fontFamily(choice: FontChoice): FontFamily? = bundled[choice]?.let { FontFamily(Font(it)) }

/** Text style for texts drawn straight on home: adds a soft shadow over wallpapers. */
fun MoonColors.homeShadow(): Shadow? =
    if (overWallpaper) Shadow(color = Color(0x99000000), offset = Offset(0f, 2f), blurRadius = 6f) else null

@Composable
fun MoonTheme(
    theme: ThemeSpec,
    reduceMotion: Boolean,
    overWallpaper: Boolean = false,
    iconPack: String? = null,
    homeFont: FontChoice = FontChoice.SYSTEM,
    drawerFont: FontChoice = FontChoice.SYSTEM,
    homeTextColor: Int? = null,
    homeBold: Boolean = false,
    content: @Composable () -> Unit,
) {
    val c = MoonColors.from(theme, overWallpaper, homeTextColor, homeBold)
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
    CompositionLocalProvider(
        LocalMoon provides c,
        LocalReduceMotion provides reduceMotion,
        LocalIconPack provides iconPack,
        LocalHomeFont provides fontFamily(homeFont),
        LocalDrawerFont provides fontFamily(drawerFont),
    ) {
        MaterialTheme(colors = material) {
            CompositionLocalProvider(LocalContentColor provides c.text, content = content)
        }
    }
}
