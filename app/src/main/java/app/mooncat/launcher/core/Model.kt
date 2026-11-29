package app.mooncat.launcher.core

/** How a home entry is drawn. */
enum class IconMode { TEXT, ICONS, MONO, ICON_ONLY }

/** Icon style for the app drawer grid and list icons. */
enum class IconStyle { ORIGINAL, MONO, THEMED, CIRCLE }

enum class DrawerView { LIST, GRID }

enum class FolderOpenMode { INLINE, POPUP, FULLSCREEN }

enum class Align { START, CENTER, END }

enum class GestureAction { NONE, DRAWER, NOTIFICATIONS, WIDGETS, PRODUCTIVITY, SEARCH, LOCK_SCREEN, SETTINGS, OPEN_APP }

/** Fonts bundled with the app (OFL), plus the system font. */
enum class FontChoice { SYSTEM, OUTFIT, WORK_SANS, LORA, YOUNG_SERIF, JURA, POIRET_ONE, JETBRAINS_MONO, PIXELIFY, BIG_SHOULDERS }

/** Places that can open a chosen app. Keys of [Settings.shortcutApps]. */
object ShortcutSlot {
    const val UP = "up"
    const val DOWN = "down"
    const val DOUBLE_TAP = "doubleTap"
    const val TWO_UP = "twoUp"
    const val TWO_DOWN = "twoDown"
    const val CLOCK = "clock"
    const val DATE = "date"
    val ALL = listOf(UP, DOWN, DOUBLE_TAP, TWO_UP, TWO_DOWN, CLOCK, DATE)
}

/** Identity of a launchable activity in a given user profile. */
data class AppKey(val pkg: String, val cls: String, val user: Long = 0) {
    val id: String get() = "$pkg/$cls#$user"

    companion object {
        fun parse(id: String): AppKey? {
            val hash = id.lastIndexOf('#')
            val slash = id.indexOf('/')
            if (hash <= 0 || slash <= 0 || slash > hash) return null
            val pkg = id.substring(0, slash)
            val cls = id.substring(slash + 1, hash)
            val user = id.substring(hash + 1).toLongOrNull() ?: return null
            if (pkg.isBlank() || cls.isBlank()) return null
            return AppKey(pkg, cls, user)
        }
    }
}

// ----------------------------------------------------------------------------
// Settings
// ----------------------------------------------------------------------------

