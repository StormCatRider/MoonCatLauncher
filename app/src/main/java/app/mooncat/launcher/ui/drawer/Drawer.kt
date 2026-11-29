@file:OptIn(ExperimentalFoundationApi::class)

package app.mooncat.launcher.ui.drawer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mooncat.launcher.R
import app.mooncat.launcher.core.CategoryOps
import app.mooncat.launcher.core.DrawerView
import app.mooncat.launcher.core.Ids
import app.mooncat.launcher.core.LayoutOps
import app.mooncat.launcher.core.Note
import app.mooncat.launcher.core.SearchText
import app.mooncat.launcher.core.Settings
import app.mooncat.launcher.core.TaskItem
import app.mooncat.launcher.data.AppEntry
import app.mooncat.launcher.data.AppsRepository
import app.mooncat.launcher.data.ContactHit
import app.mooncat.launcher.data.FileHit
import app.mooncat.launcher.system.Actions
import app.mooncat.launcher.system.Auth
import app.mooncat.launcher.ui.AppIcon
import app.mooncat.launcher.ui.ChoiceDialog
import app.mooncat.launcher.ui.Launcher
import app.mooncat.launcher.ui.LocalMoon
import app.mooncat.launcher.ui.LocalDrawerFont
import app.mooncat.launcher.ui.homeShadow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import app.mooncat.launcher.ui.MenuDialog
import app.mooncat.launcher.ui.MenuEntry
import app.mooncat.launcher.ui.Route
import app.mooncat.launcher.ui.Screen
import app.mooncat.launcher.ui.TextInputDialog
import app.mooncat.launcher.ui.blockTouches
import kotlinx.coroutines.launch

fun autoCategoryLabel(l: Launcher, key: String): String = l.string(
    when (key) {
        "GAME" -> R.string.cat_game
        "AUDIO" -> R.string.cat_audio
        "VIDEO" -> R.string.cat_video
        "IMAGE" -> R.string.cat_image
        "SOCIAL" -> R.string.cat_social
        "NEWS" -> R.string.cat_news
        "MAPS" -> R.string.cat_maps
        "PRODUCTIVITY" -> R.string.cat_productivity
        "ACCESSIBILITY" -> R.string.cat_accessibility
        else -> R.string.cat_other
    }
)

