package app.mooncat.launcher.core

/** Focus mode rules. It is a reminder inside the launcher, not a system-wide block. */
object Focus {
    const val MINUTES_PER_DAY = 24 * 60
    const val ALL_DAYS = 0b111_1111

    fun isValid(s: FocusSchedule): Boolean =
        s.days in 1..ALL_DAYS &&
            s.startMin in 0 until MINUTES_PER_DAY &&
            s.endMin in 0 until MINUTES_PER_DAY &&
            s.startMin != s.endMin

    private fun hasDay(days: Int, isoDay: Int) = (days shr (isoDay - 1)) and 1 == 1

    /**
     * [isoDay]: 1 = Monday ... 7 = Sunday. A schedule that crosses midnight
     * (start > end) belongs to the day it starts on.
     */
    fun scheduleActive(s: FocusSchedule, isoDay: Int, minute: Int): Boolean {
        if (!isValid(s)) return false
        return if (s.startMin < s.endMin) {
            hasDay(s.days, isoDay) && minute >= s.startMin && minute < s.endMin
        } else {
            val previous = if (isoDay == 1) 7 else isoDay - 1
            (hasDay(s.days, isoDay) && minute >= s.startMin) || (hasDay(s.days, previous) && minute < s.endMin)
        }
    }

    fun isActive(config: FocusConfig, isoDay: Int, minute: Int, pomodoroRunning: Boolean): Boolean =
        (config.duringPomodoro && pomodoroRunning) || config.schedules.any { scheduleActive(it, isoDay, minute) }

    /** True when opening [appId] should ask first. */
    fun shouldPause(config: FocusConfig, appId: String, isoDay: Int, minute: Int, pomodoroRunning: Boolean): Boolean =
        appId in config.apps && isActive(config, isoDay, minute, pomodoroRunning)
}

object TaskOps {
    /** Pending first (by due date, undated last, then creation), completed at the end. */
    fun sorted(tasks: List<TaskItem>): List<TaskItem> = tasks.sortedWith(
        compareBy<TaskItem> { it.done }
            .thenBy { it.dueEpochDay == null }
            .thenBy { it.dueEpochDay ?: Long.MAX_VALUE }
            .thenBy { it.created }
    )

    fun add(tasks: List<TaskItem>, task: TaskItem): List<TaskItem>? {
        val text = task.text.trim()
        if (text.isEmpty() || tasks.size >= DataCodec.MAX_TASKS) return null
        return tasks + task.copy(text = text.take(DataCodec.MAX_TASK_CHARS))
    }

    fun clearDone(tasks: List<TaskItem>) = tasks.filterNot { it.done }

    /** Epoch days that have at least one pending task, for the calendar marks. */
    fun pendingDays(tasks: List<TaskItem>): Set<Long> =
        tasks.filter { !it.done }.mapNotNull { it.dueEpochDay }.toSet()
}

/** Local search helpers: case and accent insensitive. */
object SearchText {
    private val MARKS = Regex("\\p{Mn}+")