data class Settings(
    val themeId: String = Themes.LUNAR_ID,
    // Home
    val homeIconMode: IconMode = IconMode.TEXT,
    val homeTextSize: Int = 26,
    val homeAlign: Align = Align.START,
    val showClock: Boolean = true,
    val showDate: Boolean = true,
    val showPageIndicator: Boolean = true,
    val showPageNames: Boolean = true,
    val showDailyVerse: Boolean = true,
    // Drawer
    val drawerView: DrawerView = DrawerView.LIST,
    val listTextSize: Int = 20,
    val listShowIcons: Boolean = false,
    val gridColumns: Int = 4,
    val gridShowLabels: Boolean = true,
    val gridIconSize: Int = 48,
    val gridTextSize: Int = 12,
    val iconStyle: IconStyle = IconStyle.ORIGINAL,
    val drawerAutoKeyboard: Boolean = true,
    // Gestures
    val gestureUp: GestureAction = GestureAction.DRAWER,
    val gestureDown: GestureAction = GestureAction.NOTIFICATIONS,
    val gestureDoubleTap: GestureAction = GestureAction.NONE,
    val gestureTwoUp: GestureAction = GestureAction.NONE,
    val gestureTwoDown: GestureAction = GestureAction.NONE,
    /** Slot (see [ShortcutSlot]) -> app id. Clock and date use it when set. */
    val shortcutApps: Map<String, String> = emptyMap(),
    // Wallpaper, fonts and dock
    val showWallpaper: Boolean = false,
    val wallpaperDim: Int = 30,
    /** Zoom in percent (100 = fills the screen) and position from -100 to 100 on each axis. */
    val wallpaperZoom: Int = 100,
    val wallpaperX: Int = 0,
    val wallpaperY: Int = 0,
    /** The drawer shows the wallpaper (or theme background) instead of a solid panel; home stays hidden. */
    val drawerSeeThrough: Boolean = false,
    val drawerDim: Int = 45,
    /** The widget page keeps the theme background even when the wallpaper is on. */
    val widgetsThemeBackground: Boolean = false,
    val homeFont: FontChoice = FontChoice.SYSTEM,
    /** Text color on home (ARGB), or null to follow the theme. Also used by the see-through drawer. */
    val homeTextColor: Int? = null,
    val homeTextBold: Boolean = false,
    val drawerFont: FontChoice = FontChoice.SYSTEM,
    val showDock: Boolean = true,
    val dockIconSize: Int = 44,
    val dockIconStyle: IconStyle = IconStyle.ORIGINAL,
    // Drawer extras
    val drawerAutoOpen: Boolean = true,
    val showRecents: Boolean = true,
    /** Package of the icon pack in use, or null for the apps' own icons. */
    val iconPack: String? = null,
    // Accessibility
    val reduceMotion: Boolean = false,
    // Privacy
    val settingsLocked: Boolean = false,
    val hiddenApps: Set<String> = emptySet(),
    val lockedApps: Set<String> = emptySet(),
    val renamedApps: Map<String, String> = emptyMap(),
    val appIconModes: Map<String, IconMode> = emptyMap(),
    // Search
    val searchContacts: Boolean = false,
    val searchNotes: Boolean = true,
    val searchFiles: Boolean = true,
    // Misc
    val welcomeDone: Boolean = false,
    val widgetNoticeAccepted: Boolean = false,
    val pomodoroWork: Int = 25,
    val pomodoroBreak: Int = 5,
) {
    fun clamped(): Settings = copy(
        homeTextSize = homeTextSize.coerceIn(HOME_TEXT.first, HOME_TEXT.last),
        listTextSize = listTextSize.coerceIn(LIST_TEXT.first, LIST_TEXT.last),
        gridColumns = gridColumns.coerceIn(GRID_COLUMNS.first, GRID_COLUMNS.last),
        gridIconSize = gridIconSize.coerceIn(GRID_ICON.first, GRID_ICON.last),
        gridTextSize = gridTextSize.coerceIn(GRID_TEXT.first, GRID_TEXT.last),
        pomodoroWork = pomodoroWork.coerceIn(POMODORO.first, POMODORO.last),
        pomodoroBreak = pomodoroBreak.coerceIn(POMODORO.first, POMODORO.last),
        wallpaperDim = wallpaperDim.coerceIn(WALLPAPER_DIM.first, WALLPAPER_DIM.last),
        wallpaperZoom = wallpaperZoom.coerceIn(WALLPAPER_ZOOM.first, WALLPAPER_ZOOM.last),
        wallpaperX = wallpaperX.coerceIn(WALLPAPER_POS.first, WALLPAPER_POS.last),
        wallpaperY = wallpaperY.coerceIn(WALLPAPER_POS.first, WALLPAPER_POS.last),
        drawerDim = drawerDim.coerceIn(WALLPAPER_DIM.first, WALLPAPER_DIM.last),
        dockIconSize = dockIconSize.coerceIn(DOCK_ICON.first, DOCK_ICON.last),
        shortcutApps = shortcutApps.filterKeys { it in ShortcutSlot.ALL },
    )

    fun toJson(): Map<String, Any?> = linkedMapOf(
        "themeId" to themeId,
        "homeIconMode" to homeIconMode.name,
        "homeTextSize" to homeTextSize,
        "homeAlign" to homeAlign.name,
        "showClock" to showClock,
        "showDate" to showDate,
        "showPageIndicator" to showPageIndicator,
        "showPageNames" to showPageNames,
        "showDailyVerse" to showDailyVerse,
        "drawerView" to drawerView.name,
        "listTextSize" to listTextSize,
        "listShowIcons" to listShowIcons,
        "gridColumns" to gridColumns,
        "gridShowLabels" to gridShowLabels,
        "gridIconSize" to gridIconSize,
        "gridTextSize" to gridTextSize,
        "iconStyle" to iconStyle.name,
        "drawerAutoKeyboard" to drawerAutoKeyboard,
        "gestureUp" to gestureUp.name,
        "gestureDown" to gestureDown.name,
        "gestureDoubleTap" to gestureDoubleTap.name,
        "gestureTwoUp" to gestureTwoUp.name,
        "gestureTwoDown" to gestureTwoDown.name,
        "shortcutApps" to shortcutApps,
        "showWallpaper" to showWallpaper,
        "wallpaperDim" to wallpaperDim,
        "wallpaperZoom" to wallpaperZoom,
        "wallpaperX" to wallpaperX,
        "wallpaperY" to wallpaperY,
        "drawerSeeThrough" to drawerSeeThrough,
        "drawerDim" to drawerDim,
        "widgetsThemeBackground" to widgetsThemeBackground,
        "homeFont" to homeFont.name,
        "homeTextColor" to homeTextColor?.let { Themes.formatColor(it) },
        "homeTextBold" to homeTextBold,
        "drawerFont" to drawerFont.name,
        "showDock" to showDock,
        "dockIconSize" to dockIconSize,
        "dockIconStyle" to dockIconStyle.name,
        "drawerAutoOpen" to drawerAutoOpen,
        "showRecents" to showRecents,
        "iconPack" to iconPack,
        "reduceMotion" to reduceMotion,
        "settingsLocked" to settingsLocked,
        "hiddenApps" to hiddenApps.sorted(),
        "lockedApps" to lockedApps.sorted(),
        "renamedApps" to renamedApps,
        "appIconModes" to appIconModes.mapValues { it.value.name },
        "searchContacts" to searchContacts,
        "searchNotes" to searchNotes,
        "searchFiles" to searchFiles,
        "welcomeDone" to welcomeDone,
        "widgetNoticeAccepted" to widgetNoticeAccepted,
        "pomodoroWork" to pomodoroWork,
        "pomodoroBreak" to pomodoroBreak,
    )

    companion object {
        val HOME_TEXT = 14..44
        val LIST_TEXT = 12..32
        val GRID_COLUMNS = 3..12
        val GRID_ICON = 24..96
        val GRID_TEXT = 8..20
        val POMODORO = 1..120
        val WALLPAPER_DIM = 0..80
        val WALLPAPER_ZOOM = 100..400
        val WALLPAPER_POS = -100..100
        val DOCK_ICON = 28..72

        fun fromJson(m: Map<String, Any?>): Settings {
            val d = Settings()
            return Settings(
                themeId = m.str("themeId") ?: d.themeId,
                homeIconMode = enumOrNull<IconMode>(m.str("homeIconMode")) ?: d.homeIconMode,
                homeTextSize = m.int("homeTextSize") ?: d.homeTextSize,
                homeAlign = enumOrNull<Align>(m.str("homeAlign")) ?: d.homeAlign,
                showClock = m.bool("showClock") ?: d.showClock,
                showDate = m.bool("showDate") ?: d.showDate,
                showPageIndicator = m.bool("showPageIndicator") ?: d.showPageIndicator,
                showPageNames = m.bool("showPageNames") ?: d.showPageNames,
                showDailyVerse = m.bool("showDailyVerse") ?: d.showDailyVerse,
                drawerView = enumOrNull<DrawerView>(m.str("drawerView")) ?: d.drawerView,
                listTextSize = m.int("listTextSize") ?: d.listTextSize,
                listShowIcons = m.bool("listShowIcons") ?: d.listShowIcons,
                gridColumns = m.int("gridColumns") ?: d.gridColumns,
                gridShowLabels = m.bool("gridShowLabels") ?: d.gridShowLabels,
                gridIconSize = m.int("gridIconSize") ?: d.gridIconSize,
                gridTextSize = m.int("gridTextSize") ?: d.gridTextSize,
                iconStyle = enumOrNull<IconStyle>(m.str("iconStyle")) ?: d.iconStyle,
                drawerAutoKeyboard = m.bool("drawerAutoKeyboard") ?: d.drawerAutoKeyboard,
                gestureUp = enumOrNull<GestureAction>(m.str("gestureUp")) ?: d.gestureUp,
                gestureDown = enumOrNull<GestureAction>(m.str("gestureDown")) ?: d.gestureDown,
                gestureDoubleTap = enumOrNull<GestureAction>(m.str("gestureDoubleTap")) ?: d.gestureDoubleTap,
                gestureTwoUp = enumOrNull<GestureAction>(m.str("gestureTwoUp")) ?: d.gestureTwoUp,
                gestureTwoDown = enumOrNull<GestureAction>(m.str("gestureTwoDown")) ?: d.gestureTwoDown,
                shortcutApps = (m.obj("shortcutApps") ?: emptyMap())
                    .mapNotNull { (k, v) -> (v as? String)?.takeIf { AppKey.parse(it) != null }?.let { k to it } }
                    .toMap(),
                showWallpaper = m.bool("showWallpaper") ?: d.showWallpaper,
                wallpaperDim = m.int("wallpaperDim") ?: d.wallpaperDim,
                wallpaperZoom = m.int("wallpaperZoom") ?: d.wallpaperZoom,
                wallpaperX = m.int("wallpaperX") ?: d.wallpaperX,
                wallpaperY = m.int("wallpaperY") ?: d.wallpaperY,
                drawerSeeThrough = m.bool("drawerSeeThrough") ?: d.drawerSeeThrough,
                drawerDim = m.int("drawerDim") ?: d.drawerDim,
                widgetsThemeBackground = m.bool("widgetsThemeBackground") ?: d.widgetsThemeBackground,
                homeFont = enumOrNull<FontChoice>(m.str("homeFont")) ?: d.homeFont,
                homeTextColor = m.str("homeTextColor")?.let { Themes.parseColor(it) },
                homeTextBold = m.bool("homeTextBold") ?: d.homeTextBold,
                drawerFont = enumOrNull<FontChoice>(m.str("drawerFont")) ?: d.drawerFont,
                showDock = m.bool("showDock") ?: d.showDock,
                dockIconSize = m.int("dockIconSize") ?: d.dockIconSize,
                dockIconStyle = enumOrNull<IconStyle>(m.str("dockIconStyle")) ?: d.dockIconStyle,
                drawerAutoOpen = m.bool("drawerAutoOpen") ?: d.drawerAutoOpen,
                showRecents = m.bool("showRecents") ?: d.showRecents,
                iconPack = m.str("iconPack")?.takeIf { it.isNotBlank() },
                reduceMotion = m.bool("reduceMotion") ?: d.reduceMotion,
                settingsLocked = m.bool("settingsLocked") ?: d.settingsLocked,
                hiddenApps = m.strList("hiddenApps").toSet(),
                lockedApps = m.strList("lockedApps").toSet(),
                renamedApps = (m.obj("renamedApps") ?: emptyMap())
                    .mapNotNull { (k, v) -> (v as? String)?.takeIf { it.isNotBlank() }?.let { k to it.take(MAX_NAME) } }
                    .toMap(),
                appIconModes = (m.obj("appIconModes") ?: emptyMap())
                    .mapNotNull { (k, v) -> enumOrNull<IconMode>(v as? String)?.let { k to it } }
                    .toMap(),
                searchContacts = m.bool("searchContacts") ?: d.searchContacts,
                searchNotes = m.bool("searchNotes") ?: d.searchNotes,
                searchFiles = m.bool("searchFiles") ?: d.searchFiles,
                welcomeDone = m.bool("welcomeDone") ?: d.welcomeDone,
                widgetNoticeAccepted = m.bool("widgetNoticeAccepted") ?: d.widgetNoticeAccepted,
                pomodoroWork = m.int("pomodoroWork") ?: d.pomodoroWork,
                pomodoroBreak = m.int("pomodoroBreak") ?: d.pomodoroBreak,
            ).clamped()
        }
    }
}

