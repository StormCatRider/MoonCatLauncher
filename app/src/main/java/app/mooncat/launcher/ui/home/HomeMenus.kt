package app.mooncat.launcher.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mooncat.launcher.R
import app.mooncat.launcher.core.AppItem
import app.mooncat.launcher.core.FolderItem
import app.mooncat.launcher.core.FolderOpenMode
import app.mooncat.launcher.core.HomeItem
import app.mooncat.launcher.core.HomeLayout
import app.mooncat.launcher.core.IconMode
import app.mooncat.launcher.core.LayoutOps
import app.mooncat.launcher.core.MAX_NAME
import app.mooncat.launcher.system.Actions
import app.mooncat.launcher.system.Auth
import app.mooncat.launcher.ui.AppPickerDialog
import app.mooncat.launcher.ui.ChoiceDialog
import app.mooncat.launcher.ui.ChoiceRow
import app.mooncat.launcher.ui.ClickRow
import app.mooncat.launcher.ui.ConfirmDialog
import app.mooncat.launcher.ui.InfoText
import app.mooncat.launcher.ui.Launcher
import app.mooncat.launcher.ui.LocalMoon
import app.mooncat.launcher.ui.MenuDialog
import app.mooncat.launcher.ui.MenuEntry
import app.mooncat.launcher.ui.PageRequest
import app.mooncat.launcher.ui.Route
import app.mooncat.launcher.ui.Screen
import app.mooncat.launcher.ui.ScreenScaffold
import app.mooncat.launcher.ui.SectionHeader
import app.mooncat.launcher.ui.SwitchRow
import app.mooncat.launcher.ui.TextInputDialog

/** Dialogs opened from the home menus. */
sealed interface HomeDialog {
    data class AddApps(val target: LayoutOps.Target) : HomeDialog
    data class NewFolder(val target: LayoutOps.Target) : HomeDialog
    data class RenameItem(val id: String) : HomeDialog
    data class RenamePage(val index: Int) : HomeDialog
    data class ItemIconMode(val id: String) : HomeDialog
    data class AppIconMode(val appId: String) : HomeDialog
    data class PageIconMode(val index: Int) : HomeDialog
    data class MoveToPage(val id: String) : HomeDialog
    data class MoveToFolder(val id: String) : HomeDialog
    data class OpenMode(val id: String) : HomeDialog
}

fun iconModeOptions(l: Launcher, inherit: Boolean): List<Pair<IconMode?, String>> {
    val base = listOf<Pair<IconMode?, String>>(
        IconMode.TEXT to l.string(R.string.mode_text),
        IconMode.ICONS to l.string(R.string.mode_icons),
        IconMode.MONO to l.string(R.string.mode_mono),
        IconMode.ICON_ONLY to l.string(R.string.mode_icon_only),
    )
    return if (inherit) listOf<Pair<IconMode?, String>>(null to l.string(R.string.mode_inherit)) + base else base
}

fun openModeOptions(l: Launcher) = listOf(
    FolderOpenMode.INLINE to l.string(R.string.open_inline),
    FolderOpenMode.POPUP to l.string(R.string.open_popup),
    FolderOpenMode.FULLSCREEN to l.string(R.string.open_fullscreen),
)

private fun itemName(l: Launcher, item: HomeItem) = when (item) {
    is AppItem -> l.labelOf(item)
    is FolderItem -> item.name.ifBlank { l.string(R.string.folder_default_name) }
}

