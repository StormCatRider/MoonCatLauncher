package app.mooncat.launcher.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mooncat.launcher.R
import app.mooncat.launcher.core.Align
import app.mooncat.launcher.core.CategoryOps
import app.mooncat.launcher.core.DailyText
import app.mooncat.launcher.core.DrawerView
import app.mooncat.launcher.core.GestureAction
import app.mooncat.launcher.core.HomeLayout
import app.mooncat.launcher.core.IconStyle
import app.mooncat.launcher.core.Ids
import app.mooncat.launcher.core.LayoutOps
import app.mooncat.launcher.core.Settings
import app.mooncat.launcher.core.ShortcutSlot
import app.mooncat.launcher.core.FontChoice
import app.mooncat.launcher.core.Themes
import app.mooncat.launcher.system.Actions
import app.mooncat.launcher.system.Auth
import app.mooncat.launcher.system.MoonAccessibilityService
import app.mooncat.launcher.ui.AppIcon
import app.mooncat.launcher.ui.AppPickerDialog
import app.mooncat.launcher.ui.AppChooserDialog
import app.mooncat.launcher.ui.WallpaperAdjustDialog
import app.mooncat.launcher.ui.ChoiceDialog
import app.mooncat.launcher.ui.ChoiceRow
import app.mooncat.launcher.ui.ClickRow
import app.mooncat.launcher.ui.ConfirmDialog
import app.mooncat.launcher.ui.InfoText
import app.mooncat.launcher.ui.Launcher
import app.mooncat.launcher.ui.LocalMoon
import app.mooncat.launcher.ui.MenuDialog
import app.mooncat.launcher.ui.MenuEntry
import app.mooncat.launcher.ui.Route
import app.mooncat.launcher.ui.Screen
import app.mooncat.launcher.ui.ScreenScaffold
import app.mooncat.launcher.ui.SectionHeader
import app.mooncat.launcher.ui.SliderRow
import app.mooncat.launcher.ui.SwitchRow
import app.mooncat.launcher.ui.TextInputDialog
import app.mooncat.launcher.ui.drawer.autoCategoryLabel
import app.mooncat.launcher.ui.drawer.newCategoryId
import app.mooncat.launcher.ui.home.iconModeOptions

@Composable
fun SettingsScreen(l: Launcher, route: Route) {
    when (route) {
        Route.MAIN -> MainSettings(l)
        Route.APPEARANCE -> AppearanceSettings(l)
        Route.DRAWER -> DrawerSettings(l)
        Route.PAGES -> PagesSettings(l)
        Route.GESTURES -> GestureSettings(l)
        Route.SEARCH -> SearchSettings(l)
        Route.PRIVACY -> PrivacySettings(l)
        Route.THEMES -> ThemesScreen(l)
        Route.PERMISSIONS -> PermissionsScreen(l)
        Route.BACKUP -> BackupScreen(l)
        Route.HIDDEN -> HiddenAppsScreen(l)
        Route.LOCKED -> LockedAppsScreen(l)
        Route.CATEGORIES -> CategoriesScreen(l)
        Route.ABOUT -> AboutScreen(l)
    }
}

private fun Launcher.go(route: Route) = push(Screen.Settings(route))

@Composable
private fun MainSettings(l: Launcher) {
    val isDefault = remember { Actions.isDefaultLauncher(l.activity) }
    ScreenScaffold(l.string(R.string.settings_title), onBack = { l.back() }) {
        item { ClickRow(l.string(R.string.settings_appearance), l.string(R.string.settings_appearance_summary)) { l.go(Route.APPEARANCE) } }
        item { ClickRow(l.string(R.string.settings_themes), l.string(R.string.settings_themes_summary)) { l.go(Route.THEMES) } }
        item { ClickRow(l.string(R.string.settings_drawer), l.string(R.string.settings_drawer_summary)) { l.go(Route.DRAWER) } }
        item { ClickRow(l.string(R.string.settings_pages), l.string(R.string.settings_pages_summary)) { l.go(Route.PAGES) } }
        item { ClickRow(l.string(R.string.settings_gestures), l.string(R.string.settings_gestures_summary)) { l.go(Route.GESTURES) } }
        item { ClickRow(l.string(R.string.settings_search), l.string(R.string.settings_search_summary)) { l.go(Route.SEARCH) } }
        item { ClickRow(l.string(R.string.settings_privacy), l.string(R.string.settings_privacy_summary)) { l.go(Route.PRIVACY) } }
        item { ClickRow(l.string(R.string.productivity_title), l.string(R.string.productivity_summary)) { l.push(Screen.Productivity()) } }
        item { ClickRow(l.string(R.string.settings_language), l.string(R.string.settings_language_summary)) { Actions.openAppLanguageSettings(l.activity) } }
        item {
            ClickRow(
                l.string(R.string.settings_default_launcher),
                l.string(if (isDefault) R.string.settings_default_yes else R.string.settings_default_no),
            ) { Actions.requestDefaultLauncher(l.activity) }
        }
        item { ClickRow(l.string(R.string.about_title)) { l.go(Route.ABOUT) } }
    }
}

// ------------------------------------------------------------------------ appearance

