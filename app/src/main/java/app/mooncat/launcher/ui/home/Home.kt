@file:OptIn(ExperimentalFoundationApi::class)

package app.mooncat.launcher.ui.home

import android.content.Intent
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.widget.TextView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.LocalTextStyle
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.mooncat.launcher.R
import app.mooncat.launcher.core.ShortcutSlot
import app.mooncat.launcher.ui.LocalHomeFont
import app.mooncat.launcher.ui.homeShadow
import kotlin.math.abs
import app.mooncat.launcher.core.Align
import app.mooncat.launcher.core.AppItem
import app.mooncat.launcher.core.AppKey
import app.mooncat.launcher.core.FolderItem
import app.mooncat.launcher.core.HomeItem
import app.mooncat.launcher.core.HomeLayout
import app.mooncat.launcher.core.IconMode
import app.mooncat.launcher.core.IconStyle
import app.mooncat.launcher.core.Ids
import app.mooncat.launcher.core.LayoutOps
import app.mooncat.launcher.core.Settings
import app.mooncat.launcher.data.AppEntry
import app.mooncat.launcher.system.Actions
import app.mooncat.launcher.ui.AppIcon
import app.mooncat.launcher.ui.AppPickerDialog
import app.mooncat.launcher.ui.Launcher
import app.mooncat.launcher.ui.LocalLauncher
import app.mooncat.launcher.ui.LocalMoon
import app.mooncat.launcher.ui.LocalReduceMotion
import app.mooncat.launcher.ui.MenuDialog
import app.mooncat.launcher.ui.MenuEntry
import app.mooncat.launcher.ui.MoonDialog
import app.mooncat.launcher.ui.DialogTitle
import app.mooncat.launcher.ui.DialogButtons
import app.mooncat.launcher.ui.InfoText
import app.mooncat.launcher.ui.PageRequest
import app.mooncat.launcher.ui.Screen
import kotlinx.coroutines.delay
import java.util.Date
import java.util.Locale

/** Home texts: chosen font, plus a shadow when drawn over the wallpaper. */
@Composable
fun homeTextStyle(): TextStyle {
    val moon = LocalMoon.current
    return LocalTextStyle.current.copy(
        fontFamily = LocalHomeFont.current,
        shadow = moon.homeShadow(),
        fontWeight = if (moon.homeBold) FontWeight.Bold else null,
    )
}

/** Where a dragged entry lands relative to the entry under the finger. */
enum class DropZone { BEFORE, ONTO, AFTER }

/** Shared state for home drag and drop: row bounds in root coordinates. */
class HomeDragState {
    val bounds = HashMap<String, Rect>()
    var drag by mutableStateOf<DragInfoHolder?>(null)
    var hover by mutableStateOf<Pair<String, DropZone>?>(null)

    data class DragInfoHolder(val id: String, val label: String, val pos: Offset)

    fun target(layout: HomeLayout, pos: Offset, draggedId: String): Pair<String, DropZone>? {
        val dragged = LayoutOps.find(layout, draggedId)?.item
        val hit = bounds.entries.firstOrNull { (id, r) ->
            id != draggedId && r.contains(pos) && !(dragged is FolderItem && LayoutOps.isDescendant(dragged, id))
        } ?: return null
        val r = hit.value
        val f = if (r.height > 0f) (pos.y - r.top) / r.height else 0.5f
        val zone = when {
            f < 0.25f -> DropZone.BEFORE
            f > 0.75f -> DropZone.AFTER
            else -> DropZone.ONTO
        }
        return hit.key to zone
    }
}