@Composable
fun PageMenu(l: Launcher, index: Int, onDismiss: () -> Unit, onDialog: (HomeDialog) -> Unit) {
    val layout = l.store.layout.value
    val page = layout.pages.getOrNull(index) ?: return onDismiss()
    MenuDialog(
        title = page.name.ifBlank { l.string(R.string.pages_default_name, index + 1) },
        entries = listOf(
            MenuEntry(l.string(R.string.home_add_apps)) { onDialog(HomeDialog.AddApps(LayoutOps.Target.PageEnd(index))) },
            MenuEntry(l.string(R.string.home_new_folder)) { onDialog(HomeDialog.NewFolder(LayoutOps.Target.PageEnd(index))) },
            MenuEntry(l.string(R.string.home_edit)) { l.homeEditMode = true },
            MenuEntry(l.string(R.string.dock_choose)) { l.chooseDockApps = true },
            MenuEntry(l.string(R.string.home_page_icon_mode)) { onDialog(HomeDialog.PageIconMode(index)) },
            MenuEntry(l.string(R.string.home_rename_page)) { onDialog(HomeDialog.RenamePage(index)) },
            MenuEntry(l.string(R.string.settings_pages)) { l.openSettings(Route.PAGES) },
            MenuEntry(l.string(R.string.widgets_title)) { l.pageRequest = PageRequest(HomeLayout.WIDGETS_PAGE) },
            MenuEntry(l.string(R.string.productivity_title)) { l.push(Screen.Productivity()) },
            MenuEntry(l.string(R.string.drawer_title)) { l.openDrawer() },
            MenuEntry(l.string(R.string.settings_title)) { l.openSettings() },
        ),
        onDismiss = onDismiss,
    )
}

@Composable
fun ItemMenu(l: Launcher, layout: HomeLayout, id: String, onDismiss: () -> Unit, onDialog: (HomeDialog) -> Unit) {
    val loc = LayoutOps.find(layout, id) ?: return onDismiss()
    val item = loc.item
    val parent = loc.folders.lastOrNull()
    val entries = ArrayList<MenuEntry>()
    when (item) {
        is AppItem -> {
            val entry = l.apps.find(item.app)
            if (entry != null) entries += MenuEntry(l.string(R.string.action_open)) { l.openApp(entry) }
            entries += MenuEntry(l.string(R.string.home_rename_here)) { onDialog(HomeDialog.RenameItem(id)) }
            entries += MenuEntry(l.string(R.string.home_item_icon_mode)) { onDialog(HomeDialog.ItemIconMode(id)) }
            entries += MenuEntry(l.string(R.string.home_app_icon_mode)) { onDialog(HomeDialog.AppIconMode(item.app.id)) }
            entries += MenuEntry(l.string(R.string.home_move_to_page)) { onDialog(HomeDialog.MoveToPage(id)) }
            entries += MenuEntry(l.string(R.string.home_move_to_folder)) { onDialog(HomeDialog.MoveToFolder(id)) }
            if (parent != null) entries += MenuEntry(l.string(R.string.home_take_out)) {
                l.layout { LayoutOps.move(it, id, LayoutOps.Target.After(parent.id)) }
            }
            entries += MenuEntry(l.string(R.string.dock_add)) { l.addToDock(item.app.id) }
            entries += MenuEntry(l.string(R.string.home_edit)) { l.homeEditMode = true }
            entries += MenuEntry(l.string(R.string.home_remove)) { l.layout { LayoutOps.remove(it, id) } }
            if (entry != null) entries += MenuEntry(l.string(R.string.app_info)) { Actions.appInfo(l.activity, entry) }
        }
        is FolderItem -> {
            entries += MenuEntry(l.string(R.string.action_open)) { l.openFolder(item) }
            entries += MenuEntry(l.string(R.string.folder_edit)) {
                val go = { l.push(Screen.FolderEdit(id)) }
                if (item.protected) Auth.confirm(l.activity, l.string(R.string.auth_folder_title, item.name)) { go() } else go()
            }
            entries += MenuEntry(l.string(R.string.action_rename)) { onDialog(HomeDialog.RenameItem(id)) }
            entries += MenuEntry(l.string(R.string.home_add_apps)) { onDialog(HomeDialog.AddApps(LayoutOps.Target.Into(id))) }
            entries += MenuEntry(l.string(R.string.folder_new_subfolder)) { onDialog(HomeDialog.NewFolder(LayoutOps.Target.Into(id))) }
            entries += MenuEntry(l.string(R.string.folder_open_mode)) { onDialog(HomeDialog.OpenMode(id)) }
            entries += MenuEntry(l.string(R.string.home_item_icon_mode)) { onDialog(HomeDialog.ItemIconMode(id)) }
            entries += MenuEntry(l.string(if (item.protected) R.string.folder_unprotect else R.string.folder_protect)) {
                Auth.confirm(l.activity, l.string(R.string.auth_folder_title, item.name)) {
                    l.layout { LayoutOps.update(it, id) { f -> val x = f as FolderItem; x.copy(protected = !x.protected) } }
                }
            }
            entries += MenuEntry(l.string(R.string.home_move_to_page)) { onDialog(HomeDialog.MoveToPage(id)) }
            entries += MenuEntry(l.string(R.string.home_move_to_folder)) { onDialog(HomeDialog.MoveToFolder(id)) }
            if (parent != null) entries += MenuEntry(l.string(R.string.home_take_out)) {
                l.layout { LayoutOps.move(it, id, LayoutOps.Target.After(parent.id)) }
            }
            entries += MenuEntry(l.string(R.string.folder_ungroup)) { l.layout { LayoutOps.ungroup(it, id) } }
            entries += MenuEntry(
                l.string(if (item.children.isEmpty()) R.string.folder_delete else R.string.folder_delete_not_empty),
                enabled = item.children.isEmpty(),
            ) { l.layout { LayoutOps.remove(it, id) } }
        }
    }
    MenuDialog(itemName(l, item), entries, onDismiss)
}