@Composable
private fun AppearanceSettings(l: Launcher) {
    val s by l.store.settings.collectAsState()
    val custom by l.store.customThemes.collectAsState()
    val imported by l.store.importedVerses.collectAsState()
    val scope = rememberCoroutineScope()
    val wallpaperImage by l.wallpaper.image.collectAsState()
    val hasWallpaper = wallpaperImage != null
    var adjustWallpaper by remember { mutableStateOf(false) }
    var pickTextColor by remember { mutableStateOf(false) }
    fun update(f: (Settings) -> Settings) = l.store.updateSettings(f)
    ScreenScaffold(l.string(R.string.settings_appearance), onBack = { l.back() }) {
        item { SectionHeader(l.string(R.string.settings_themes)) }
        item { ClickRow(l.string(R.string.settings_theme_current), trailing = themeName(l, Themes.resolve(s.themeId, custom))) { l.go(Route.THEMES) } }

        item { SectionHeader(l.string(R.string.wallpaper_title)) }
        val transparent = Themes.resolve(s.themeId, custom).isTransparent
        item {
            ClickRow(l.string(R.string.wallpaper_pick), l.string(R.string.wallpaper_pick_summary)) {
                l.openDocument(arrayOf("image/*")) { uri ->
                    if (uri != null) scope.launch {
                        if (l.wallpaper.import(uri)) {
                            update { it.copy(showWallpaper = true) }
                            l.toast(R.string.wallpaper_done)
                        } else {
                            l.toast(R.string.wallpaper_error)
                        }
                    }
                }
            }
        }
        if (hasWallpaper) {
            item {
                SwitchRow(
                    l.string(R.string.wallpaper_show),
                    l.string(if (transparent) R.string.wallpaper_show_forced else R.string.wallpaper_show_summary),
                    s.showWallpaper || transparent,
                    enabled = !transparent,
                ) { v -> update { it.copy(showWallpaper = v) } }
            }
            item {
                SwitchRow(l.string(R.string.wallpaper_widgets_theme), l.string(R.string.wallpaper_widgets_theme_summary), s.widgetsThemeBackground) { v ->
                    update { it.copy(widgetsThemeBackground = v) }
                }
            }
            item { ClickRow(l.string(R.string.wallpaper_adjust), l.string(R.string.wallpaper_adjust_summary, s.wallpaperZoom)) { adjustWallpaper = true } }
            item { ClickRow(l.string(R.string.wallpaper_remove)) { l.wallpaper.clear(); update { it.copy(showWallpaper = false) } } }
        }
        if ((s.showWallpaper && hasWallpaper) || transparent) {
            item { SliderRow(l.string(R.string.wallpaper_dim), s.wallpaperDim, Settings.WALLPAPER_DIM, label = { "$it %" }) { v -> update { it.copy(wallpaperDim = v) } } }
        }

        item { SectionHeader(l.string(R.string.fonts_title)) }
        item { ChoiceRow(l.string(R.string.fonts_home), fontOptions(l), s.homeFont) { f -> update { it.copy(homeFont = f) } } }
        item { ChoiceRow(l.string(R.string.fonts_drawer), fontOptions(l), s.drawerFont) { f -> update { it.copy(drawerFont = f) } } }
        item { FontPreview(l, s.homeFont) }

        item { SectionHeader(l.string(R.string.dock_title)) }
        item { SwitchRow(l.string(R.string.dock_show), l.string(R.string.dock_show_summary), s.showDock) { v -> update { it.copy(showDock = v) } } }
        item { ClickRow(l.string(R.string.dock_choose), l.string(R.string.dock_count, l.store.layout.value.dock.size, HomeLayout.MAX_DOCK)) { l.closeAll(); l.chooseDockApps = true } }
        item { SliderRow(l.string(R.string.drawer_icon_size), s.dockIconSize, Settings.DOCK_ICON, label = { "$it dp" }) { v -> update { it.copy(dockIconSize = v) } } }
        item { ChoiceRow(l.string(R.string.drawer_icon_style), iconStyleOptions(l), s.dockIconStyle) { v -> update { it.copy(dockIconStyle = v) } } }

        item { SectionHeader(l.string(R.string.appearance_home)) }
        item { InfoText(l.string(R.string.appearance_home_modes_info)) }
        item { ChoiceRow(l.string(R.string.appearance_home_apps), iconModeOptions(l, inherit = false), s.homeIconMode) { m -> if (m != null) update { it.copy(homeIconMode = m) } } }
        item { SliderRow(l.string(R.string.appearance_text_size), s.homeTextSize, Settings.HOME_TEXT) { v -> update { it.copy(homeTextSize = v) } } }
        item {
            ClickRow(
                l.string(R.string.text_color),
                l.string(R.string.text_color_summary),
                trailing = s.homeTextColor?.let { Themes.formatColor(it) } ?: l.string(R.string.text_color_theme),
            ) { pickTextColor = true }
        }
        item { SwitchRow(l.string(R.string.text_bold), l.string(R.string.text_bold_summary), s.homeTextBold) { v -> update { it.copy(homeTextBold = v) } } }
        item {
            ChoiceRow(
                l.string(R.string.appearance_align),
                listOf(Align.START to l.string(R.string.align_start), Align.CENTER to l.string(R.string.align_center), Align.END to l.string(R.string.align_end)),
                s.homeAlign,
            ) { a -> update { it.copy(homeAlign = a) } }
        }
        item { SwitchRow(l.string(R.string.appearance_clock), checked = s.showClock) { v -> update { it.copy(showClock = v) } } }
        item { SwitchRow(l.string(R.string.appearance_date), checked = s.showDate) { v -> update { it.copy(showDate = v) } } }
        item { SwitchRow(l.string(R.string.appearance_indicator), checked = s.showPageIndicator) { v -> update { it.copy(showPageIndicator = v) } } }
        item { SwitchRow(l.string(R.string.appearance_page_names), checked = s.showPageNames) { v -> update { it.copy(showPageNames = v) } } }

        item { SectionHeader(l.string(R.string.appearance_verse)) }
        item { SwitchRow(l.string(R.string.appearance_verse_show), l.string(R.string.appearance_verse_summary), s.showDailyVerse) { v -> update { it.copy(showDailyVerse = v) } } }
        item {
            ClickRow(
                l.string(R.string.appearance_verse_import),
                if (imported.isEmpty()) l.string(R.string.appearance_verse_none) else l.string(R.string.appearance_verse_count, imported.size),
            ) {
                l.openDocument(arrayOf("text/plain")) { uri ->
                    if (uri != null) {
                        val bytes = readLimited(l, uri, 512 * 1024)
                        val list = bytes?.let { DailyText.parseList(String(it, Charsets.UTF_8)) }.orEmpty()
                        if (list.isEmpty()) l.toast(R.string.error_import) else { l.store.setImportedVerses(list); l.toast(R.string.done_import) }
                    }
                }
            }
        }
        if (imported.isNotEmpty()) item { ClickRow(l.string(R.string.appearance_verse_clear)) { l.store.setImportedVerses(emptyList()) } }

        item { SectionHeader(l.string(R.string.appearance_accessibility)) }
        item { SwitchRow(l.string(R.string.appearance_reduce_motion), l.string(R.string.appearance_reduce_motion_summary), s.reduceMotion) { v -> update { it.copy(reduceMotion = v) } } }
    }
    if (adjustWallpaper) WallpaperAdjustDialog(l, wallpaperImage, onDismiss = { adjustWallpaper = false })
    if (pickTextColor) {
        TextColorDialog(l, s.homeTextColor, onDismiss = { pickTextColor = false }) { color ->
            pickTextColor = false
            update { it.copy(homeTextColor = color) }
        }
    }
}