const val MAX_NAME = 60

// ----------------------------------------------------------------------------
// Home layout: pages, apps and nested folders
// ----------------------------------------------------------------------------

sealed class HomeItem {
    abstract val id: String
    abstract val iconMode: IconMode?
}

data class AppItem(
    override val id: String,
    val app: AppKey,
    val label: String? = null,
    override val iconMode: IconMode? = null,
) : HomeItem()

data class FolderItem(
    override val id: String,
    val name: String,
    val children: List<HomeItem> = emptyList(),
    val openMode: FolderOpenMode = FolderOpenMode.INLINE,
    override val iconMode: IconMode? = null,
    val protected: Boolean = false,
) : HomeItem()

data class HomePage(
    val id: String,
    val name: String = "",
    val items: List<HomeItem> = emptyList(),
    val iconMode: IconMode? = null,
)

/** [homeTarget]: index of the page the Home key opens, or [WIDGETS_PAGE]. */
data class HomeLayout(
    val pages: List<HomePage> = listOf(HomePage(id = "p1")),
    val homeTarget: Int = 0,
    /** Bottom bar: icons only, same on every page. */
    val dock: List<AppItem> = emptyList(),
) {
    companion object {
        const val MAX_DOCK = 6
        const val WIDGETS_PAGE = -1
        const val MAX_PAGES = 12
        const val MAX_DEPTH = 8
        const val MAX_ITEMS = 400
    }
}

