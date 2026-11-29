package app.mooncat.launcher.ui

import android.graphics.Rect
import android.net.Uri
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.mooncat.launcher.MoonCatApp
import app.mooncat.launcher.R
import app.mooncat.launcher.core.AppItem
import app.mooncat.launcher.core.AppKey
import app.mooncat.launcher.core.DailyText
import app.mooncat.launcher.core.Focus
import app.mooncat.launcher.core.FolderItem
import app.mooncat.launcher.core.FolderOpenMode
import app.mooncat.launcher.core.GestureAction
import app.mooncat.launcher.core.HomeLayout
import app.mooncat.launcher.core.Ids
import app.mooncat.launcher.core.LayoutOps
import app.mooncat.launcher.data.AppEntry
import app.mooncat.launcher.system.Actions
import app.mooncat.launcher.system.Auth
import app.mooncat.launcher.system.WidgetController
import java.time.LocalDate
import java.time.LocalTime

val LocalLauncher = staticCompositionLocalOf<Launcher> { error("Launcher not provided") }

enum class Route {
    MAIN, APPEARANCE, DRAWER, PAGES, GESTURES, SEARCH, PRIVACY, THEMES, PERMISSIONS, BACKUP,
    HIDDEN, LOCKED, CATEGORIES, ABOUT,
}

sealed interface Screen {
    data object Home : Screen
    data object Drawer : Screen
    data object Welcome : Screen
    data class Settings(val route: Route) : Screen
    data class Productivity(val tab: Int = 0) : Screen
    data class FolderEdit(val folderId: String) : Screen
    data class ThemeEdit(val themeId: String) : Screen
}

/** A request for the home pager to show a page. [nonce] makes repeated requests distinct. */
data class PageRequest(val target: Int, val nonce: Long = System.nanoTime())

/** UI controller: navigation, app launching rules and shared actions. */
class Launcher(val activity: MainActivity, val app: MoonCatApp) {

    val store = app.store
    val apps = app.apps
    val icons = app.icons
    val contacts = app.contacts
    val files = app.files
    val wallpaper = app.wallpaper
    val widgets = WidgetController(activity, store)

    val stack = mutableStateListOf<Screen>(Screen.Home).apply {
        if (!store.settings.value.welcomeDone) add(Screen.Welcome)
    }
    val screen: Screen get() = stack.last()

    var pageRequest by mutableStateOf<PageRequest?>(null)
    var focusPrompt by mutableStateOf<AppEntry?>(null)
    var homeEditMode by mutableStateOf(false)
    var chooseDockApps by mutableStateOf(false)

    /** Inline-open folders on home, and the folder shown in a popup or full screen. */
    val expandedFolders = mutableStateListOf<String>()
    var dialogFolder by mutableStateOf<String?>(null)

    // ------------------------------------------------------------- navigation

    fun push(s: Screen) { stack.add(s) }