private val TEXT_SWATCHES = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFFEDEBFF, 0xFFC4B5FD, 0xFFFFE066, 0xFFFFB86B,
    0xFFFF8FAB, 0xFF7FD1A1, 0xFF7AD7F0, 0xFF7AA2FF, 0xFFB0B0B8, 0xFF3B2A6B,
).map { it.toInt() }

/** Home text color: the theme's, a swatch, or any #AARRGGBB value. Null means the theme's. */
@Composable
private fun TextColorDialog(l: Launcher, current: Int?, onDismiss: () -> Unit, onPick: (Int?) -> Unit) {
    val moon = LocalMoon.current
    var selected by remember { mutableStateOf(current) }
    var hex by remember { mutableStateOf(current?.let { Themes.formatColor(it) } ?: "") }
    app.mooncat.launcher.ui.MoonDialog(onDismiss) {
        app.mooncat.launcher.ui.DialogTitle(l.string(R.string.text_color))
        // Preview over a dark and a light background, with the chosen weight.
        val bold = l.store.settings.value.homeTextBold
        Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
            listOf(Color(0xFF15182E), Color(0xFFF2EFE8)).forEach { bg ->
                Text(
                    "21:30",
                    color = selected?.let { Color(it) } ?: moon.text,
                    fontSize = 26.sp,
                    fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Bold else null,
                    modifier = Modifier.weight(1f).padding(2.dp).clip(RoundedCornerShape(10.dp)).background(bg).padding(10.dp),
                )
            }
        }
        ClickRow(l.string(R.string.text_color_theme), trailing = if (selected == null) "✓" else null) { selected = null; hex = "" }
        Column(Modifier.padding(horizontal = 16.dp)) {
            TEXT_SWATCHES.chunked(6).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { c ->
                        Box(
                            Modifier
                                .weight(1f)
                                .padding(4.dp)
                                .size(44.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(Color(c))
                                .border(
                                    if (selected == c) 3.dp else 1.dp,
                                    if (selected == c) moon.accent else moon.divider,
                                    androidx.compose.foundation.shape.CircleShape,
                                )
                                .clickable(role = Role.Button) { selected = c; hex = Themes.formatColor(c) }
                                .semantics { contentDescription = Themes.formatColor(c) },
                        )
                    }
                }
            }
        }
        app.mooncat.launcher.ui.MoonTextField(
            value = hex,
            onValueChange = { v ->
                hex = v.uppercase().take(9)
                Themes.parseColor(hex)?.let { selected = it }
            },
            label = "#AARRGGBB",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(),
        )
        app.mooncat.launcher.ui.DialogButtons(onDismiss = onDismiss) { onPick(selected) }
    }
}

fun fontOptions(l: Launcher): List<Pair<FontChoice, String>> = listOf(
    FontChoice.SYSTEM to l.string(R.string.font_system),
    FontChoice.OUTFIT to "Outfit",
    FontChoice.WORK_SANS to "Work Sans",
    FontChoice.LORA to "Lora",
    FontChoice.YOUNG_SERIF to "Young Serif",
    FontChoice.JURA to "Jura",
    FontChoice.POIRET_ONE to "Poiret One",
    FontChoice.JETBRAINS_MONO to "JetBrains Mono",
    FontChoice.PIXELIFY to "Pixelify Sans",
    FontChoice.BIG_SHOULDERS to "Big Shoulders",
)

fun iconStyleOptions(l: Launcher) = listOf(
    IconStyle.ORIGINAL to l.string(R.string.style_original),
    IconStyle.MONO to l.string(R.string.style_mono),
    IconStyle.THEMED to l.string(R.string.style_themed),
    IconStyle.CIRCLE to l.string(R.string.style_circle),
)

@Composable
private fun FontPreview(l: Launcher, choice: FontChoice) {
    val moon = LocalMoon.current
    Column(
        Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(moon.surface).padding(14.dp),
    ) {
        Text("21:30", color = moon.text, fontSize = 30.sp, fontFamily = app.mooncat.launcher.ui.fontFamily(choice))
        Text(l.string(R.string.fonts_sample), color = moon.textMuted, fontSize = 16.sp, fontFamily = app.mooncat.launcher.ui.fontFamily(choice))
    }
}