object LayoutCodec {
    fun encode(layout: HomeLayout): Map<String, Any?> = linkedMapOf(
        "v" to 1,
        "homeTarget" to layout.homeTarget,
        "pages" to layout.pages.map { p ->
            linkedMapOf(
                "id" to p.id,
                "name" to p.name,
                "iconMode" to p.iconMode?.name,
                "items" to p.items.map { encodeItem(it) },
            )
        },
        "dock" to layout.dock.map { encodeItem(it) },
    )

    private fun encodeItem(item: HomeItem): Map<String, Any?> = when (item) {
        is AppItem -> linkedMapOf(
            "type" to "app",
            "id" to item.id,
            "app" to item.app.id,
            "label" to item.label,
            "iconMode" to item.iconMode?.name,
        )
        is FolderItem -> linkedMapOf(
            "type" to "folder",
            "id" to item.id,
            "name" to item.name,
            "openMode" to item.openMode.name,
            "iconMode" to item.iconMode?.name,
            "protected" to item.protected,
            "children" to item.children.map { encodeItem(it) },
        )
    }

    /** Throws [IllegalArgumentException] when the layout is not valid. */
    fun decode(m: Map<String, Any?>): HomeLayout {
        val pages = m.objList("pages").map { p ->
            HomePage(
                id = p.str("id") ?: throw IllegalArgumentException("page id"),
                name = (p.str("name") ?: "").take(MAX_NAME),
                iconMode = enumOrNull<IconMode>(p.str("iconMode")),
                items = p.objList("items").map { decodeItem(it, 1) },
            )
        }
        val finalPages = pages.ifEmpty { listOf(HomePage(id = "p1")) }
        val target = m.int("homeTarget") ?: 0
        val dock = m.objList("dock").map { decodeItem(it, 1) as? AppItem ?: throw IllegalArgumentException("dock item") }
        val layout = HomeLayout(
            pages = finalPages,
            homeTarget = if (target == HomeLayout.WIDGETS_PAGE || target in finalPages.indices) target else 0,
            dock = dock,
        )
        LayoutOps.validate(layout)
        return layout
    }