    /** Returns false when already at home (launchers do not close on Back). */
    fun back(): Boolean {
        if (homeEditMode && stack.size == 1) { homeEditMode = false; return true }
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun closeAll() {
        while (stack.size > 1 && stack.last() != Screen.Welcome) stack.removeAt(stack.lastIndex)
        dialogFolder = null
        homeEditMode = false
    }

    /** Home key: close overlays and show the chosen page. */
    fun onHomePressed() {
        closeAll()
        pageRequest = PageRequest(store.layout.value.homeTarget)
    }

    fun onStop() {
        // Protected folders close when leaving the launcher.
        val layout = store.layout.value
        val protectedIds = LayoutOps.allItems(layout).filter { it is FolderItem && it.protected }.map { it.id }.toSet()
        expandedFolders.removeAll { id -> id in protectedIds || (LayoutOps.protectedAncestor(layout, id) != null) }
        if (dialogFolder != null) dialogFolder = null
    }

    fun openSettings(route: Route = Route.MAIN) {
        if (store.settings.value.settingsLocked) {
            Auth.confirm(activity, activity.getString(R.string.auth_settings_title)) { push(Screen.Settings(route)) }
        } else push(Screen.Settings(route))
    }

    fun openDrawer() { if (screen != Screen.Drawer) push(Screen.Drawer) }

    /** Runs a gesture; [slot] says which app to open for [GestureAction.OPEN_APP]. */
    fun runGesture(action: GestureAction, slot: String? = null) {
        when (action) {
            GestureAction.OPEN_APP -> if (slot == null || !openShortcut(slot)) toast(R.string.shortcut_no_app)
            GestureAction.NONE -> Unit
            GestureAction.DRAWER -> openDrawer()
            GestureAction.SEARCH -> openDrawer()
            GestureAction.NOTIFICATIONS -> Actions.expandNotifications(activity)
            GestureAction.WIDGETS -> pageRequest = PageRequest(HomeLayout.WIDGETS_PAGE)
            GestureAction.PRODUCTIVITY -> push(Screen.Productivity())
            GestureAction.LOCK_SCREEN -> Actions.lockScreen(activity)
            GestureAction.SETTINGS -> openSettings()
        }
    }

    // ------------------------------------------------------------- apps

    fun labelOf(entry: AppEntry): String = store.settings.value.renamedApps[entry.id] ?: entry.label

    fun labelOf(item: AppItem): String =
        item.label ?: apps.find(item.app)?.let { labelOf(it) } ?: item.app.pkg

    /** Locked apps ask for the screen lock; apps paused by focus mode ask first. */
    fun openApp(entry: AppEntry, bounds: Rect? = null) {
        val proceed: () -> Unit = {
            if (pausedByFocus(entry)) {
                focusPrompt = entry
            } else {
                launchNow(entry, bounds)
            }
        }
        if (entry.id in store.settings.value.lockedApps) {
            Auth.confirm(activity, activity.getString(R.string.auth_app_title, labelOf(entry))) { proceed() }
        } else proceed()
    }

    fun launchNow(entry: AppEntry, bounds: Rect? = null) {
        focusPrompt = null
        if (Actions.launch(activity, entry, bounds)) {
            store.pushRecent(entry.id)
            if (screen == Screen.Drawer) back()
        }
    }

    /** Opens the app assigned to a shortcut slot. False when none is set or it is gone. */
    fun openShortcut(slot: String): Boolean {
        val id = store.settings.value.shortcutApps[slot] ?: return false
        val entry = apps.find(id) ?: return false
        openApp(entry)
        return true
    }

    fun pomodoroWorkRunning(): Boolean {
        val p = store.pomodoro.value
        return p.running(System.currentTimeMillis()) && !p.isBreak
    }

    private fun pausedByFocus(entry: AppEntry): Boolean {
        val now = LocalTime.now()
        return Focus.shouldPause(
            store.focus.value, entry.id, LocalDate.now().dayOfWeek.value,
            now.hour * 60 + now.minute, pomodoroWorkRunning(),
        )
    }

    fun focusActiveNow(): Boolean {
        val now = LocalTime.now()
        return Focus.isActive(store.focus.value, LocalDate.now().dayOfWeek.value, now.hour * 60 + now.minute, pomodoroWorkRunning())
    }

    // ------------------------------------------------------------- folders

    fun openFolder(folder: FolderItem) {
        val open: () -> Unit = {
            if (folder.openMode == FolderOpenMode.INLINE) {
                if (folder.id in expandedFolders) expandedFolders.remove(folder.id) else expandedFolders.add(folder.id)
            } else {
                dialogFolder = folder.id
            }
        }
        val alreadyOpen = folder.id in expandedFolders
        if (folder.protected && !alreadyOpen) {
            Auth.confirm(activity, activity.getString(R.string.auth_folder_title, folder.name)) { open() }
        } else open()
    }

    /** Applies a layout change, with a short notice when it is not allowed. */
    fun layout(op: (HomeLayout) -> HomeLayout?): Boolean {
        val ok = store.updateLayout(op)
        if (!ok) toast(R.string.error_layout_op)
        return ok
    }

    fun addAppsTo(target: LayoutOps.Target, appIds: Collection<String>) {
        layout { l ->
            var current: HomeLayout = l
            for (id in appIds) {
                val key = AppKey.parse(id) ?: continue
                current = LayoutOps.addItem(current, AppItem(Ids.new("a"), key), target) ?: return@layout null
            }
            current
        }
    }

    /** Adds an app to the bottom bar; tells the user when it is full or already there. */
    fun addToDock(appId: String) {
        val key = AppKey.parse(appId) ?: return
        val layout = store.layout.value
        when {
            layout.dock.any { it.app == key } -> toast(R.string.dock_already)
            layout.dock.size >= HomeLayout.MAX_DOCK -> toast(string(R.string.dock_full, HomeLayout.MAX_DOCK))
            else -> if (store.updateLayout { LayoutOps.dockAdd(it, AppItem(Ids.new("d"), key)) }) toast(R.string.dock_added)
        }
    }

    fun newFolder(target: LayoutOps.Target, name: String): String? {
        val id = Ids.new("f")
        return if (layout { LayoutOps.addItem(it, FolderItem(id, name.trim().ifEmpty { activity.getString(R.string.folder_default_name) }), target) }) id else null
    }

    // ------------------------------------------------------------- daily verse

    fun dailyVerse(): String? {
        val imported = store.importedVerses.value
        val list = imported.ifEmpty { activity.resources.getStringArray(R.array.mooncat_verses).toList() }
        val index = DailyText.indexFor(LocalDate.now().toEpochDay(), list.size)
        return if (index >= 0) list[index] else null
    }

    // ------------------------------------------------------------- system

    fun systemAnimationsOff(): Boolean =
        AndroidSettings.Global.getFloat(activity.contentResolver, AndroidSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    fun toast(res: Int) = Toast.makeText(activity, res, Toast.LENGTH_SHORT).show()
    fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()

    fun string(res: Int, vararg args: Any): String = activity.getString(res, *args)

    // File pickers and permissions are registered by the activity.
    fun createDocument(name: String, json: Boolean, onResult: (Uri?) -> Unit) = activity.createDocument(name, json, onResult)
    fun openDocument(mimeTypes: Array<String>, onResult: (Uri?) -> Unit) = activity.openDocument(mimeTypes, onResult)
    fun openTree(onResult: (Uri?) -> Unit) = activity.openTree(onResult)
    fun requestContacts(onResult: (Boolean) -> Unit) = activity.requestContacts(onResult)
}