fun themeName(l: Launcher, t: app.mooncat.launcher.core.ThemeSpec): String = when (t.id) {
    Themes.LUNAR_ID -> l.string(R.string.theme_lunar)
    Themes.LIGHT_ID -> l.string(R.string.theme_light)
    Themes.AMOLED_ID -> l.string(R.string.theme_amoled)
    "midnight" -> l.string(R.string.theme_midnight)
    "forest" -> l.string(R.string.theme_forest)
    "wine" -> l.string(R.string.theme_wine)
    "graphite" -> l.string(R.string.theme_graphite)
    "sand" -> l.string(R.string.theme_sand)
    "lavender" -> l.string(R.string.theme_lavender)
    "mint" -> l.string(R.string.theme_mint)
    "paper" -> l.string(R.string.theme_paper)
    "sunset" -> l.string(R.string.theme_sunset)
    "ocean" -> l.string(R.string.theme_ocean)
    "neon" -> l.string(R.string.theme_neon)
    "sakura" -> l.string(R.string.theme_sakura)
    "transparent" -> l.string(R.string.theme_transparent)
    else -> t.name
}

// ------------------------------------------------------------------------ drawer

@Composable
private fun DrawerSettings(l: Launcher) {
    val s by l.store.settings.collectAsState()
    val apps by l.apps.apps.collectAsState()
    fun update(f: (Settings) -> Settings) = l.store.updateSettings(f)
    val styles = iconStyleOptions(l)
    ScreenScaffold(l.string(R.string.settings_drawer), onBack = { l.back() }) {
        item {
            ChoiceRow(
                l.string(R.string.drawer_view),
                listOf(DrawerView.LIST to l.string(R.string.drawer_view_list), DrawerView.GRID to l.string(R.string.drawer_view_grid)),
                s.drawerView,
            ) { v -> update { it.copy(drawerView = v) } }
        }
        item { SwitchRow(l.string(R.string.drawer_auto_keyboard), checked = s.drawerAutoKeyboard) { v -> update { it.copy(drawerAutoKeyboard = v) } } }
        item { SwitchRow(l.string(R.string.drawer_see_through), l.string(R.string.drawer_see_through_summary), s.drawerSeeThrough) { v -> update { it.copy(drawerSeeThrough = v) } } }
        if (s.drawerSeeThrough) {
            item { SliderRow(l.string(R.string.drawer_dim), s.drawerDim, Settings.WALLPAPER_DIM, label = { "$it %" }) { v -> update { it.copy(drawerDim = v) } } }
        }
        item { SwitchRow(l.string(R.string.drawer_auto_open), l.string(R.string.drawer_auto_open_summary), s.drawerAutoOpen) { v -> update { it.copy(drawerAutoOpen = v) } } }
        item { SwitchRow(l.string(R.string.drawer_show_recents), l.string(R.string.drawer_show_recents_summary), s.showRecents) { v -> update { it.copy(showRecents = v) } } }
        item { ClickRow(l.string(R.string.drawer_clear_recents)) { l.store.clearRecents(); l.toast(R.string.done_cleared) } }
        item {
            val packs = remember { l.app.iconPacks.installed() }
            val options = listOf<Pair<String?, String>>(null to l.string(R.string.icon_pack_none)) + packs.map { it.pkg to it.label }
            ChoiceRow(l.string(R.string.icon_pack), options, s.iconPack) { pkg ->
                l.icons.clear()
                update { it.copy(iconPack = pkg) }
            }
        }
        item { InfoText(l.string(if (remember { l.app.iconPacks.installed() }.isEmpty()) R.string.icon_pack_none_installed else R.string.icon_pack_info)) }
        item { ClickRow(l.string(R.string.categories_manage)) { l.go(Route.CATEGORIES) } }

        item { SectionHeader(l.string(R.string.drawer_section_grid)) }
        item { GridPreview(l, s, apps.take(s.gridColumns * 2)) }
        item { SliderRow(l.string(R.string.drawer_grid_columns), s.gridColumns, Settings.GRID_COLUMNS) { v -> update { it.copy(gridColumns = v) } } }
        item { SwitchRow(l.string(R.string.drawer_grid_labels), l.string(R.string.drawer_grid_labels_summary), s.gridShowLabels) { v -> update { it.copy(gridShowLabels = v) } } }
        item { SliderRow(l.string(R.string.drawer_icon_size), s.gridIconSize, Settings.GRID_ICON, label = { "$it dp" }) { v -> update { it.copy(gridIconSize = v) } } }
        item { SliderRow(l.string(R.string.drawer_label_size), s.gridTextSize, Settings.GRID_TEXT, label = { "$it sp" }) { v -> update { it.copy(gridTextSize = v) } } }
        item { ChoiceRow(l.string(R.string.drawer_icon_style), styles, s.iconStyle) { v -> update { it.copy(iconStyle = v) } } }

        item { SectionHeader(l.string(R.string.drawer_section_list)) }
        item { SliderRow(l.string(R.string.appearance_text_size), s.listTextSize, Settings.LIST_TEXT, label = { "$it sp" }) { v -> update { it.copy(listTextSize = v) } } }
        item { SwitchRow(l.string(R.string.drawer_list_icons), checked = s.listShowIcons) { v -> update { it.copy(listShowIcons = v) } } }
    }
}

