package app.mooncat.launcher.core

/**
 * Pure, immutable operations on the home layout. Every function returns a new layout
 * or null when the operation is not allowed (unknown id, cycle, non-empty folder...).
 */
object LayoutOps {

    sealed class Target {
        /** Append to the end of a folder. */
        data class Into(val folderId: String) : Target()
        /** Insert right before another item, in whatever container it is. */
        data class Before(val itemId: String) : Target()
        /** Insert right after another item. */
        data class After(val itemId: String) : Target()
        /** Append to the end of a page. */
        data class PageEnd(val page: Int) : Target()
    }

    data class Location(val page: Int, val folders: List<FolderItem>, val item: HomeItem)

    // ------------------------------------------------------------------ queries

    fun find(layout: HomeLayout, itemId: String): Location? {
        layout.pages.forEachIndexed { pi, page ->
            findIn(page.items, itemId, emptyList())?.let { (path, item) -> return Location(pi, path, item) }
        }
        return null
    }

    private fun findIn(items: List<HomeItem>, id: String, path: List<FolderItem>): Pair<List<FolderItem>, HomeItem>? {
        for (item in items) {
            if (item.id == id) return path to item
            if (item is FolderItem) findIn(item.children, id, path + item)?.let { return it }
        }
        return null
    }

    fun flatten(items: List<HomeItem>): List<HomeItem> =
        items.flatMap { if (it is FolderItem) listOf(it) + flatten(it.children) else listOf(it) }

    fun allItems(layout: HomeLayout): List<HomeItem> = layout.pages.flatMap { flatten(it.items) }

    fun isDescendant(folder: FolderItem, id: String): Boolean =
        folder.children.any { it.id == id || (it is FolderItem && isDescendant(it, id)) }

    /** Precedence: item, app, nearest folder, page, global. */
    fun resolveIconMode(
        layout: HomeLayout,
        itemId: String,
        appModes: Map<String, IconMode>,
        global: IconMode,
    ): IconMode {
        val loc = find(layout, itemId) ?: return global
        loc.item.iconMode?.let { return it }
        val item = loc.item
        if (item is AppItem) appModes[item.app.id]?.let { return it }
        loc.folders.asReversed().firstNotNullOfOrNull { it.iconMode }?.let { return it }
        layout.pages.getOrNull(loc.page)?.iconMode?.let { return it }
        return global
    }

    /** The outermost protected folder that contains this item, if any. */
    fun protectedAncestor(layout: HomeLayout, itemId: String): FolderItem? {
        val loc = find(layout, itemId) ?: return null
        return loc.folders.firstOrNull { it.protected }
    }

    fun validate(layout: HomeLayout) {
        require(layout.pages.isNotEmpty()) { "no pages" }
        require(layout.pages.size <= HomeLayout.MAX_PAGES) { "too many pages" }
        require(layout.homeTarget == HomeLayout.WIDGETS_PAGE || layout.homeTarget in layout.pages.indices) { "home target" }
        val ids = HashSet<String>()
        layout.pages.forEach { require(ids.add("page:" + it.id)) { "duplicate page id" } }
        var count = 0
        fun walk(items: List<HomeItem>, depth: Int) {
            require(depth <= HomeLayout.MAX_DEPTH) { "too deep" }
            for (item in items) {
                count++
                require(count <= HomeLayout.MAX_ITEMS) { "too many items" }
                require(ids.add(item.id)) { "duplicate id ${item.id}" }
                if (item is FolderItem) walk(item.children, depth + 1)
            }
        }
        layout.pages.forEach { walk(it.items, 1) }
        require(layout.dock.size <= HomeLayout.MAX_DOCK) { "dock full" }
        layout.dock.forEach { require(ids.add(it.id)) { "duplicate id ${it.id}" } }
    }

    fun isValid(layout: HomeLayout): Boolean = runCatching { validate(layout) }.isSuccess

    // --------------------------------------------------------------- mutations

    fun addItem(layout: HomeLayout, item: HomeItem, target: Target): HomeLayout? {
        if (find(layout, item.id) != null) return null
        return insert(layout, item, target)?.takeIf { isValid(it) }
    }

    fun update(layout: HomeLayout, itemId: String, transform: (HomeItem) -> HomeItem): HomeLayout? {
        if (find(layout, itemId) == null) return null
        fun map(items: List<HomeItem>): List<HomeItem> = items.map { item ->
            val updated = if (item.id == itemId) transform(item) else item
            if (updated is FolderItem) updated.copy(children = map(updated.children)) else updated
        }
        val result = layout.copy(pages = layout.pages.map { it.copy(items = map(it.items)) })
        return result.takeIf { isValid(it) }
    }