    fun normalize(s: String): String =
        MARKS.replace(java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD), "").lowercase().trim()

    /** 0 = no match; higher is better. */
    fun score(candidate: String, query: String): Int {
        val q = normalize(query)
        if (q.isEmpty()) return 1
        val c = normalize(candidate)
        return when {
            c == q -> 100
            c.startsWith(q) -> 80
            c.split(' ', '-', '_', '.').any { it.startsWith(q) } -> 60
            c.contains(q) -> 40
            initials(c).startsWith(q) && q.length >= 2 -> 30
            else -> 0
        }
    }

    private fun initials(s: String) = s.split(' ', '-', '_').filter { it.isNotEmpty() }.joinToString("") { it.take(1) }

    fun <T> filter(items: List<T>, query: String, label: (T) -> String): List<T> {
        if (normalize(query).isEmpty()) return items
        return items.map { it to score(label(it), query) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}

/** Category resolution for the drawer. */
object CategoryOps {
    const val AUTO_PREFIX = "auto:"
    const val CUSTOM_PREFIX = "custom:"
    const val ALL = "all"

    fun categoryOf(appId: String, autoKey: String, categories: Categories): String =
        categories.assignments[appId]?.let { CUSTOM_PREFIX + it } ?: (AUTO_PREFIX + autoKey)

    fun addCustom(c: Categories, id: String, name: String): Categories? {
        val n = name.trim().take(MAX_NAME)
        if (n.isEmpty() || c.custom.size >= DataCodec.MAX_CATEGORIES) return null
        if (c.custom.any { it.name.equals(n, ignoreCase = true) }) return null
        return c.copy(custom = c.custom + CustomCategory(id, n))
    }

    fun rename(c: Categories, id: String, name: String): Categories? {
        val n = name.trim().take(MAX_NAME)
        if (n.isEmpty() || c.custom.any { it.id != id && it.name.equals(n, ignoreCase = true) }) return null
        return c.copy(custom = c.custom.map { if (it.id == id) it.copy(name = n) else it })
    }

    /** Deleting a category sends its apps back to their automatic category. */
    fun delete(c: Categories, id: String): Categories =
        Categories(c.custom.filterNot { it.id == id }, c.assignments.filterValues { it != id })

    /** [categoryId] null = back to automatic. Unknown ids are ignored. */
    fun assign(c: Categories, appId: String, categoryId: String?): Categories = when {
        categoryId == null -> c.copy(assignments = c.assignments - appId)
        c.custom.none { it.id == categoryId } -> c
        else -> c.copy(assignments = c.assignments + (appId to categoryId))
    }
}

/**
 * Breadth-first walk over a folder tree collecting file names only.
 * Limits: [maxDepth] levels and [maxFiles] names; unreadable folders and cycles are skipped.
 */
object FileWalk {
    interface Node {
        val key: String
        val name: String
        val isDirectory: Boolean
        /** Null when the folder cannot be read. */
        fun children(): List<Node>?
    }

    data class Hit(val key: String, val name: String)

    const val MAX_FILES = 5000
    const val MAX_DEPTH = 6
    const val MAX_ROOTS = 5

    fun collect(root: Node, maxDepth: Int = MAX_DEPTH, maxFiles: Int = MAX_FILES): List<Hit> {
        val out = ArrayList<Hit>()
        val seen = HashSet<String>()
        var level = listOf(root)
        seen.add(root.key)
        var depth = 0
        while (level.isNotEmpty() && depth < maxDepth && out.size < maxFiles) {
            val next = ArrayList<Node>()
            for (dir in level) {
                val children = runCatching { dir.children() }.getOrNull() ?: continue
                for (child in children) {
                    if (!seen.add(child.key)) continue
                    if (child.isDirectory) next.add(child)
                    else {
                        out.add(Hit(child.key, child.name))
                        if (out.size >= maxFiles) return out
                    }
                }
            }
            level = next
            depth++
        }
        return out
    }
}

/** Month grid for the calendar: 6 rows x 7 columns, null = outside the month. */
object CalendarOps {
    fun monthCells(year: Int, month: Int, firstDay: java.time.DayOfWeek): List<java.time.LocalDate?> {
        val first = java.time.LocalDate.of(year, month, 1)
        val offset = ((first.dayOfWeek.value - firstDay.value) + 7) % 7
        val days = first.lengthOfMonth()
        return List(42) { i ->
            val d = i - offset + 1
            if (d in 1..days) first.withDayOfMonth(d) else null
        }
    }
}

object DailyText {
    /** Same verse all day, a different one each day, stable for a given list. */
    fun indexFor(epochDay: Long, size: Int): Int = if (size <= 0) -1 else Math.floorMod(epochDay, size.toLong()).toInt()

    /** Imported list: one entry per non-blank line, max 1000 lines of 600 chars. */
    fun parseList(text: String): List<String> =
        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.map { it.take(600) }.take(1000).toList()
}

object Ids {
    fun new(prefix: String = "i"): String = prefix + java.util.UUID.randomUUID().toString().replace("-", "").take(12)
}

/** Apps recently opened from Moon Cat, newest first. Stored only on the phone. */
object Recents {
    const val MAX = 12

    fun push(list: List<String>, appId: String, max: Int = MAX): List<String> =
        (listOf(appId) + list.filterNot { it == appId }).take(max)
}

/** Icon pack appfilter.xml helpers (ADW / Nova format). */
object IconPackFilter {
    /**
     * "ComponentInfo{com.app/com.app.Main}" -> "com.app/com.app.Main".
     * A class starting with "." is relative to the package.
     */
    fun component(raw: String?): String? {
        val s = raw?.trim() ?: return null
        if (!s.startsWith("ComponentInfo{") || !s.endsWith("}")) return null
        val inner = s.substring("ComponentInfo{".length, s.length - 1)
        val slash = inner.indexOf('/')
        if (slash <= 0 || slash == inner.lastIndex) return null
        val pkg = inner.substring(0, slash).trim()
        var cls = inner.substring(slash + 1).trim()
        if (cls.startsWith(".")) cls = pkg + cls
        if (pkg.isEmpty() || cls.isEmpty()) return null
        return "$pkg/$cls"
    }

    /** Builds component -> drawable name from (component, drawable) attribute pairs. */
    fun build(entries: Sequence<Pair<String?, String?>>): Map<String, String> {
        val out = HashMap<String, String>()
        for ((c, d) in entries) {
            val key = component(c) ?: continue
            val name = d?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            out.putIfAbsent(key, name)
        }
        return out
    }
}
