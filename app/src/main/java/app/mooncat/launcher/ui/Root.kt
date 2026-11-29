package app.mooncat.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.mooncat.launcher.R
import app.mooncat.launcher.core.Themes
import app.mooncat.launcher.ui.drawer.DrawerScreen
import app.mooncat.launcher.ui.home.FolderEditScreen
import app.mooncat.launcher.ui.home.HomeScreen
import app.mooncat.launcher.ui.productivity.ProductivityScreen
import app.mooncat.launcher.ui.settings.SettingsScreen
import app.mooncat.launcher.ui.settings.ThemeEditScreen
import app.mooncat.launcher.ui.settings.WelcomeScreen

@Composable
fun LauncherRoot(l: Launcher) {
    val settings by l.store.settings.collectAsState()
    val custom by l.store.customThemes.collectAsState()
    val theme = Themes.resolve(settings.themeId, custom)
    val reduce = settings.reduceMotion || l.systemAnimationsOff()
    // Moon Cat draws its own wallpaper image. A see-through theme always uses it
    // (or a night gradient when no image has been chosen).
    val wallpaperImage by l.wallpaper.image.collectAsState()
    val wallpaper = (settings.showWallpaper && wallpaperImage != null) || theme.isTransparent

    val view = LocalView.current
    LaunchedEffect(theme.isDark, wallpaper) {
        val controller = WindowCompat.getInsetsController(l.activity.window, view)
        val lightBars = !theme.isDark && !wallpaper
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        l.activity.setWindowColor(if (theme.isTransparent) 0xFF15182E.toInt() else theme.background)
    }

    MoonTheme(
        theme, reduce,
        overWallpaper = wallpaper,
        iconPack = settings.iconPack,
        homeFont = settings.homeFont,
        drawerFont = settings.drawerFont,
        homeTextColor = settings.homeTextColor,
        homeBold = settings.homeTextBold,
    ) {
        CompositionLocalProvider(LocalLauncher provides l) {
            val moon = LocalMoon.current
            Box(Modifier.fillMaxSize().background(if (wallpaper) Color(0xFF15182E) else moon.background)) {
                if (wallpaper) SavedWallpaper(wallpaperImage, settings, settings.wallpaperDim)
                HomeScreen(l)

                // See-through drawer: a still background (wallpaper or theme color) that hides
                // home; the drawer content slides in on top of it.
                val seeThrough = settings.drawerSeeThrough
                AnimatedVisibility(
                    visible = seeThrough && l.screen == Screen.Drawer,
                    enter = if (reduce) EnterTransition.None else fadeIn(),
                    exit = if (reduce) ExitTransition.None else fadeOut(),
                ) {
                    if (wallpaper) SavedWallpaper(wallpaperImage, settings, settings.drawerDim)
                    else Box(Modifier.fillMaxSize().background(moon.screen))
                }

                AnimatedVisibility(
                    visible = l.screen == Screen.Drawer,
                    enter = if (reduce) EnterTransition.None else slideInVertically { it / 3 } + fadeIn(),
                    exit = if (reduce) ExitTransition.None else slideOutVertically { it / 3 } + fadeOut(),
                ) {
                    DrawerScreen(l, seeThrough = seeThrough)
                }

                when (val s = l.screen) {
                    Screen.Home, Screen.Drawer -> Unit
                    Screen.Welcome -> WelcomeScreen(l)
                    is Screen.Settings -> SettingsScreen(l, s.route)
                    is Screen.Productivity -> ProductivityScreen(l, s.tab)
                    is Screen.FolderEdit -> FolderEditScreen(l, s.folderId)
                    is Screen.ThemeEdit -> ThemeEditScreen(l, s.themeId)
                }

                l.focusPrompt?.let { entry ->
                    ConfirmDialog(
                        title = l.string(R.string.focus_prompt_title),
                        text = l.string(R.string.focus_prompt_text, l.labelOf(entry)),
                        confirmLabel = l.string(R.string.focus_open_anyway),
                        onDismiss = { l.focusPrompt = null },
                        onConfirm = { l.launchNow(entry) },
                    )
                }
            }
        }
    }
}