    private fun decodeItem(m: Map<String, Any?>, depth: Int): HomeItem {
        require(depth <= HomeLayout.MAX_DEPTH) { "too deep" }
        val id = m.str("id") ?: throw IllegalArgumentException("item id")
        return when (m.str("type")) {
            "app" -> AppItem(
                id = id,
                app = AppKey.parse(m.str("app") ?: "") ?: throw IllegalArgumentException("app key"),
                label = m.str("label")?.take(MAX_NAME),
                iconMode = enumOrNull<IconMode>(m.str("iconMode")),
            )
            "folder" -> FolderItem(
                id = id,
                name = (m.str("name") ?: "").take(MAX_NAME),
                openMode = enumOrNull<FolderOpenMode>(m.str("openMode")) ?: FolderOpenMode.INLINE,
                iconMode = enumOrNull<IconMode>(m.str("iconMode")),
                protected = m.bool("protected") ?: false,
                children = m.objList("children").map { decodeItem(it, depth + 1) },
            )
            else -> throw IllegalArgumentException("item type")
        }
    }
}

// ----------------------------------------------------------------------------
// Notes, tasks, categories, focus, widgets
// ----------------------------------------------------------------------------

data class Note(val id: String, val text: String, val updated: Long)

data class TaskItem(
    val id: String,
    val text: String,
    val dueEpochDay: Long? = null,
    val done: Boolean = false,
    val created: Long = 0,
)

data class CustomCategory(val id: String, val name: String)

data class Categories(
    val custom: List<CustomCategory> = emptyList(),
    /** app id -> custom category id. Apps without an entry use their automatic category. */
    val assignments: Map<String, String> = emptyMap(),
)

/** [days]: bit 0 = Monday ... bit 6 = Sunday. Minutes from midnight. */
data class FocusSchedule(val days: Int, val startMin: Int, val endMin: Int)