/** Live preview of the grid with the current columns, icon size, style and labels. */
@Composable
private fun GridPreview(l: Launcher, s: Settings, sample: List<app.mooncat.launcher.data.AppEntry>) {
    val moon = LocalMoon.current
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(moon.surface)
            .padding(8.dp),
    ) {
        sample.chunked(s.gridColumns).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { e ->
                    Column(Modifier.weight(1f).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(e, s.iconStyle, s.gridIconSize.dp)
                        if (s.gridShowLabels) {
                            Text(l.labelOf(e), color = moon.text, fontSize = s.gridTextSize.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(s.gridColumns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

// ------------------------------------------------------------------------ pages

@Composable
private fun PagesSettings(l: Launcher) {
    val layout by l.store.layout.collectAsState()
    val moon = LocalMoon.current
    var rename by remember { mutableStateOf<Int?>(null) }
    var delete by remember { mutableStateOf<Int?>(null) }
    fun pageName(i: Int) = layout.pages[i].name.ifBlank { l.string(R.string.pages_default_name, i + 1) }
    val targets = buildList {
        add(HomeLayout.WIDGETS_PAGE to l.string(R.string.widgets_title))
        layout.pages.indices.forEach { add(it to pageName(it)) }
    }
    ScreenScaffold(
        l.string(R.string.settings_pages),
        onBack = { l.back() },
        action = if (layout.pages.size < HomeLayout.MAX_PAGES) l.string(R.string.pages_add) to {
            l.layout { LayoutOps.addPage(it, Ids.new("p"), "") }
            Unit
        } else null,
    ) {
        item { ChoiceRow(l.string(R.string.pages_home_key), targets, layout.homeTarget) { t -> l.layout { LayoutOps.setHomeTarget(it, t) } } }
        item { InfoText(l.string(R.string.pages_info)) }
        items(layout.pages.size) { i ->
            val page = layout.pages[i]
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                ClickRow(pageName(i), l.string(R.string.pages_item_count, LayoutOps.flatten(page.items).size)) { rename = i }
                ChoiceRow(l.string(R.string.home_page_icon_mode), iconModeOptions(l, inherit = true), page.iconMode) { m ->
                    l.layout { LayoutOps.updatePage(it, i) { p -> p.copy(iconMode = m) } }
                }
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { l.layout { LayoutOps.movePage(it, i, -1) } }, enabled = i > 0) { Text("↑ " + l.string(R.string.action_move_up), color = moon.accent) }
                    TextButton(onClick = { l.layout { LayoutOps.movePage(it, i, 1) } }, enabled = i < layout.pages.lastIndex) { Text("↓ " + l.string(R.string.action_move_down), color = moon.accent) }
                    TextButton(onClick = { delete = i }, enabled = layout.pages.size > 1) { Text(l.string(R.string.action_delete), color = moon.textMuted) }
                }
            }
        }
    }
    rename?.let { i ->
        TextInputDialog(l.string(R.string.home_rename_page), layout.pages.getOrNull(i)?.name ?: "", l.string(R.string.label_name), onDismiss = { rename = null }) { name ->
            rename = null
            l.layout { LayoutOps.updatePage(it, i) { p -> p.copy(name = name.trim()) } }
        }
    }
    delete?.let { i ->
        ConfirmDialog(
            l.string(R.string.pages_delete_title), l.string(R.string.pages_delete_text), l.string(R.string.action_delete),
            onDismiss = { delete = null },
        ) { l.layout { LayoutOps.removePage(it, i) } }
    }
}

// ------------------------------------------------------------------------ gestures

@Composable
private fun GestureSettings(l: Launcher) {
    val s by l.store.settings.collectAsState()
    val apps by l.apps.apps.collectAsState()
    // Slot whose app is being chosen, and the gesture setter to apply once chosen.
    var choosing by remember { mutableStateOf<String?>(null) }
    val options = listOf(
        GestureAction.NONE to l.string(R.string.gesture_none),
        GestureAction.OPEN_APP to l.string(R.string.gesture_open_app),
        GestureAction.DRAWER to l.string(R.string.gesture_drawer),
        GestureAction.NOTIFICATIONS to l.string(R.string.gesture_notifications),
        GestureAction.WIDGETS to l.string(R.string.gesture_widgets),
        GestureAction.PRODUCTIVITY to l.string(R.string.gesture_productivity),
        GestureAction.SEARCH to l.string(R.string.gesture_search),
        GestureAction.LOCK_SCREEN to l.string(R.string.gesture_lock),
        GestureAction.SETTINGS to l.string(R.string.gesture_settings),
    )
    fun appName(slot: String): String? = s.shortcutApps[slot]?.let { id -> apps.firstOrNull { it.id == id }?.let { l.labelOf(it) } }
    fun setGesture(slot: String, a: GestureAction) = l.store.updateSettings {
        when (slot) {
            ShortcutSlot.UP -> it.copy(gestureUp = a)
            ShortcutSlot.DOWN -> it.copy(gestureDown = a)
            ShortcutSlot.DOUBLE_TAP -> it.copy(gestureDoubleTap = a)
            ShortcutSlot.TWO_UP -> it.copy(gestureTwoUp = a)
            ShortcutSlot.TWO_DOWN -> it.copy(gestureTwoDown = a)
            else -> it
        }
    }

    val pick: (String, GestureAction) -> Unit = { slot, a ->
        if (a == GestureAction.OPEN_APP) {
            choosing = slot
        } else {
            setGesture(slot, a)
        }
    }

    ScreenScaffold(l.string(R.string.settings_gestures), onBack = { l.back() }) {
        item { SectionHeader(l.string(R.string.gesture_section_one)) }
        item { GestureRow(l, R.string.gesture_swipe_up, s.gestureUp, appName(ShortcutSlot.UP), options) { a -> pick(ShortcutSlot.UP, a) } }
        item { GestureRow(l, R.string.gesture_swipe_down, s.gestureDown, appName(ShortcutSlot.DOWN), options) { a -> pick(ShortcutSlot.DOWN, a) } }
        item { GestureRow(l, R.string.gesture_double_tap, s.gestureDoubleTap, appName(ShortcutSlot.DOUBLE_TAP), options) { a -> pick(ShortcutSlot.DOUBLE_TAP, a) } }
        item { SectionHeader(l.string(R.string.gesture_section_two)) }
        item { GestureRow(l, R.string.gesture_two_up, s.gestureTwoUp, appName(ShortcutSlot.TWO_UP), options) { a -> pick(ShortcutSlot.TWO_UP, a) } }
        item { GestureRow(l, R.string.gesture_two_down, s.gestureTwoDown, appName(ShortcutSlot.TWO_DOWN), options) { a -> pick(ShortcutSlot.TWO_DOWN, a) } }
        item { SectionHeader(l.string(R.string.gesture_section_taps)) }
        item {
            TapRow(l, R.string.gesture_clock_tap, appName(ShortcutSlot.CLOCK), R.string.gesture_clock_default) { custom ->
                if (custom) {
                    choosing = ShortcutSlot.CLOCK
                } else {
                    l.store.updateSettings { it.copy(shortcutApps = it.shortcutApps - ShortcutSlot.CLOCK) }
                }
            }
        }
        item {
            TapRow(l, R.string.gesture_date_tap, appName(ShortcutSlot.DATE), R.string.gesture_date_default) { custom ->
                if (custom) {
                    choosing = ShortcutSlot.DATE
                } else {
                    l.store.updateSettings { it.copy(shortcutApps = it.shortcutApps - ShortcutSlot.DATE) }
                }
            }
        }
        item { InfoText(l.string(R.string.gesture_info)) }
        if (!MoonAccessibilityService.isEnabled) item { InfoText(l.string(R.string.lock_needs_accessibility)) }
    }

    choosing?.let { slot ->
        AppChooserDialog(
            l.string(R.string.gesture_choose_app),
            apps.filter { it.id !in s.hiddenApps },
            onDismiss = { choosing = null },
        ) { entry ->
            choosing = null
            l.store.updateSettings { it.copy(shortcutApps = it.shortcutApps + (slot to entry.id)) }
            if (slot != ShortcutSlot.CLOCK && slot != ShortcutSlot.DATE) setGesture(slot, GestureAction.OPEN_APP)
        }
    }
}

@Composable
private fun GestureRow(
    l: Launcher,
    title: Int,
    current: GestureAction,
    appName: String?,
    options: List<Pair<GestureAction, String>>,
    onPick: (GestureAction) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val label = if (current == GestureAction.OPEN_APP) {
        appName?.let { l.string(R.string.gesture_opens, it) } ?: l.string(R.string.gesture_open_app)
    } else options.firstOrNull { it.first == current }?.second ?: ""
    ClickRow(l.string(title), trailing = label) { open = true }
    if (open) {
        ChoiceDialog(l.string(title), options, current, onDismiss = { open = false }) { a ->
            open = false
            onPick(a)
        }
    }
}

/** Clock and date: their default app, or one you choose. */
@Composable
private fun TapRow(l: Launcher, title: Int, appName: String?, defaultLabel: Int, onPick: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ClickRow(l.string(title), trailing = appName ?: l.string(defaultLabel)) { open = true }
    if (open) {
        ChoiceDialog(
            l.string(title),
            listOf(false to l.string(defaultLabel), true to l.string(R.string.gesture_open_app)),
            appName != null,
            onDismiss = { open = false },
        ) { custom ->
            open = false
            onPick(custom)
        }
    }
}

// ------------------------------------------------------------------------ search

@Composable
private fun SearchSettings(l: Launcher) {
    val s by l.store.settings.collectAsState()
    val roots by l.store.fileRoots.collectAsState()
    val indexing by l.files.indexing.collectAsState()
    val hits by l.files.hits.collectAsState()
    ScreenScaffold(l.string(R.string.settings_search), onBack = { l.back() }) {
        item {
            SwitchRow(l.string(R.string.search_contacts), l.string(R.string.search_contacts_summary), s.searchContacts) { on ->
                if (!on) l.store.updateSettings { it.copy(searchContacts = false) }
                else if (l.contacts.hasPermission()) l.store.updateSettings { it.copy(searchContacts = true) }
                else l.requestContacts { granted -> if (granted) l.store.updateSettings { it.copy(searchContacts = true) } }
            }
        }
        item { SwitchRow(l.string(R.string.search_notes), checked = s.searchNotes) { v -> l.store.updateSettings { it.copy(searchNotes = v) } } }
        item { SectionHeader(l.string(R.string.files_title)) }
        item { InfoText(l.string(R.string.files_explain)) }
        item {
            SwitchRow(l.string(R.string.files_enable), checked = s.searchFiles) { v ->
                l.store.updateSettings { it.copy(searchFiles = v) }
                if (v) l.files.rebuild(roots) else l.files.clear()
            }
        }
        val usable = l.files.usableRoots(roots).toSet()
        items(roots, key = { it }) { root ->
            ClickRow(
                l.files.displayName(root),
                if (root in usable) l.string(R.string.files_folder_ok) else l.string(R.string.files_folder_needs_access),
                trailing = l.string(R.string.files_remove),
            ) {
                l.files.release(root)
                val next = roots - root
                l.store.setFileRoots(next)
                l.files.rebuild(next)
            }
        }
        item {
            ClickRow(
                l.string(R.string.files_add),
                if (indexing) l.string(R.string.files_indexing) else l.string(R.string.files_indexed, hits.size),
                enabled = roots.size < app.mooncat.launcher.core.FileWalk.MAX_ROOTS,
            ) {
                l.openTree { uri ->
                    if (uri != null && l.files.persist(uri)) {
                        val next = (roots + uri.toString()).distinct()
                        l.store.setFileRoots(next)
                        if (l.store.settings.value.searchFiles) l.files.rebuild(next)
                    } else if (uri != null) l.toast(R.string.files_cannot_use)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------ privacy

@Composable
private fun PrivacySettings(l: Launcher) {
    val s by l.store.settings.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    ScreenScaffold(l.string(R.string.settings_privacy), onBack = { l.back() }) {
        item { InfoText(l.string(R.string.privacy_intro)) }
        item {
            SwitchRow(l.string(R.string.privacy_lock_settings), l.string(R.string.privacy_lock_settings_summary), s.settingsLocked) { on ->
                Auth.confirm(l.activity, l.string(R.string.auth_settings_title)) { l.store.updateSettings { it.copy(settingsLocked = on) } }
            }
        }
        item { ClickRow(l.string(R.string.privacy_locked_apps), l.string(R.string.privacy_count, s.lockedApps.size)) { l.go(Route.LOCKED) } }
        item { ClickRow(l.string(R.string.privacy_hidden_apps), l.string(R.string.privacy_count, s.hiddenApps.size)) { l.go(Route.HIDDEN) } }
        item { ClickRow(l.string(R.string.permissions_title), l.string(R.string.permissions_summary)) { l.go(Route.PERMISSIONS) } }
        item { ClickRow(l.string(R.string.backup_title), l.string(R.string.backup_summary)) { l.go(Route.BACKUP) } }
        item {
            ClickRow(
                l.string(R.string.special_accessibility_title),
                l.string(if (MoonAccessibilityService.isEnabled) R.string.status_on else R.string.status_off),
            ) { Actions.openAccessibilitySettings(l.activity) }
        }
        item { SectionHeader(l.string(R.string.privacy_local_data)) }
        item { ClickRow(l.string(R.string.privacy_clear_all), l.string(R.string.privacy_clear_all_summary)) { confirmClear = true } }
    }
    if (confirmClear) {
        ConfirmDialog(
            l.string(R.string.privacy_clear_all), l.string(R.string.privacy_clear_all_confirm), l.string(R.string.action_delete),
            onDismiss = { confirmClear = false },
        ) {
            l.store.roots().forEach { l.files.release(it) }
            l.widgets.clearAll()
            l.store.clearAll()
            l.wallpaper.clear()
            l.files.clear()
            l.icons.clear()
            l.expandedFolders.clear()
            l.toast(R.string.privacy_cleared)
            l.closeAll()
        }
    }
}

private fun app.mooncat.launcher.data.Store.roots() = fileRoots.value

@Composable
private fun HiddenAppsScreen(l: Launcher) {
    val s by l.store.settings.collectAsState()
    val apps by l.apps.apps.collectAsState()
    var pick by remember { mutableStateOf(false) }
    val hidden = apps.filter { it.id in s.hiddenApps }
    ScreenScaffold(l.string(R.string.privacy_hidden_apps), onBack = { l.back() }, action = l.string(R.string.action_choose) to { pick = true }) {
        item { InfoText(l.string(R.string.hidden_info)) }
        if (hidden.isEmpty()) item { InfoText(l.string(R.string.list_empty)) }
        items(hidden, key = { it.id }) { e ->
            ClickRow(l.labelOf(e), trailing = l.string(R.string.hidden_show)) {
                l.store.updateSettings { it.copy(hiddenApps = it.hiddenApps - e.id) }
            }
        }
    }
    if (pick) {
        AppPickerDialog(l.string(R.string.privacy_hidden_apps), apps, s.hiddenApps, onDismiss = { pick = false }) { set ->
            pick = false
            // Keep ids of apps that are not installed right now (e.g. a disabled profile).
            val installed = apps.map { it.id }.toSet()
            l.store.updateSettings { it.copy(hiddenApps = set + it.hiddenApps.filter { id -> id !in installed }) }
        }
    }
}

@Composable
private fun LockedAppsScreen(l: Launcher) {
    val s by l.store.settings.collectAsState()
    val apps by l.apps.apps.collectAsState()
    var pick by remember { mutableStateOf(false) }
    val locked = apps.filter { it.id in s.lockedApps }
    ScreenScaffold(
        l.string(R.string.privacy_locked_apps), onBack = { l.back() },
        action = l.string(R.string.action_choose) to { Auth.confirm(l.activity, l.string(R.string.auth_settings_title)) { pick = true } },
    ) {
        item { InfoText(l.string(R.string.locked_info)) }
        if (locked.isEmpty()) item { InfoText(l.string(R.string.list_empty)) }
        items(locked, key = { it.id }) { e ->
            ClickRow(l.labelOf(e), trailing = l.string(R.string.drawer_unlock)) {
                Auth.confirm(l.activity, l.string(R.string.auth_app_title, l.labelOf(e))) {
                    l.store.updateSettings { it.copy(lockedApps = it.lockedApps - e.id) }
                }
            }
        }
    }
    if (pick) {
        AppPickerDialog(l.string(R.string.privacy_locked_apps), apps, s.lockedApps, onDismiss = { pick = false }) { set ->
            pick = false
            val installed = apps.map { it.id }.toSet()
            l.store.updateSettings { it.copy(lockedApps = set + it.lockedApps.filter { id -> id !in installed }) }
        }
    }
}

// ------------------------------------------------------------------------ categories

@Composable
private fun CategoriesScreen(l: Launcher) {
    val categories by l.store.categories.collectAsState()
    val apps by l.apps.apps.collectAsState()
    var add by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var renameFor by remember { mutableStateOf<String?>(null) }
    var pickFor by remember { mutableStateOf<String?>(null) }
    ScreenScaffold(l.string(R.string.categories_manage), onBack = { l.back() }, action = l.string(R.string.categories_add) to { add = true }) {
        item { InfoText(l.string(R.string.categories_info)) }
        if (categories.custom.isEmpty()) item { InfoText(l.string(R.string.list_empty)) }
        items(categories.custom, key = { it.id }) { c ->
            val count = categories.assignments.count { it.value == c.id }
            ClickRow(c.name, l.string(R.string.categories_app_count, count)) { menuFor = c.id }
        }
        item { SectionHeader(l.string(R.string.categories_automatic_title)) }
        items(app.mooncat.launcher.data.AppsRepository.AUTO_CATEGORIES) { key ->
            val n = apps.count { CategoryOps.categoryOf(it.id, it.autoCategory, categories) == CategoryOps.AUTO_PREFIX + key }
            ClickRow(autoCategoryLabel(l, key), l.string(R.string.categories_app_count, n), enabled = false) {}
        }
    }
    if (add) {
        TextInputDialog(l.string(R.string.categories_add), "", l.string(R.string.label_name), onDismiss = { add = false }) { name ->
            add = false
            val next = CategoryOps.addCustom(categories, newCategoryId(), name)
            if (next == null) l.toast(R.string.categories_name_taken) else l.store.setCategories(next)
        }
    }
    menuFor?.let { id ->
        val c = categories.custom.firstOrNull { it.id == id }
        if (c == null) {
            menuFor = null
        } else {
            MenuDialog(
            c.name,
            listOf(
                MenuEntry(l.string(R.string.categories_choose_apps)) { pickFor = id },
                MenuEntry(l.string(R.string.action_rename)) { renameFor = id },
                MenuEntry(l.string(R.string.action_delete)) { l.store.setCategories(CategoryOps.delete(categories, id)) },
            ),
            onDismiss = { menuFor = null },
        )
        }
    }
    renameFor?.let { id ->
        val c = categories.custom.firstOrNull { it.id == id }
        TextInputDialog(l.string(R.string.action_rename), c?.name ?: "", l.string(R.string.label_name), onDismiss = { renameFor = null }) { name ->
            renameFor = null
            val next = CategoryOps.rename(categories, id, name)
            if (next == null) l.toast(R.string.categories_name_taken) else l.store.setCategories(next)
        }
    }
    pickFor?.let { id ->
        val current = categories.assignments.filterValues { it == id }.keys
        AppPickerDialog(l.string(R.string.categories_choose_apps), apps, current, onDismiss = { pickFor = null }) { set ->
            pickFor = null
            var next = categories
            (current - set).forEach { next = CategoryOps.assign(next, it, null) }
            set.forEach { next = CategoryOps.assign(next, it, id) }
            l.store.setCategories(next)
        }
    }
}

// ------------------------------------------------------------------------ about & welcome

@Composable
fun AboutScreen(l: Launcher) {
    val moon = LocalMoon.current
    ScreenScaffold(l.string(R.string.about_title), onBack = { l.back() }) {
        item {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.mooncat_logo), contentDescription = null, modifier = Modifier.size(120.dp))
                Spacer(Modifier.height(12.dp))
                Text("Moon Cat Launcher", color = moon.text, fontSize = 24.sp)
                Text(l.string(R.string.about_version, app.mooncat.launcher.BuildConfig.VERSION_NAME), color = moon.textMuted, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Text(l.string(R.string.tagline), color = moon.accent, fontSize = 15.sp)
            }
        }
        item {
            Column(
                Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(moon.surface).padding(18.dp),
            ) {
                Text(l.string(R.string.about_quote), color = moon.text, fontSize = 15.sp)
                Spacer(Modifier.height(8.dp))
                Text(l.string(R.string.about_quote_reference), color = moon.textMuted, fontSize = 13.sp)
            }
        }
        item { SectionHeader(l.string(R.string.about_privacy)) }
        item { InfoText(l.string(R.string.about_privacy_text)) }
        item { SectionHeader(l.string(R.string.about_credits)) }
        item { InfoText(l.string(R.string.about_inspired)) }
        item { ClickRow("mLauncher", "CodeWorks Creative Hub") { Actions.openUrl(l.activity, "https://github.com/CodeWorksCreativeHub/mLauncher") } }
        item { ClickRow("Olauncher", "tanujnotes") { Actions.openUrl(l.activity, "https://github.com/tanujnotes/Olauncher") } }
        item { SectionHeader(l.string(R.string.about_license)) }
        item { ClickRow("GNU GPL v3.0", l.string(R.string.about_license_text)) { Actions.openUrl(l.activity, "https://www.gnu.org/licenses/gpl-3.0.html") } }
        item { ClickRow(l.string(R.string.about_source), "github.com/StormCatRider") { Actions.openUrl(l.activity, "https://github.com/StormCatRider") } }
    }
}

@Composable
fun WelcomeScreen(l: Launcher) {
    val moon = LocalMoon.current
    ScreenScaffold(l.string(R.string.welcome_title), onBack = { finishWelcome(l) }) {
        item {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.mooncat_logo), contentDescription = null, modifier = Modifier.size(140.dp))
                Spacer(Modifier.height(16.dp))
                Text("Moon Cat Launcher", color = moon.text, fontSize = 26.sp)
                Text(l.string(R.string.tagline), color = moon.accent, fontSize = 16.sp)
            }
        }
        item { InfoText(l.string(R.string.welcome_text)) }
        item { InfoText(l.string(R.string.welcome_permissions)) }
        item { ClickRow(l.string(R.string.settings_default_launcher), l.string(R.string.welcome_default_summary)) { Actions.requestDefaultLauncher(l.activity) } }
        item {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                Text(
                    l.string(R.string.welcome_start),
                    color = moon.onAccent,
                    fontSize = 17.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(moon.accent)
                        .clickable(role = Role.Button) { finishWelcome(l) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 32.dp, vertical = 14.dp),
                )
            }
        }
        item { InfoText(l.string(R.string.welcome_start_summary)) }
    }
}

private fun finishWelcome(l: Launcher) {
    l.store.updateSettings { it.copy(welcomeDone = true) }
    l.stack.remove(Screen.Welcome)
}

/** Reads at most [max] bytes; returns null when the file is larger or unreadable. */
fun readLimited(l: Launcher, uri: android.net.Uri, max: Int): ByteArray? = runCatching {
    l.activity.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) return@runCatching null
            out.write(buf, 0, n)
        }
        out.toByteArray()
    }
}.getOrNull()