    /** Removes an item. A folder with content is only removed when [allowNonEmpty]. */
    fun remove(layout: HomeLayout, itemId: String, allowNonEmpty: Boolean = false): HomeLayout? {
        val loc = find(layout, itemId) ?: return null
        val item = loc.item
        if (item is FolderItem && item.children.isNotEmpty() && !allowNonEmpty) return null
        return detach(layout, itemId).first
    }

    /** Removes a folder but keeps its content in its place. */
    fun ungroup(layout: HomeLayout, folderId: String): HomeLayout? {
        val folder = find(layout, folderId)?.item as? FolderItem ?: return null
        fun map(items: List<HomeItem>): List<HomeItem> = items.flatMap { item ->
            when {
                item.id == folderId -> folder.children
                item is FolderItem -> listOf(item.copy(children = map(item.children)))
                else -> listOf(item)
            }
        }
        return layout.copy(pages = layout.pages.map { it.copy(items = map(it.items)) })
    }

    fun move(layout: HomeLayout, itemId: String, target: Target): HomeLayout? {
        val loc = find(layout, itemId) ?: return null
        val moving = loc.item
        // Reject cycles and no-op targets.
        when (target) {
            is Target.Into -> {
                if (target.folderId == itemId) return null
                if (moving is FolderItem && isDescendant(moving, target.folderId)) return null
                if (find(layout, target.folderId)?.item !is FolderItem) return null
            }
            is Target.Before -> {
                if (target.itemId == itemId) return null
                if (moving is FolderItem && isDescendant(moving, target.itemId)) return null
                if (find(layout, target.itemId) == null) return null
            }
            is Target.After -> {
                if (target.itemId == itemId) return null
                if (moving is FolderItem && isDescendant(moving, target.itemId)) return null
                if (find(layout, target.itemId) == null) return null
            }
            is Target.PageEnd -> if (target.page !in layout.pages.indices) return null
        }
        val (without, removed) = detach(layout, itemId)
        if (removed == null) return null
        return insert(without, removed, target)?.takeIf { isValid(it) }
    }

    /**
     * Drag [draggedId] onto [targetId]: dropping on a folder moves it inside; dropping on an
     * app creates a new folder at the target's position holding both.
     */
    fun dropOnto(layout: HomeLayout, draggedId: String, targetId: String, newFolderId: String, newFolderName: String): HomeLayout? {
        if (draggedId == targetId) return null
        val target = find(layout, targetId)?.item ?: return null
        if (target is FolderItem) return move(layout, draggedId, Target.Into(targetId))
        val dragged = find(layout, draggedId)?.item ?: return null
        if (dragged is FolderItem && isDescendant(dragged, targetId)) return null
        val (without, removed) = detach(layout, draggedId)
        if (removed == null) return null
        val folder = FolderItem(id = newFolderId, name = newFolderName.take(MAX_NAME), children = listOf(target, removed))
        if (find(without, newFolderId) != null) return null
        fun map(items: List<HomeItem>): List<HomeItem> = items.map { item ->
            when {
                item.id == targetId -> folder
                item is FolderItem -> item.copy(children = map(item.children))
                else -> item
            }
        }
        return without.copy(pages = without.pages.map { it.copy(items = map(it.items)) }).takeIf { isValid(it) }
    }

    /** Moves an item one step up (-1) or down (+1) inside its own container. */
    fun shift(layout: HomeLayout, itemId: String, delta: Int): HomeLayout? {
        fun reorder(items: List<HomeItem>): List<HomeItem>? {
            val i = items.indexOfFirst { it.id == itemId }
            if (i >= 0) {
                val j = i + delta
                if (j !in items.indices) return null
                val list = items.toMutableList()
                val tmp = list[i]; list[i] = list[j]; list[j] = tmp
                return list
            }
            return null
        }
        fun map(items: List<HomeItem>): List<HomeItem>? {
            reorder(items)?.let { return it }
            var changed = false
            val out = items.map { item ->
                if (!changed && item is FolderItem) {
                    val inner = map(item.children)
                    if (inner != null) { changed = true; item.copy(children = inner) } else item
                } else item
            }
            return if (changed) out else null
        }
        val pages = layout.pages.toMutableList()
        for (pi in pages.indices) {
            val updated = map(pages[pi].items) ?: continue
            pages[pi] = pages[pi].copy(items = updated)
            return layout.copy(pages = pages)
        }
        return null
    }

    // ------------------------------------------------------------------- pages

    fun addPage(layout: HomeLayout, id: String, name: String): HomeLayout? {
        if (layout.pages.size >= HomeLayout.MAX_PAGES || layout.pages.any { it.id == id }) return null
        return layout.copy(pages = layout.pages + HomePage(id = id, name = name.take(MAX_NAME)))
    }

