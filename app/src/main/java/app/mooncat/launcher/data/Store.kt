package app.mooncat.launcher.data

import android.content.Context
import app.mooncat.launcher.core.Categories
import app.mooncat.launcher.core.DataCodec
import app.mooncat.launcher.core.FocusConfig
import app.mooncat.launcher.core.HomeLayout
import app.mooncat.launcher.core.Json
import app.mooncat.launcher.core.LayoutCodec
import app.mooncat.launcher.core.Note
import app.mooncat.launcher.core.PomodoroState
import app.mooncat.launcher.core.Recents
import app.mooncat.launcher.core.Settings
import app.mooncat.launcher.core.TaskItem
import app.mooncat.launcher.core.ThemeSpec
import app.mooncat.launcher.core.Themes
import app.mooncat.launcher.core.WidgetEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * All launcher data lives in one private SharedPreferences file, one JSON string per key.
 * Nothing leaves the device: automatic backups are disabled in the manifest.
 */
class Store(context: Context) {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(Settings())
    private val _layout = MutableStateFlow(HomeLayout())
    private val _themes = MutableStateFlow<List<ThemeSpec>>(emptyList())
    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    private val _tasks = MutableStateFlow<List<TaskItem>>(emptyList())
    private val _categories = MutableStateFlow(Categories())
    private val _focus = MutableStateFlow(FocusConfig())
    private val _pomodoro = MutableStateFlow(PomodoroState())
    private val _widgets = MutableStateFlow<List<WidgetEntry>>(emptyList())
    private val _fileRoots = MutableStateFlow<List<String>>(emptyList())
    private val _verses = MutableStateFlow<List<String>>(emptyList())
    private val _recents = MutableStateFlow<List<String>>(emptyList())

    val settings: StateFlow<Settings> = _settings
    val layout: StateFlow<HomeLayout> = _layout
    val customThemes: StateFlow<List<ThemeSpec>> = _themes
    val notes: StateFlow<List<Note>> = _notes
    val tasks: StateFlow<List<TaskItem>> = _tasks
    val categories: StateFlow<Categories> = _categories
    val focus: StateFlow<FocusConfig> = _focus
    val pomodoro: StateFlow<PomodoroState> = _pomodoro
    val widgets: StateFlow<List<WidgetEntry>> = _widgets
    val fileRoots: StateFlow<List<String>> = _fileRoots
    val importedVerses: StateFlow<List<String>> = _verses
    /** Apps recently opened from Moon Cat. Kept on the phone only, not in backups. */
    val recents: StateFlow<List<String>> = _recents

    init { reload() }

    fun reload() {
        _settings.value = read(K_SETTINGS) { Settings.fromJson(Json.parseObject(it)) } ?: Settings()
        _layout.value = read(K_LAYOUT) { LayoutCodec.decode(Json.parseObject(it)) } ?: HomeLayout()
        _themes.value = read(K_THEMES) { Themes.listFromJson(Json.parse(it) as List<Any?>) } ?: emptyList()
        _notes.value = read(K_NOTES) { DataCodec.notesFromJson(Json.parse(it) as List<Any?>) } ?: emptyList()
        _tasks.value = read(K_TASKS) { DataCodec.tasksFromJson(Json.parse(it) as List<Any?>) } ?: emptyList()
        _categories.value = read(K_CATEGORIES) { DataCodec.categoriesFromJson(Json.parseObject(it)) } ?: Categories()
        _focus.value = read(K_FOCUS) { DataCodec.focusFromJson(Json.parseObject(it)) } ?: FocusConfig()
        _pomodoro.value = read(K_POMODORO) { DataCodec.pomodoroFromJson(Json.parseObject(it)) } ?: PomodoroState()
        _widgets.value = read(K_WIDGETS) { DataCodec.widgetsFromJson(Json.parse(it) as List<Any?>) } ?: emptyList()
        _fileRoots.value = read(K_FILES) { (Json.parse(it) as List<Any?>).filterIsInstance<String>().take(5) } ?: emptyList()
        _verses.value = read(K_VERSES) { (Json.parse(it) as List<Any?>).filterIsInstance<String>() } ?: emptyList()
        _recents.value = read(K_RECENTS) { (Json.parse(it) as List<Any?>).filterIsInstance<String>().take(Recents.MAX) } ?: emptyList()
    }

    /** Invalid stored data is discarded on read instead of crashing the launcher. */
    private inline fun <T> read(key: String, decode: (String) -> T): T? {
        val raw = prefs.getString(key, null) ?: return null
        return try { decode(raw) } catch (e: Exception) { null }
    }

    private fun write(key: String, value: Any?) {
        prefs.edit().putString(key, Json.write(value)).apply()
    }