@Composable
fun HomeDialogHost(l: Launcher, d: HomeDialog, onDismiss: () -> Unit) {
    val layout by l.store.layout.collectAsState()
    val apps by l.apps.apps.collectAsState()
    val settings by l.store.settings.collectAsState()
    when (d) {
        is HomeDialog.AddApps -> AppPickerDialog(
            title = l.string(R.string.home_add_apps),
            apps = apps.filter { it.id !in settings.hiddenApps },
            initial = emptySet(),
            onDismiss = onDismiss,
        ) { picked -> onDismiss(); l.addAppsTo(d.target, apps.filter { it.id in picked }.map { it.id }) }

        is HomeDialog.NewFolder -> TextInputDialog(
            title = l.string(R.string.home_new_folder),
            initial = l.string(R.string.folder_default_name),
            label = l.string(R.string.label_name),
            maxLength = MAX_NAME,
            onDismiss = onDismiss,
        ) { name -> onDismiss(); l.newFolder(d.target, name) }

        is HomeDialog.RenameItem -> {
            val item = LayoutOps.find(layout, d.id)?.item ?: return onDismiss()
            TextInputDialog(
                title = l.string(R.string.action_rename),
                initial = when (item) { is AppItem -> l.labelOf(item); is FolderItem -> item.name },
                label = l.string(R.string.label_name),
                maxLength = MAX_NAME,
                onDismiss = onDismiss,
            ) { name ->
                onDismiss()
                l.layout {
                    LayoutOps.update(it, d.id) { x ->
                        when (x) {
                            is AppItem -> x.copy(label = name.trim().ifEmpty { null })
                            is FolderItem -> x.copy(name = name.trim())
                        }
                    }
                }
            }
        }

        is HomeDialog.RenamePage -> {
            val page = layout.pages.getOrNull(d.index) ?: return onDismiss()
            TextInputDialog(
                title = l.string(R.string.home_rename_page),
                initial = page.name,
                label = l.string(R.string.label_name),
                maxLength = MAX_NAME,
                onDismiss = onDismiss,
            ) { name -> onDismiss(); l.layout { LayoutOps.updatePage(it, d.index) { p -> p.copy(name = name.trim()) } } }
        }

        is HomeDialog.ItemIconMode -> {
            val item = LayoutOps.find(layout, d.id)?.item ?: return onDismiss()
            ChoiceDialog(l.string(R.string.home_item_icon_mode), iconModeOptions(l, inherit = true), item.iconMode, onDismiss) { mode ->
                onDismiss()
                l.layout {
                    LayoutOps.update(it, d.id) { x ->
                        when (x) {
                            is AppItem -> x.copy(iconMode = mode)
                            is FolderItem -> x.copy(iconMode = mode)
                        }
                    }
                }
            }
        }

        is HomeDialog.AppIconMode -> ChoiceDialog(
            l.string(R.string.home_app_icon_mode), iconModeOptions(l, inherit = true), settings.appIconModes[d.appId], onDismiss,
        ) { mode ->
            onDismiss()
            l.store.updateSettings { s ->
                s.copy(appIconModes = if (mode == null) s.appIconModes - d.appId else s.appIconModes + (d.appId to mode))
            }
        }

        is HomeDialog.PageIconMode -> {
            val page = layout.pages.getOrNull(d.index) ?: return onDismiss()
            ChoiceDialog(l.string(R.string.home_page_icon_mode), iconModeOptions(l, inherit = true), page.iconMode, onDismiss) { mode ->
                onDismiss()
                l.layout { LayoutOps.updatePage(it, d.index) { p -> p.copy(iconMode = mode) } }
            }
        }

        is HomeDialog.MoveToPage -> {
            val options = layout.pages.mapIndexed { i, p -> i to p.name.ifBlank { l.string(R.string.pages_default_name, i + 1) } }
            ChoiceDialog(l.string(R.string.home_move_to_page), options, LayoutOps.find(layout, d.id)?.page, onDismiss) { page ->
                onDismiss()
                l.layout { LayoutOps.move(it, d.id, LayoutOps.Target.PageEnd(page)) }
            }
        }

        is HomeDialog.MoveToFolder -> {
            val moving = LayoutOps.find(layout, d.id)?.item ?: return onDismiss()
            val folders = LayoutOps.allItems(layout).filterIsInstance<FolderItem>().filter { f ->
                f.id != d.id && !(moving is FolderItem && LayoutOps.isDescendant(moving, f.id))
            }
            if (folders.isEmpty()) {
                ConfirmDialog(
                    l.string(R.string.home_move_to_folder), l.string(R.string.folder_none),
                    l.string(R.string.action_ok), onDismiss, onConfirm = {},
                )
            } else {
                ChoiceDialog(
                    l.string(R.string.home_move_to_folder),
                    folders.map { f -> f.id to folderPath(layout, f) },
                    null, onDismiss,
                ) { folderId ->
                    onDismiss()
                    l.layout { LayoutOps.move(it, d.id, LayoutOps.Target.Into(folderId)) }
                }
            }
        }

        is HomeDialog.OpenMode -> {
            val folder = LayoutOps.find(layout, d.id)?.item as? FolderItem ?: return onDismiss()
            ChoiceDialog(l.string(R.string.folder_open_mode), openModeOptions(l), folder.openMode, onDismiss) { mode ->
                onDismiss()
                l.layout { LayoutOps.update(it, d.id) { x -> (x as FolderItem).copy(openMode = mode) } }
            }
        }
    }
}