@Composable
fun HomeScreen(l: Launcher) {
    val settings by l.store.settings.collectAsState()
    val layout by l.store.layout.collectAsState()
    val apps by l.apps.apps.collectAsState()
    val moon = LocalMoon.current
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current

    val pageCount = layout.pages.size + 1 // page 0 is the widget page
    val initial = if (layout.homeTarget == HomeLayout.WIDGETS_PAGE) 0 else layout.homeTarget + 1
    val pager = rememberPagerState(initialPage = initial.coerceIn(0, pageCount - 1)) { pageCount }

    val request = l.pageRequest
    LaunchedEffect(request) {
        val r = request ?: return@LaunchedEffect
        val index = (if (r.target == HomeLayout.WIDGETS_PAGE) 0 else r.target + 1).coerceIn(0, pageCount - 1)
        if (reduce) pager.scrollToPage(index) else pager.animateScrollToPage(index)
    }

    // Vertical swipes on home run the configured gestures. Content that cannot scroll
    // passes the whole movement to this connection.
    val threshold = with(density) { 72.dp.toPx() }
    val gestures = remember(settings.gestureUp, settings.gestureDown, l.homeEditMode) {
        object : NestedScrollConnection {
            var acc = 0f
            var fired = false
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (l.homeEditMode || l.screen != Screen.Home) return Offset.Zero
                acc += available.y
                if (!fired && acc < -threshold) { fired = true; l.runGesture(settings.gestureUp, ShortcutSlot.UP) }
                if (!fired && acc > threshold) { fired = true; l.runGesture(settings.gestureDown, ShortcutSlot.DOWN) }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                acc = 0f; fired = false
                return Velocity.Zero
            }
        }
    }

    val widgetsBackground = settings.widgetsThemeBackground && moon.overWallpaper
    val widgetsColor = moon.screen
    val drag = remember { HomeDragState() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var pageMenu by remember { mutableStateOf<Int?>(null) }
    var itemMenu by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<HomeDialog?>(null) }
    var dockMenu by remember { mutableStateOf<String?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .drawBehind {
                // Optional theme background for the widget page, fading in as it slides in.
                if (widgetsBackground) {
                    val f = (1f - abs(pager.currentPage + pager.currentPageOffsetFraction)).coerceIn(0f, 1f)
                    if (f > 0f) drawRect(widgetsColor.copy(alpha = widgetsColor.alpha * f))
                }
            }
            .systemBarsPadding()
            .nestedScroll(gestures)
            .pointerInput(settings.gestureTwoUp, settings.gestureTwoDown) {
                // Two-finger vertical swipes. Watched before the children so a two-finger
                // drag does not also scroll or move items.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var startY = Float.NaN
                    var fired = false
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2 && !l.homeEditMode && l.screen == Screen.Home) {
                            val y = pressed.map { it.position.y }.average().toFloat()
                            if (startY.isNaN()) startY = y
                            val dy = y - startY
                            if (!fired && abs(dy) > threshold) {
                                fired = true
                                if (dy < 0) l.runGesture(settings.gestureTwoUp, ShortcutSlot.TWO_UP)
                                else l.runGesture(settings.gestureTwoDown, ShortcutSlot.TWO_DOWN)
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Column(Modifier.fillMaxSize()) {
            if (l.homeEditMode) EditBar(onDone = { l.homeEditMode = false })
            ClockHeader(settings, l)
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), key = { it }) { page ->
                if (page == 0) {
                    WidgetsPage(l)
                } else {
                    val pageIndex = page - 1
                    if (pageIndex in layout.pages.indices) {
                        AppsPage(
                            l = l, layout = layout, pageIndex = pageIndex, settings = settings, apps = apps, drag = drag,
                            onItemMenu = { itemMenu = it },
                            onPageMenu = { pageMenu = pageIndex },
                        )
                    }
                }
            }
            if (settings.showPageIndicator && pageCount > 1) {
                PageIndicator(
                    current = pager.currentPage,
                    count = pageCount,
                    name = layout.pages.getOrNull(pager.currentPage - 1)?.name.takeIf { settings.showPageNames },
                    onSelect = { l.pageRequest = PageRequest(if (it == 0) HomeLayout.WIDGETS_PAGE else it - 1) },
                )
            }
            if (settings.showDock && layout.dock.isNotEmpty()) {
                Dock(l, layout, settings, apps, onMenu = { dockMenu = it })
            }
        }

        // Floating label while dragging.
        drag.drag?.let { d ->
            val p = d.pos - origin
            Text(
                d.label,
                color = moon.onAccent,
                fontSize = 16.sp,
                modifier = Modifier
                    .offset { IntOffset(p.x.toInt() - 40, p.y.toInt() - 60) }
                    .clip(RoundedCornerShape(12.dp))
                    .background(moon.accent)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }

    // Popup / full-screen folders.
    l.dialogFolder?.let { id ->
        val folder = LayoutOps.find(layout, id)?.item as? FolderItem
        if (folder == null) {
            l.dialogFolder = null
        } else {
            FolderDialog(l, folder, layout, settings, apps, onItemMenu = { itemMenu = it }, onDismiss = { l.dialogFolder = null })
        }
    }

    pageMenu?.let { index ->
        PageMenu(l, index, onDismiss = { pageMenu = null }, onDialog = { dialog = it })
    }
    itemMenu?.let { id ->
        ItemMenu(l, layout, id, onDismiss = { itemMenu = null }, onDialog = { dialog = it })
    }
    dockMenu?.let { id -> DockMenu(l, layout, id, onDismiss = { dockMenu = null }) }
    if (l.chooseDockApps) {
        val current = layout.dock.map { it.app.id }
        AppPickerDialog(
            title = l.string(R.string.dock_choose_title, HomeLayout.MAX_DOCK),
            apps = apps.filter { it.id !in settings.hiddenApps },
            initial = current.toSet(),
            onDismiss = { l.chooseDockApps = false },
        ) { picked ->
            l.chooseDockApps = false
            // Keep the current order, then add new apps in drawer order.
            val ordered = current.filter { it in picked } + apps.map { it.id }.filter { it in picked && it !in current }
            if (ordered.size > HomeLayout.MAX_DOCK) l.toast(l.string(R.string.dock_full, HomeLayout.MAX_DOCK))
            l.layout { LayoutOps.dockSet(it, ordered.mapNotNull { id -> AppKey.parse(id) }) { Ids.new("d") } }
        }
    }
    dialog?.let { d -> HomeDialogHost(l, d, onDismiss = { dialog = null }) }
}

/** Bottom bar: icons only, no background, same on every page. */
@Composable
private fun Dock(l: Launcher, layout: HomeLayout, settings: Settings, apps: List<AppEntry>, onMenu: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        layout.dock.forEach { item ->
            val entry = apps.firstOrNull { it.key == item.app }
            val label = l.labelOf(item)
            Box(
                Modifier
                    .size((settings.dockIconSize + 12).coerceAtLeast(48).dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        role = Role.Button,
                        onClick = { if (entry != null) l.openApp(entry) else onMenu(item.id) },
                        onLongClick = { onMenu(item.id) },
                    )
                    .semantics { contentDescription = if (entry == null) l.string(R.string.a11y_app_missing, label) else label },
                contentAlignment = Alignment.Center,
            ) {
                if (entry != null) AppIcon(entry, settings.dockIconStyle, settings.dockIconSize.dp)
                else Box(Modifier.size(settings.dockIconSize.dp).clip(CircleShape).background(LocalMoon.current.surface))
            }
        }
    }
}