    /** Removes a page; its items move to the previous (or next) page. The last page stays. */
    fun removePage(layout: HomeLayout, index: Int): HomeLayout? {
        if (layout.pages.size <= 1 || index !in layout.pages.indices) return null
        val removed = layout.pages[index]
        val pages = layout.pages.toMutableList()
        pages.removeAt(index)
        val dest = (index - 1).coerceAtLeast(0)
        pages[dest] = pages[dest].copy(items = pages[dest].items + removed.items)
        val target = when {
            layout.homeTarget == HomeLayout.WIDGETS_PAGE -> HomeLayout.WIDGETS_PAGE
            layout.homeTarget == index -> dest
            layout.homeTarget > index -> layout.homeTarget - 1
            else -> layout.homeTarget
        }
        return layout.copy(pages = pages, homeTarget = target)
    }

    fun movePage(layout: HomeLayout, index: Int, delta: Int): HomeLayout? {
        val j = index + delta
        if (index !in layout.pages.indices || j !in layout.pages.indices) return null
        val pages = layout.pages.toMutableList()
        val tmp = pages[index]; pages[index] = pages[j]; pages[j] = tmp
        val target = when (layout.homeTarget) {
            index -> j
            j -> index
            else -> layout.homeTarget
        }
        return layout.copy(pages = pages, homeTarget = target)
    }

    fun updatePage(layout: HomeLayout, index: Int, transform: (HomePage) -> HomePage): HomeLayout? {
        if (index !in layout.pages.indices) return null
        val pages = layout.pages.toMutableList()
        pages[index] = transform(pages[index]).let { it.copy(name = it.name.take(MAX_NAME), id = pages[index].id) }
        return layout.copy(pages = pages)
    }

    fun setHomeTarget(layout: HomeLayout, target: Int): HomeLayout? =
        if (target == HomeLayout.WIDGETS_PAGE || target in layout.pages.indices) layout.copy(homeTarget = target) else null

    // -------------------------------------------------------------------- dock

    fun dockAdd(layout: HomeLayout, item: AppItem): HomeLayout? {
        if (layout.dock.size >= HomeLayout.MAX_DOCK || layout.dock.any { it.app == item.app }) return null
        return layout.copy(dock = layout.dock + item).takeIf { isValid(it) }
    }

    fun dockRemove(layout: HomeLayout, id: String): HomeLayout? =
        if (layout.dock.none { it.id == id }) null else layout.copy(dock = layout.dock.filterNot { it.id == id })

    fun dockShift(layout: HomeLayout, id: String, delta: Int): HomeLayout? {
        val i = layout.dock.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in layout.dock.indices) return null
        val list = layout.dock.toMutableList()
        val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        return layout.copy(dock = list)
    }

    /**
     * Replaces the dock with [apps] (in that order, max [HomeLayout.MAX_DOCK]), keeping the
     * existing entries for apps that stay so their ids do not change.
     */
    fun dockSet(layout: HomeLayout, apps: List<AppKey>, newId: () -> String): HomeLayout? {
        val unique = apps.distinct().take(HomeLayout.MAX_DOCK)
        val items = unique.map { key -> layout.dock.firstOrNull { it.app == key } ?: AppItem(newId(), key) }
        return layout.copy(dock = items).takeIf { isValid(it) }
    }

    // ---------------------------------------------------------------- helpers

    private fun detach(layout: HomeLayout, itemId: String): Pair<HomeLayout, HomeItem?> {
        var removed: HomeItem? = null
        fun strip(items: List<HomeItem>): List<HomeItem> = items.mapNotNull { item ->
            when {
                item.id == itemId -> { removed = item; null }
                item is FolderItem -> item.copy(children = strip(item.children))
                else -> item
            }
        }
        val pages = layout.pages.map { it.copy(items = strip(it.items)) }
        return layout.copy(pages = pages) to removed
    }

    private fun insert(layout: HomeLayout, item: HomeItem, target: Target): HomeLayout? {
        var done = false
        fun place(items: List<HomeItem>): List<HomeItem> {
            val out = ArrayList<HomeItem>(items.size + 1)
            for (it in items) {
                if (!done && target is Target.Before && it.id == target.itemId) { out.add(item); done = true }
                val current = if (it is FolderItem) {
                    if (!done && target is Target.Into && it.id == target.folderId) {
                        done = true
                        it.copy(children = it.children + item)
                    } else it.copy(children = place(it.children))
                } else it
                out.add(current)
                if (!done && target is Target.After && it.id == target.itemId) { out.add(item); done = true }
            }
            return out
        }
        val pages = layout.pages.mapIndexed { pi, page ->
            if (target is Target.PageEnd) {
                if (pi == target.page) { done = true; page.copy(items = page.items + item) } else page
            } else page.copy(items = place(page.items))
        }
        return if (done) layout.copy(pages = pages) else null
    }
}
