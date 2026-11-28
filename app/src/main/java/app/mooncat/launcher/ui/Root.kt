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

    val view = LocalView.current
    LaunchedEffect(theme.isDark) {
        val controller = WindowCompat.getInsetsController(l.activity.window, view)
        controller.isAppearanceLightStatusBars = !theme.isDark
        controller.isAppearanceLightNavigationBars = !theme.isDark
    }

    MoonTheme(theme, reduce) {
        CompositionLocalProvider(LocalLauncher provides l) {
            val moon = LocalMoon.current
            Box(Modifier.fillMaxSize().background(moon.background)) {
                HomeScreen(l)

                AnimatedVisibility(
                    visible = l.screen == Screen.Drawer,
                    enter = if (reduce) EnterTransition.None else slideInVertically { it / 3 } + fadeIn(),
                    exit = if (reduce) ExitTransition.None else slideOutVertically { it / 3 } + fadeOut(),
                ) {
                    DrawerScreen(l)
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