@Composable
private fun DockMenu(l: Launcher, layout: HomeLayout, id: String, onDismiss: () -> Unit) {
    val item = layout.dock.firstOrNull { it.id == id } ?: return onDismiss()
    val entry = l.apps.find(item.app)
    MenuDialog(
        title = l.labelOf(item),
        entries = listOfNotNull(
            entry?.let { MenuEntry(l.string(R.string.action_open)) { l.openApp(it) } },
            MenuEntry(l.string(R.string.dock_move_left)) { l.layout { LayoutOps.dockShift(it, id, -1) } },
            MenuEntry(l.string(R.string.dock_move_right)) { l.layout { LayoutOps.dockShift(it, id, 1) } },
            MenuEntry(l.string(R.string.dock_remove)) { l.layout { LayoutOps.dockRemove(it, id) } },
            MenuEntry(l.string(R.string.dock_choose)) { l.chooseDockApps = true },
            entry?.let { MenuEntry(l.string(R.string.app_info)) { Actions.appInfo(l.activity, it) } },
        ),
        onDismiss = onDismiss,
    )
}

@Composable
private fun EditBar(onDone: () -> Unit) {
    val moon = LocalMoon.current
    Row(
        Modifier.fillMaxWidth().background(moon.surface).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            LocalLauncher.current.string(R.string.home_edit_hint),
            color = moon.text, fontSize = 13.sp, modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDone) { Text(LocalLauncher.current.string(R.string.action_done), color = moon.accent) }
    }
}