@Composable
fun DrawerScreen(l: Launcher, seeThrough: Boolean = false) {
    val settings by l.store.settings.collectAsState()
    val allApps by l.apps.apps.collectAsState()
    val categories by l.store.categories.collectAsState()
    val notes by l.store.notes.collectAsState()
    val tasks by l.store.tasks.collectAsState()
    val fileHits by l.files.hits.collectAsState()
    val recents by l.store.recents.collectAsState()
    val font = LocalDrawerFont.current
    val moon = LocalMoon.current
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(CategoryOps.ALL) }
    var categoryPicker by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    var showLocal by remember { mutableStateOf(false) }
    var contactHits by remember { mutableStateOf<List<ContactHit>>(emptyList()) }
    val focus = remember { FocusRequester() }

    val visibleApps = remember(allApps, settings.hiddenApps) { allApps.filter { it.id !in settings.hiddenApps } }
    val inCategory = remember(visibleApps, category, categories) {
        if (category == CategoryOps.ALL) visibleApps
        else visibleApps.filter { CategoryOps.categoryOf(it.id, it.autoCategory, categories) == category }
    }
    val results = remember(inCategory, query, settings.renamedApps) { SearchText.filter(inCategory, query) { l.labelOf(it) } }

    val longQuery = SearchText.normalize(query).length >= 2
    val noteHits: List<Note> = if (longQuery && settings.searchNotes) notes.filter { SearchText.score(it.text, query) > 0 } else emptyList()
    val taskHits: List<TaskItem> = if (longQuery && settings.searchNotes) tasks.filter { SearchText.score(it.text, query) > 0 } else emptyList()
    val files: List<FileHit> = if (longQuery && settings.searchFiles) SearchText.filter(fileHits, query) { it.name }.take(20) else emptyList()

    LaunchedEffect(query, settings.searchContacts) {
        contactHits = if (longQuery && settings.searchContacts) l.contacts.search(query) else emptyList()
    }
    // Open the app as soon as the search leaves only one.
    LaunchedEffect(results, query) {
        if (settings.drawerAutoOpen && query.isNotBlank() && results.size == 1) {
            val only = results.first()
            query = ""
            keyboard?.hide()
            l.openApp(only)
        }
    }
    LaunchedEffect(Unit) {
        if (settings.drawerAutoKeyboard) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }

    // Pulling down at the top of the list closes the drawer.
    val closeThreshold = with(density) { 96.dp.toPx() }
    val hideThreshold = with(density) { 24.dp.toPx() }
    val closer = remember {
        object : NestedScrollConnection {
            var acc = 0f
            var down = 0f

            // Scrolling down to see more apps hides the keyboard so it does not cover them.
            // Tapping the search box brings it back.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f) {
                    down -= available.y
                    if (down > hideThreshold) {
                        down = 0f
                        keyboard?.hide()
                        focusManager.clearFocus()
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f) {
                    acc += available.y
                    if (acc > closeThreshold) { acc = 0f; keyboard?.hide(); l.back() }
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity { acc = 0f; down = 0f; return Velocity.Zero }
        }
    }

    val drawerText = if (seeThrough) {
        androidx.compose.material.LocalTextStyle.current.copy(
            shadow = moon.homeShadow(),
            fontWeight = if (moon.homeBold) androidx.compose.ui.text.font.FontWeight.Bold else null,
        )
    } else androidx.compose.material.LocalTextStyle.current
    // Over the wallpaper the drawer uses the home text color, like home itself.
    val drawerMoon = if (seeThrough) moon.copy(text = moon.homeText, textMuted = moon.homeTextMuted) else moon
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material.LocalTextStyle provides drawerText,
        LocalMoon provides drawerMoon,
    ) {
    Column(
        Modifier
            .fillMaxSize()
            .blockTouches()
            .then(if (seeThrough) Modifier else Modifier.background(moon.screen))
            .systemBarsPadding()
            .imePadding(),
    ) {
        // Search box
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(moon.surface)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                if (query.isEmpty()) Text(l.string(R.string.search_hint), color = moon.textMuted, fontSize = 17.sp, fontFamily = font)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = moon.text, fontSize = 17.sp, fontFamily = font),
                    cursorBrush = SolidColor(moon.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        // Only local results; nothing opens a store or the web without asking.
                        results.firstOrNull()?.let { l.openApp(it) }
                    }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                        .semantics { contentDescription = l.string(R.string.search_hint) },
                )
            }
            if (query.isNotEmpty()) {
                TextButton(onClick = { query = "" }, modifier = Modifier.semantics { contentDescription = l.string(R.string.action_clear) }) {
                    Text("✕", color = moon.textMuted, fontSize = 18.sp)
                }
            }
        }

        // Category and view
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val categoryLabel = when {
                category == CategoryOps.ALL -> l.string(R.string.drawer_all_apps)
                category.startsWith(CategoryOps.CUSTOM_PREFIX) ->
                    categories.custom.firstOrNull { CategoryOps.CUSTOM_PREFIX + it.id == category }?.name ?: l.string(R.string.drawer_all_apps)
                else -> autoCategoryLabel(l, category.removePrefix(CategoryOps.AUTO_PREFIX))
            }
            TextButton(onClick = { categoryPicker = true }) {
                Text("$categoryLabel ▾", color = moon.accent, fontSize = 15.sp)
            }
            Spacer(Modifier.weight(1f))
            val toGrid = settings.drawerView == DrawerView.LIST
            TextButton(
                onClick = { l.store.updateSettings { it.copy(drawerView = if (toGrid) DrawerView.GRID else DrawerView.LIST) } },
                modifier = Modifier.semantics { contentDescription = l.string(if (toGrid) R.string.drawer_show_grid else R.string.drawer_show_list) },
            ) { Text(if (toGrid) "▦" else "☰", color = moon.textMuted, fontSize = 20.sp) }
        }

        val extras: @Composable () -> Unit = {
            Column {
                if (query.isEmpty() && settings.showRecents) {
                    val recentApps = recents.mapNotNull { id -> visibleApps.firstOrNull { it.id == id } }
                    if (recentApps.isNotEmpty()) RecentsRow(l, recentApps, settings) { keyboard?.hide(); l.openApp(it) }
                }
                if (query.isNotBlank()) {
                    ResultRow("🔍  " + l.string(R.string.search_web, query.trim())) { Actions.webSearch(l.activity, query.trim()) }
                }
                contactHits.forEach { c -> ResultRow("👤  " + c.name) { Actions.openContact(l.activity, c.uri) } }
                val localCount = noteHits.size + taskHits.size
                if (localCount > 0) {
                    ResultRow("📝  " + l.string(R.string.search_local_count, localCount) + if (showLocal) " ▾" else " ›") { showLocal = !showLocal }
                    if (showLocal) {
                        noteHits.forEach { n -> ResultRow("     " + n.text.lineSequence().first().take(80)) { l.push(Screen.Productivity(0)) } }
                        taskHits.forEach { t -> ResultRow("     ☐ " + t.text.take(80)) { l.push(Screen.Productivity(1)) } }
                    }
                }
                files.forEach { f -> ResultRow("📄  " + f.name) { Actions.openFile(l.activity, f.uri) } }
            }
        }

        val onOpen: (AppEntry) -> Unit = { keyboard?.hide(); l.openApp(it) }
        val onMenu: (AppEntry) -> Unit = { menuFor = it }

        Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(closer)) {
            if (settings.drawerView == DrawerView.GRID) {
                AppGrid(l, results, settings, extras, onOpen, onMenu)
            } else {
                AppList(l, results, settings, extras, onOpen, onMenu, showIndex = query.isEmpty())
            }
        }
    }

    }
    if (categoryPicker) {
        val counts = visibleApps.groupingBy { CategoryOps.categoryOf(it.id, it.autoCategory, categories) }.eachCount()
        val options = buildList {
            add(CategoryOps.ALL to "${l.string(R.string.drawer_all_apps)} (${visibleApps.size})")
            categories.custom.forEach { c ->
                val k = CategoryOps.CUSTOM_PREFIX + c.id
                add(k to "${c.name} (${counts[k] ?: 0})")
            }
            AppsRepository.AUTO_CATEGORIES.forEach { a ->
                val k = CategoryOps.AUTO_PREFIX + a
                val n = counts[k] ?: 0
                if (n > 0) add(k to "${autoCategoryLabel(l, a)} ($n)")
            }
            add(MANAGE to "⚙  " + l.string(R.string.categories_manage))
        }
        ChoiceDialog(l.string(R.string.drawer_category), options, category, onDismiss = { categoryPicker = false }) {
            categoryPicker = false
            if (it == MANAGE) {
                l.openSettings(Route.CATEGORIES)
            } else {
                category = it
            }
        }
    }

    menuFor?.let { entry -> AppMenu(l, entry, onDismiss = { menuFor = null }) }
}