/** "Weekend › Tools" for choosing a destination folder. */
private fun folderPath(layout: HomeLayout, folder: FolderItem): String {
    val loc = LayoutOps.find(layout, folder.id) ?: return folder.name
    return (loc.folders.map { it.name } + folder.name).joinToString(" › ")
}

// ---------------------------------------------------------------------------- folder editor

private data class TreeRow(val item: HomeItem, val depth: Int)

private fun rows(items: List<HomeItem>, depth: Int): List<TreeRow> =
    items.flatMap { listOf(TreeRow(it, depth)) + if (it is FolderItem) rows(it.children, depth + 1) else emptyList() }

@Composable
fun FolderEditScreen(l: Launcher, folderId: String) {
    val layout by l.store.layout.collectAsState()
    val apps by l.apps.apps.collectAsState()
    val settings by l.store.settings.collectAsState()
    val moon = LocalMoon.current
    val folder = LayoutOps.find(layout, folderId)?.item as? FolderItem
    var dialog by remember { mutableStateOf<HomeDialog?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var moveFor by remember { mutableStateOf<String?>(null) }

    if (folder == null) {
        l.back()
        return
    }

    ScreenScaffold(title = folder.name.ifBlank { l.string(R.string.folder_default_name) }, onBack = { l.back() }) {
        item { SectionHeader(l.string(R.string.folder_section_settings)) }
        item { ClickRow(l.string(R.string.action_rename), summary = folder.name) { dialog = HomeDialog.RenameItem(folderId) } }
        item {
            ChoiceRow(l.string(R.string.folder_open_mode), openModeOptions(l), folder.openMode) { mode ->
                l.layout { LayoutOps.update(it, folderId) { x -> (x as FolderItem).copy(openMode = mode) } }
            }
        }
        item {
            ChoiceRow(l.string(R.string.folder_group_icon_mode), iconModeOptions(l, inherit = true), folder.iconMode) { mode ->
                l.layout { LayoutOps.update(it, folderId) { x -> (x as FolderItem).copy(iconMode = mode) } }
            }
        }
        item {
            SwitchRow(l.string(R.string.folder_protect), l.string(R.string.folder_protect_summary), folder.protected) { on ->
                Auth.confirm(l.activity, l.string(R.string.auth_folder_title, folder.name)) {
                    l.layout { LayoutOps.update(it, folderId) { x -> (x as FolderItem).copy(protected = on) } }
                }
            }
        }
        item { SectionHeader(l.string(R.string.folder_section_content)) }
        item { ClickRow(l.string(R.string.home_add_apps)) { dialog = HomeDialog.AddApps(LayoutOps.Target.Into(folderId)) } }
        item { ClickRow(l.string(R.string.folder_new_subfolder)) { dialog = HomeDialog.NewFolder(LayoutOps.Target.Into(folderId)) } }
        val list = rows(folder.children, 0)
        if (list.isEmpty()) item { InfoText(l.string(R.string.folder_empty)) }
        items(list, key = { it.item.id }) { row ->
            val name = itemName(l, row.item) + if (row.item is FolderItem) " ›" else ""
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = (20 + row.depth * 20).dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    name, color = moon.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable(role = Role.Button) { menuFor = row.item.id }.padding(vertical = 12.dp),
                )
                TextButton(
                    onClick = { l.layout { LayoutOps.shift(it, row.item.id, -1) } },
                    modifier = Modifier.semantics { contentDescription = l.string(R.string.action_move_up) },
                ) { Text("↑", color = moon.accent, fontSize = 18.sp) }
                TextButton(
                    onClick = { l.layout { LayoutOps.shift(it, row.item.id, 1) } },
                    modifier = Modifier.semantics { contentDescription = l.string(R.string.action_move_down) },
                ) { Text("↓", color = moon.accent, fontSize = 18.sp) }
            }
        }
    }

    menuFor?.let { id ->
        val item = LayoutOps.find(layout, id)?.item
        if (item == null) {
            menuFor = null
        } else {
            MenuDialog(
            title = itemName(l, item),
            entries = listOfNotNull(
                MenuEntry(l.string(R.string.action_rename)) { dialog = HomeDialog.RenameItem(id) },
                MenuEntry(l.string(R.string.home_item_icon_mode)) { dialog = HomeDialog.ItemIconMode(id) },
                MenuEntry(l.string(R.string.folder_move_within)) { moveFor = id },
                (item as? FolderItem)?.let { MenuEntry(l.string(R.string.folder_open_mode)) { dialog = HomeDialog.OpenMode(id) } },
                (item as? FolderItem)?.let { MenuEntry(l.string(R.string.home_add_apps)) { dialog = HomeDialog.AddApps(LayoutOps.Target.Into(id)) } },
                MenuEntry(l.string(R.string.home_take_out_folder)) { l.layout { LayoutOps.move(it, id, LayoutOps.Target.After(folderId)) } },
                MenuEntry(
                    l.string(if (item is FolderItem && item.children.isNotEmpty()) R.string.folder_delete_not_empty else R.string.home_remove),
                    enabled = !(item is FolderItem && item.children.isNotEmpty()),
                ) { l.layout { LayoutOps.remove(it, id) } },
            ),
            onDismiss = { menuFor = null },
        )
        }
    }

    // Move an element to this folder or any of its subfolders.
    moveFor?.let { id ->
        val moving = LayoutOps.find(layout, id)?.item
        val destinations = listOf(folder) + LayoutOps.flatten(folder.children).filterIsInstance<FolderItem>()
        val options = destinations
            .filter { it.id != id && !(moving is FolderItem && LayoutOps.isDescendant(moving, it.id)) }
            .map { it.id to folderPath(layout, it) }
        ChoiceDialog(l.string(R.string.folder_move_within), options, null, onDismiss = { moveFor = null }) { dest ->
            moveFor = null
            l.layout { LayoutOps.move(it, id, LayoutOps.Target.Into(dest)) }
        }
    }

    dialog?.let { HomeDialogHost(l, it, onDismiss = { dialog = null }) }
}