    // ------------------------------------------------------------------ updates

    fun updateSettings(transform: (Settings) -> Settings) {
        val next = transform(_settings.value).clamped()
        _settings.value = next
        write(K_SETTINGS, next.toJson())
    }

    /** Returns false (and changes nothing) when the transform yields null. */
    fun updateLayout(transform: (HomeLayout) -> HomeLayout?): Boolean {
        val next = transform(_layout.value) ?: return false
        _layout.value = next
        write(K_LAYOUT, LayoutCodec.encode(next))
        return true
    }

    fun setCustomThemes(list: List<ThemeSpec>) {
        _themes.value = list
        write(K_THEMES, Themes.listToJson(list))
    }

    fun setNotes(list: List<Note>) { _notes.value = list; write(K_NOTES, DataCodec.notesToJson(list)) }
    fun setTasks(list: List<TaskItem>) { _tasks.value = list; write(K_TASKS, DataCodec.tasksToJson(list)) }
    fun setCategories(c: Categories) { _categories.value = c; write(K_CATEGORIES, DataCodec.categoriesToJson(c)) }
    fun setFocus(f: FocusConfig) { _focus.value = f; write(K_FOCUS, DataCodec.focusToJson(f)) }
    fun setPomodoro(p: PomodoroState) { _pomodoro.value = p; write(K_POMODORO, DataCodec.pomodoroToJson(p)) }
    fun setWidgets(w: List<WidgetEntry>) { _widgets.value = w; write(K_WIDGETS, DataCodec.widgetsToJson(w)) }
    fun setFileRoots(r: List<String>) { _fileRoots.value = r.take(5); write(K_FILES, r.take(5)) }
    fun setImportedVerses(v: List<String>) { _verses.value = v; write(K_VERSES, v) }
    fun pushRecent(appId: String) { val r = Recents.push(_recents.value, appId); _recents.value = r; write(K_RECENTS, r) }
    fun clearRecents() { _recents.value = emptyList(); write(K_RECENTS, emptyList<String>()) }

    // ------------------------------------------------------------------ backup

    /** Everything the encrypted backup carries. */
    fun exportAll(): Map<String, String> =
        BACKUP_KEYS.mapNotNull { k -> prefs.getString(k, null)?.let { k to it } }.toMap()

    /**
     * Validates every value before touching stored data, then replaces it in one commit.
     * Widgets and file folders are device-specific and are not restored.
     */
    fun importAll(values: Map<String, String>): Boolean {
        val ok = values.all { (k, v) ->
            k in BACKUP_KEYS && runCatching {
                when (k) {
                    K_SETTINGS -> Settings.fromJson(Json.parseObject(v))
                    K_LAYOUT -> LayoutCodec.decode(Json.parseObject(v))
                    K_THEMES -> Themes.listFromJson(Json.parse(v) as List<Any?>)
                    K_NOTES -> DataCodec.notesFromJson(Json.parse(v) as List<Any?>)
                    K_TASKS -> DataCodec.tasksFromJson(Json.parse(v) as List<Any?>)
                    K_CATEGORIES -> DataCodec.categoriesFromJson(Json.parseObject(v))
                    K_FOCUS -> DataCodec.focusFromJson(Json.parseObject(v))
                    K_POMODORO -> DataCodec.pomodoroFromJson(Json.parseObject(v))
                    K_VERSES -> Json.parse(v) as List<Any?>
                    else -> Unit
                }
            }.isSuccess
        }
        if (!ok) return false
        val editor = prefs.edit()
        BACKUP_KEYS.forEach { editor.remove(it) }
        values.forEach { (k, v) -> editor.putString(k, v) }
        val committed = editor.commit()
        reload()
        return committed
    }

    /** Erases all launcher data, including layout, folders, themes, notes and tasks. */
    fun clearAll() {
        prefs.edit().clear().commit()
        reload()
    }

    companion object {
        private const val FILE = "mooncat"
        const val K_SETTINGS = "settings"
        const val K_LAYOUT = "layout"
        const val K_THEMES = "themes"
        const val K_NOTES = "notes"
        const val K_TASKS = "tasks"
        const val K_CATEGORIES = "categories"
        const val K_FOCUS = "focus"
        const val K_POMODORO = "pomodoro"
        const val K_WIDGETS = "widgets"
        const val K_FILES = "files"
        const val K_VERSES = "verses"
        const val K_RECENTS = "recents"
        val BACKUP_KEYS = listOf(K_SETTINGS, K_LAYOUT, K_THEMES, K_NOTES, K_TASKS, K_CATEGORIES, K_FOCUS, K_POMODORO, K_VERSES)
    }
}