data class FocusConfig(
    val apps: Set<String> = emptySet(),
    val schedules: List<FocusSchedule> = emptyList(),
    val duringPomodoro: Boolean = true,
)

data class PomodoroState(val endAtMillis: Long = 0, val isBreak: Boolean = false) {
    fun running(now: Long) = endAtMillis > now
}

data class WidgetEntry(val id: Int, val heightDp: Int = 180)

object DataCodec {
    const val MAX_NOTES = 500
    const val MAX_NOTE_CHARS = 10_000
    const val MAX_TASKS = 500
    const val MAX_TASK_CHARS = 500
    const val MAX_CATEGORIES = 50

    fun notesToJson(n: List<Note>) = n.map { linkedMapOf("id" to it.id, "text" to it.text, "updated" to it.updated) }
    fun notesFromJson(l: List<Any?>): List<Note> = l.asObjects().mapNotNull { m ->
        val id = m.str("id") ?: return@mapNotNull null
        Note(id, (m.str("text") ?: "").take(MAX_NOTE_CHARS), m.long("updated") ?: 0)
    }.take(MAX_NOTES)

    fun tasksToJson(t: List<TaskItem>) = t.map {
        linkedMapOf("id" to it.id, "text" to it.text, "due" to it.dueEpochDay, "done" to it.done, "created" to it.created)
    }
    fun tasksFromJson(l: List<Any?>): List<TaskItem> = l.asObjects().mapNotNull { m ->
        val id = m.str("id") ?: return@mapNotNull null
        val text = m.str("text")?.trim()?.take(MAX_TASK_CHARS)
        if (text.isNullOrEmpty()) return@mapNotNull null
        TaskItem(id, text, m.long("due"), m.bool("done") ?: false, m.long("created") ?: 0)
    }.take(MAX_TASKS)

    fun categoriesToJson(c: Categories) = linkedMapOf(
        "custom" to c.custom.map { linkedMapOf("id" to it.id, "name" to it.name) },
        "assignments" to c.assignments,
    )
    fun categoriesFromJson(m: Map<String, Any?>): Categories {
        val custom = m.objList("custom").mapNotNull { c ->
            val id = c.str("id") ?: return@mapNotNull null
            val name = c.str("name")?.trim()?.take(MAX_NAME)
            if (name.isNullOrEmpty()) null else CustomCategory(id, name)
        }.distinctBy { it.id }.take(MAX_CATEGORIES)
        val ids = custom.map { it.id }.toSet()
        val assignments = (m.obj("assignments") ?: emptyMap())
            .mapNotNull { (k, v) -> (v as? String)?.takeIf { it in ids }?.let { k to it } }
            .toMap()
        return Categories(custom, assignments)
    }

    fun focusToJson(f: FocusConfig) = linkedMapOf(
        "apps" to f.apps.sorted(),
        "duringPomodoro" to f.duringPomodoro,
        "schedules" to f.schedules.map { linkedMapOf("days" to it.days, "start" to it.startMin, "end" to it.endMin) },
    )
    fun focusFromJson(m: Map<String, Any?>) = FocusConfig(
        apps = m.strList("apps").toSet(),
        duringPomodoro = m.bool("duringPomodoro") ?: true,
        schedules = m.objList("schedules").mapNotNull { s ->
            val sch = FocusSchedule(s.int("days") ?: 0, s.int("start") ?: -1, s.int("end") ?: -1)
            if (Focus.isValid(sch)) sch else null
        },
    )

    fun pomodoroToJson(p: PomodoroState) = linkedMapOf("endAt" to p.endAtMillis, "isBreak" to p.isBreak)
    fun pomodoroFromJson(m: Map<String, Any?>) = PomodoroState(m.long("endAt") ?: 0, m.bool("isBreak") ?: false)

    fun widgetsToJson(w: List<WidgetEntry>) = w.map { linkedMapOf("id" to it.id, "height" to it.heightDp) }
    fun widgetsFromJson(l: List<Any?>) = l.asObjects().mapNotNull { m ->
        val id = m.int("id") ?: return@mapNotNull null
        WidgetEntry(id, (m.int("height") ?: 180).coerceIn(80, 600))
    }

    @Suppress("UNCHECKED_CAST")
    private fun List<Any?>.asObjects(): List<Map<String, Any?>> = mapNotNull { it as? Map<String, Any?> }
}