private const val MANAGE = "__manage__"

/** Last apps opened from Moon Cat, as icons. */
@Composable
private fun RecentsRow(l: Launcher, apps: List<AppEntry>, settings: Settings, onOpen: (AppEntry) -> Unit) {
    val moon = LocalMoon.current
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(l.string(R.string.drawer_recents), color = moon.textMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 24.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            apps.forEach { e ->
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { onOpen(e) }
                        .semantics { contentDescription = l.labelOf(e) },
                    contentAlignment = Alignment.Center,
                ) { AppIcon(e, settings.iconStyle, 40.dp) }
            }
        }
    }
}

@Composable
private fun ResultRow(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = LocalMoon.current.text,
        fontSize = 16.sp,
        fontFamily = LocalDrawerFont.current,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
    )
}

@Composable
private fun AppList(
    l: Launcher,
    apps: List<AppEntry>,
    settings: Settings,
    extras: @Composable () -> Unit,
    onOpen: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
    showIndex: Boolean,
) {
    val moon = LocalMoon.current
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val letters = remember(apps) { apps.map { l.labelOf(it).firstOrNull()?.uppercaseChar()?.let { c -> if (c.isLetter()) c else '#' } ?: '#' } }
    Row(Modifier.fillMaxSize()) {
        LazyColumn(state = state, modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { extras() }
            items(apps, key = { it.id }) { entry ->
                val label = l.labelOf(entry)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .combinedClickable(role = Role.Button, onClick = { onOpen(entry) }, onLongClick = { onMenu(entry) })
                        .semantics(mergeDescendants = true) { contentDescription = label + workSuffix(l, entry) }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (settings.listShowIcons) {
                        AppIcon(entry, settings.iconStyle, (settings.listTextSize * 1.6f).dp)
                        Spacer(Modifier.width(14.dp))
                    }
                    Text(label, color = moon.text, fontSize = settings.listTextSize.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = LocalDrawerFont.current)
                    if (entry.isWorkProfile) Text("  ·  " + l.string(R.string.drawer_work), color = moon.textMuted, fontSize = 12.sp)
                }
            }
        }
        // A–Z index
        if (showIndex && apps.size > 20) {
            val distinct = letters.distinct()
            Column(
                Modifier.padding(end = 4.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                distinct.forEach { c ->
                    Text(
                        c.toString(),
                        color = moon.textMuted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clickable(role = Role.Button) {
                                val index = letters.indexOf(c)
                                if (index >= 0) scope.launch { state.scrollToItem(index + 1) }
                            }
                            .padding(horizontal = 8.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AppGrid(
    l: Launcher,
    apps: List<AppEntry>,
    settings: Settings,
    extras: @Composable () -> Unit,
    onOpen: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
) {
    val moon = LocalMoon.current
    val state = rememberLazyGridState()
    LazyVerticalGrid(
        columns = GridCells.Fixed(settings.gridColumns),
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 24.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { extras() }
        items(apps, key = { it.id }) { entry ->
            val label = l.labelOf(entry)
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(role = Role.Button, onClick = { onOpen(entry) }, onLongClick = { onMenu(entry) })
                    .semantics(mergeDescendants = true) { contentDescription = label + workSuffix(l, entry) }
                    .padding(vertical = 8.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AppIcon(entry, settings.iconStyle, settings.gridIconSize.dp)
                if (settings.gridShowLabels) {
                    Text(
                        label,
                        color = moon.text,
                        fontSize = settings.gridTextSize.sp,
                        fontFamily = LocalDrawerFont.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

private fun workSuffix(l: Launcher, entry: AppEntry) = if (entry.isWorkProfile) ", " + l.string(R.string.drawer_work) else ""

/** Long-press menu for an app; shown as a dialog so it works the same in list and grid. */
@Composable
fun AppMenu(l: Launcher, entry: AppEntry, onDismiss: () -> Unit) {
    val settings by l.store.settings.collectAsState()
    val categories by l.store.categories.collectAsState()
    val focus by l.store.focus.collectAsState()
    val layout by l.store.layout.collectAsState()
    var rename by remember { mutableStateOf(false) }
    var pickPage by remember { mutableStateOf(false) }
    var pickCategory by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(true) }
    val label = l.labelOf(entry)
    val locked = entry.id in settings.lockedApps
    val paused = entry.id in focus.apps

    if (menuOpen) {
        MenuDialog(
            title = label,
            entries = listOf(
                MenuEntry(l.string(R.string.action_open)) { l.openApp(entry); onDismiss() },
                MenuEntry(l.string(R.string.drawer_add_home)) { pickPage = true },
                MenuEntry(l.string(R.string.dock_add)) { l.addToDock(entry.id); onDismiss() },
                MenuEntry(l.string(R.string.action_rename)) { rename = true },
                MenuEntry(l.string(R.string.drawer_set_category)) { pickCategory = true },
                MenuEntry(l.string(R.string.drawer_hide)) {
                    l.store.updateSettings { it.copy(hiddenApps = it.hiddenApps + entry.id) }; onDismiss()
                },
                MenuEntry(l.string(if (locked) R.string.drawer_unlock else R.string.drawer_lock)) {
                    Auth.confirm(l.activity, l.string(R.string.auth_app_title, label)) {
                        l.store.updateSettings { s -> s.copy(lockedApps = if (locked) s.lockedApps - entry.id else s.lockedApps + entry.id) }
                    }
                    onDismiss()
                },
                MenuEntry(l.string(if (paused) R.string.focus_unpause_app else R.string.focus_pause_app)) {
                    l.store.setFocus(focus.copy(apps = if (paused) focus.apps - entry.id else focus.apps + entry.id)); onDismiss()
                },
                MenuEntry(l.string(R.string.app_info)) { Actions.appInfo(l.activity, entry); onDismiss() },
                MenuEntry(l.string(R.string.app_uninstall)) { Actions.uninstall(l.activity, entry); onDismiss() },
            ),
            // MenuDialog runs the entry first, then closes; sub-dialogs keep the menu flow alive.
            onDismiss = { menuOpen = false; if (!rename && !pickPage && !pickCategory) onDismiss() },
        )
    }

    if (rename) {
        TextInputDialog(
            title = l.string(R.string.action_rename),
            initial = label,
            label = l.string(R.string.label_name),
            onDismiss = { rename = false; onDismiss() },
        ) { name ->
            val clean = name.trim()
            l.store.updateSettings { s ->
                s.copy(renamedApps = if (clean.isEmpty() || clean == entry.label) s.renamedApps - entry.id else s.renamedApps + (entry.id to clean))
            }
            rename = false; onDismiss()
        }
    }

    if (pickPage) {
        val options = layout.pages.mapIndexed { i, p -> i to p.name.ifBlank { l.string(R.string.pages_default_name, i + 1) } }
        ChoiceDialog(l.string(R.string.drawer_add_home), options, null, onDismiss = { pickPage = false; onDismiss() }) { page ->
            l.addAppsTo(LayoutOps.Target.PageEnd(page), listOf(entry.id))
            l.toast(R.string.drawer_added_home)
            pickPage = false; onDismiss()
        }
    }

    if (pickCategory) {
        val options = buildList<Pair<String?, String>> {
            add(null to l.string(R.string.categories_automatic, autoCategoryLabel(l, entry.autoCategory)))
            categories.custom.forEach { add(it.id to it.name) }
        }
        ChoiceDialog(l.string(R.string.drawer_set_category), options, categories.assignments[entry.id], onDismiss = { pickCategory = false; onDismiss() }) { id ->
            l.store.setCategories(CategoryOps.assign(categories, entry.id, id))
            pickCategory = false; onDismiss()
        }
    }
}

/** Used by settings to create categories from the drawer flow. */
fun newCategoryId() = Ids.new("c")