@Composable
private fun ClockHeader(settings: Settings, l: Launcher) {
    if (!settings.showClock && !settings.showDate && !settings.showDailyVerse) return
    val moon = LocalMoon.current
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val t = System.currentTimeMillis()
            now = t
            delay(60_000L - t % 60_000L + 50L)
        }
    }
    val align = when (settings.homeAlign) {
        Align.START -> Alignment.Start
        Align.CENTER -> Alignment.CenterHorizontally
        Align.END -> Alignment.End
    }
    val style = homeTextStyle()
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = align) {
        if (settings.showClock) {
            Text(
                DateFormat.getTimeFormat(context).format(Date(now)),
                color = moon.homeText,
                fontSize = 56.sp,
                fontWeight = if (moon.homeBold) FontWeight.Medium else FontWeight.Light,
                style = style,
                modifier = Modifier.clickable(role = Role.Button) {
                    if (!l.openShortcut(ShortcutSlot.CLOCK)) {
                        Actions.start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
            )
        }
        if (settings.showDate) {
            val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
            Text(
                DateFormat.format(pattern, now).toString(),
                color = moon.homeTextMuted,
                fontSize = 16.sp,
                style = style,
                modifier = Modifier.clickable(role = Role.Button) {
                    if (!l.openShortcut(ShortcutSlot.DATE)) Actions.openCalendarApp(context)
                },
            )
        }
        if (settings.showDailyVerse) {
            val verse = remember(now / 3_600_000L) { l.dailyVerse() }
            if (verse != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    verse,
                    color = moon.homeTextMuted,
                    fontSize = 13.sp,
                    fontStyle = FontStyle.Italic,
                    style = style,
                    textAlign = when (settings.homeAlign) { Align.START -> TextAlign.Start; Align.CENTER -> TextAlign.Center; Align.END -> TextAlign.End },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------- pages

private data class VisibleEntry(val item: HomeItem, val depth: Int, val mode: IconMode)

private fun visibleEntries(
    layout: HomeLayout,
    items: List<HomeItem>,
    depth: Int,
    expanded: List<String>,
    settings: Settings,
): List<VisibleEntry> = items.flatMap { item ->
    val mode = LayoutOps.resolveIconMode(layout, item.id, settings.appIconModes, settings.homeIconMode)
    val self = listOf(VisibleEntry(item, depth, mode))
    if (item is FolderItem && item.id in expanded) self + visibleEntries(layout, item.children, depth + 1, expanded, settings) else self
}

@Composable
private fun AppsPage(
    l: Launcher,
    layout: HomeLayout,
    pageIndex: Int,
    settings: Settings,
    apps: List<AppEntry>,
    drag: HomeDragState,
    onItemMenu: (String) -> Unit,
    onPageMenu: () -> Unit,
) {
    val page = layout.pages[pageIndex]
    val entries = visibleEntries(layout, page.items, 0, l.expandedFolders, settings)
    val moon = LocalMoon.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minHeight = maxHeight
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Empty areas: long press opens the page menu, double tap runs the gesture.
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(settings.gestureDoubleTap) {
                        detectTapGestures(
                            onDoubleTap = { l.runGesture(settings.gestureDoubleTap, ShortcutSlot.DOUBLE_TAP) },
                            onLongPress = { onPageMenu() },
                        )
                    },
            )
            Column(
                Modifier.fillMaxWidth().heightIn(min = minHeight).padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = when (settings.homeAlign) {
                    Align.START -> Alignment.Start
                    Align.CENTER -> Alignment.CenterHorizontally
                    Align.END -> Alignment.End
                },
                verticalArrangement = Arrangement.Center,
            ) {
                if (entries.isEmpty()) {
                    Text(
                        l.string(R.string.home_empty_page),
                        color = moon.homeTextMuted,
                        fontSize = 15.sp,
                        style = homeTextStyle(),
                        modifier = Modifier.clickable(role = Role.Button) { onPageMenu() }.padding(12.dp),
                    )
                }
                entries.forEach { e ->
                    key(e.item.id) {
                        EntryRow(l, layout, e.item, e.depth, e.mode, settings, apps, drag, onItemMenu)
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(
    l: Launcher,
    layout: HomeLayout,
    item: HomeItem,
    depth: Int,
    mode: IconMode,
    settings: Settings,
    apps: List<AppEntry>,
    drag: HomeDragState,
    onItemMenu: (String) -> Unit,
) {
    val moon = LocalMoon.current
    val entry = (item as? AppItem)?.let { a -> apps.firstOrNull { it.key == a.app } }
    val label = when (item) {
        is AppItem -> l.labelOf(item)
        is FolderItem -> item.name.ifBlank { l.string(R.string.folder_default_name) }
    }
    val missing = item is AppItem && entry == null
    val expanded = item is FolderItem && item.id in l.expandedFolders
    val textSize = settings.homeTextSize
    val iconSize = (textSize * 1.5f).dp
    val editMode = l.homeEditMode
    val hover = drag.hover?.takeIf { it.first == item.id }?.second
    val description = when {
        item is FolderItem -> l.string(if (expanded) R.string.a11y_folder_open else R.string.a11y_folder, label)
        missing -> l.string(R.string.a11y_app_missing, label)
        else -> label
    }

    DisposableEffect(item.id) { onDispose { drag.bounds.remove(item.id) } }

    val indent = (depth * 20).dp
    val rowModifier = Modifier
        .padding(
            start = if (settings.homeAlign == Align.START) indent else 0.dp,
            end = if (settings.homeAlign == Align.END) indent else 0.dp,
        )
        .heightIn(min = 48.dp)
        .onGloballyPositioned { drag.bounds[item.id] = it.boundsInRoot() }
        .then(
            when (hover) {
                DropZone.ONTO -> Modifier.clip(RoundedCornerShape(10.dp)).background(moon.accent.copy(alpha = 0.25f))
                DropZone.BEFORE, DropZone.AFTER -> Modifier.background(moon.accent.copy(alpha = 0.10f))
                null -> Modifier
            }
        )
        .then(
            if (editMode) {
                Modifier.pointerInput(item.id) {
                    detectDragGestures(
                        onDragStart = { off ->
                            val r = drag.bounds[item.id]
                            drag.drag = HomeDragState.DragInfoHolder(item.id, label, (r?.topLeft ?: Offset.Zero) + off)
                        },
                        onDragEnd = {
                            val d = drag.drag
                            if (d != null) {
                                val t = drag.target(l.store.layout.value, d.pos, d.id)
                                if (t != null) {
                                    when (t.second) {
                                        DropZone.BEFORE -> l.layout { LayoutOps.move(it, d.id, LayoutOps.Target.Before(t.first)) }
                                        DropZone.AFTER -> l.layout { LayoutOps.move(it, d.id, LayoutOps.Target.After(t.first)) }
                                        DropZone.ONTO -> l.layout {
                                            LayoutOps.dropOnto(it, d.id, t.first, Ids.new("f"), l.string(R.string.folder_default_name))
                                        }
                                    }
                                }
                            }
                            drag.drag = null
                            drag.hover = null
                        },
                        onDragCancel = { drag.drag = null; drag.hover = null },
                        onDrag = { change, amount ->
                            change.consume()
                            drag.drag?.let { current ->
                                val moved = current.copy(pos = current.pos + amount)
                                drag.drag = moved
                                drag.hover = drag.target(l.store.layout.value, moved.pos, moved.id)
                            }
                        },
                    )
                }
            } else {
                Modifier.combinedClickable(
                    role = Role.Button,
                    onClick = {
                        when (item) {
                            is FolderItem -> l.openFolder(item)
                            is AppItem -> if (entry != null) {
                                val r = drag.bounds[item.id]
                                l.openApp(entry, r?.let { android.graphics.Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) })
                            } else onItemMenu(item.id)
                        }
                    },
                    onLongClick = { onItemMenu(item.id) },
                )
            }
        )
        .semantics(mergeDescendants = true) { contentDescription = description }
        .padding(vertical = 6.dp)

    Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
        if (editMode) {
            Text("≡", color = moon.homeTextMuted, fontSize = (textSize * 0.8f).sp)
            Spacer(Modifier.width(10.dp))
        }
        val showIcon = mode != IconMode.TEXT
        val showText = mode != IconMode.ICON_ONLY
        if (showIcon) {
            when {
                item is FolderItem -> FolderPreview(l, item, apps, iconSize, mono = mode == IconMode.MONO)
                entry != null -> AppIcon(entry, if (mode == IconMode.MONO) IconStyle.MONO else IconStyle.ORIGINAL, iconSize)
                else -> Box(Modifier.size(iconSize).clip(CircleShape).background(moon.surface))
            }
            if (showText) Spacer(Modifier.width(14.dp))
        }
        if (showText) {
            Text(
                label + if (item is FolderItem) (if (expanded) "  ▾" else "  ›") else "",
                color = if (missing) moon.homeTextMuted else moon.homeText,
                fontSize = textSize.sp,
                style = homeTextStyle(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontStyle = if (missing) FontStyle.Italic else FontStyle.Normal,
            )
        }
        if (item is FolderItem && item.protected) {
            Spacer(Modifier.width(6.dp))
            Text("🔒", fontSize = (textSize * 0.5f).sp)
        }
    }
}

/** Up to four icons of the folder's apps in a small grid. */
@Composable
private fun FolderPreview(l: Launcher, folder: FolderItem, apps: List<AppEntry>, size: androidx.compose.ui.unit.Dp, mono: Boolean) {
    val moon = LocalMoon.current
    val inside = LayoutOps.flatten(folder.children).filterIsInstance<AppItem>()
        .mapNotNull { a -> apps.firstOrNull { it.key == a.app } }.take(4)
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(moon.surface).padding(size * 0.1f)) {
        Column {
            for (row in 0 until 2) {
                Row {
                    for (col in 0 until 2) {
                        val e = inside.getOrNull(row * 2 + col)
                        if (e != null) AppIcon(e, if (mono) IconStyle.MONO else IconStyle.ORIGINAL, size * 0.4f)
                        else Spacer(Modifier.size(size * 0.4f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PageIndicator(current: Int, count: Int, name: String?, onSelect: (Int) -> Unit) {
    val moon = LocalMoon.current
    val l = LocalLauncher.current
    val description = if (current == 0) l.string(R.string.widgets_title) else l.string(R.string.pages_position, current, count - 1)
    Column(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!name.isNullOrBlank()) Text(name, color = moon.homeTextMuted, fontSize = 13.sp, style = homeTextStyle())
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until count) {
                val selected = i == current
                Box(
                    Modifier
                        .size(28.dp)
                        .clickable(role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (selected) 9.dp else 7.dp)
                            .clip(if (i == 0) RoundedCornerShape(2.dp) else CircleShape)
                            .background(if (selected) moon.accent else moon.textMuted.copy(alpha = 0.5f)),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- folders

@Composable
private fun FolderDialog(
    l: Launcher,
    folder: FolderItem,
    layout: HomeLayout,
    settings: Settings,
    apps: List<AppEntry>,
    onItemMenu: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val full = folder.openMode == app.mooncat.launcher.core.FolderOpenMode.FULLSCREEN
    val drag = remember { HomeDragState() }
    MoonDialog(onDismiss, fullScreen = full) {
        DialogTitle(folder.name.ifBlank { l.string(R.string.folder_default_name) })
        val entries = visibleEntries(layout, folder.children, 0, l.expandedFolders, settings)
        Column(
            Modifier
                .weight(1f, fill = full)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            if (entries.isEmpty()) InfoText(l.string(R.string.folder_empty))
            entries.forEach { e ->
                key(e.item.id) {
                    EntryRow(l, layout, e.item, e.depth, e.mode, settings, apps, drag) { id -> onItemMenu(id) }
                }
            }
        }
        DialogButtons(onDismiss = onDismiss)
    }
}

// ---------------------------------------------------------------------------- widgets

@Composable
private fun WidgetsPage(l: Launcher) {
    val widgets by l.store.widgets.collectAsState()
    val moon = LocalMoon.current
    var picker by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { l.widgets.cleanUp() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(l.string(R.string.widgets_title), color = moon.text, fontSize = 20.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
            TextButton(onClick = { picker = true }) { Text(l.string(R.string.widgets_add), color = moon.accent) }
        }
        if (widgets.isEmpty()) InfoText(l.string(R.string.widgets_empty))
        widgets.forEach { w ->
            key(w.id) {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    AndroidView(
                        factory = { ctx -> l.widgets.createView(w.id) ?: TextView(ctx).apply { setText(R.string.widgets_unavailable) } },
                        modifier = Modifier.fillMaxWidth().height(w.heightDp.dp),
                    )
                    Text(
                        "⋯",
                        color = moon.textMuted,
                        fontSize = 18.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { menuFor = w.id }
                            .semantics { contentDescription = l.string(R.string.widgets_options) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }

    menuFor?.let { id ->
        val w = widgets.firstOrNull { it.id == id }
        if (w == null) {
            menuFor = null
        } else {
            MenuDialog(
            title = l.string(R.string.widgets_options),
            entries = listOf(
                MenuEntry(l.string(R.string.widgets_taller)) { l.widgets.resize(id, w.heightDp + 40) },
                MenuEntry(l.string(R.string.widgets_shorter)) { l.widgets.resize(id, w.heightDp - 40) },
                MenuEntry(l.string(R.string.action_move_up)) { l.widgets.move(id, -1) },
                MenuEntry(l.string(R.string.action_move_down)) { l.widgets.move(id, 1) },
                MenuEntry(l.string(R.string.widgets_remove)) { l.widgets.remove(id) },
            ),
            onDismiss = { menuFor = null },
        )
        }
    }

    if (picker) WidgetPicker(l, onDismiss = { picker = false })
}

/** Preview image the widget provides, or its icon when it has none. Loaded off the main thread. */
@Composable
private fun WidgetPreview(l: Launcher, p: app.mooncat.launcher.system.WidgetController.Provider) {
    val moon = LocalMoon.current
    val density = LocalDensity.current
    val maxW = with(density) { 320.dp.roundToPx() }
    val maxH = with(density) { 180.dp.roundToPx() }
    val image by produceState<ImageBitmap?>(null, p.info.provider) {
        value = withContext(Dispatchers.IO) { l.widgets.preview(p.info, maxW, maxH) }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(moon.surface)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val img = image
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = l.string(R.string.widgets_preview_of, p.label),
                modifier = Modifier.heightIn(max = 180.dp),
            )
        }
    }
}

@Composable
private fun WidgetPicker(l: Launcher, onDismiss: () -> Unit) {
    val moon = LocalMoon.current
    val providers = remember { l.widgets.providers() }
    MoonDialog(onDismiss, fullScreen = true) {
        DialogTitle(l.string(R.string.widgets_pick))
        // Privacy notice, shown every time before choosing.
        Text(
            l.string(R.string.widgets_privacy_notice),
            color = moon.text,
            fontSize = 14.sp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(moon.surface)
                .padding(12.dp),
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            providers.forEach { p ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button) {
                            onDismiss()
                            l.widgets.add(l.activity, p.info)
                        }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    WidgetPreview(l, p)
                    Spacer(Modifier.height(6.dp))
                    Text(p.label, color = moon.text, fontSize = 16.sp)
                    Text(
                        p.appLabel + " · " + l.string(R.string.widgets_size, p.cellsWide, p.cellsHigh),
                        color = moon.textMuted, fontSize = 13.sp,
                    )
                }
            }
            if (providers.isEmpty()) InfoText(l.string(R.string.widgets_none_installed))
        }
        DialogButtons(onDismiss = onDismiss)
    }
}
