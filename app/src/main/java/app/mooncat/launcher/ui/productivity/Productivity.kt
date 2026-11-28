package app.mooncat.launcher.ui.productivity

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Checkbox
import androidx.compose.material.CheckboxDefaults
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mooncat.launcher.R
import app.mooncat.launcher.core.CalendarOps
import app.mooncat.launcher.core.DataCodec
import app.mooncat.launcher.core.Focus
import app.mooncat.launcher.core.FocusSchedule
import app.mooncat.launcher.core.Ids
import app.mooncat.launcher.core.Note
import app.mooncat.launcher.core.PomodoroState
import app.mooncat.launcher.core.Settings
import app.mooncat.launcher.core.TaskItem
import app.mooncat.launcher.core.TaskOps
import app.mooncat.launcher.system.Actions
import app.mooncat.launcher.ui.AppPickerDialog
import app.mooncat.launcher.ui.ClickRow
import app.mooncat.launcher.ui.ConfirmDialog
import app.mooncat.launcher.ui.DialogButtons
import app.mooncat.launcher.ui.DialogTitle
import app.mooncat.launcher.ui.InfoText
import app.mooncat.launcher.ui.Launcher
import app.mooncat.launcher.ui.LocalMoon
import app.mooncat.launcher.ui.MenuDialog
import app.mooncat.launcher.ui.MenuEntry
import app.mooncat.launcher.ui.MoonDialog
import app.mooncat.launcher.ui.MoonTextField
import app.mooncat.launcher.ui.Pill
import app.mooncat.launcher.ui.ScreenScaffold
import app.mooncat.launcher.ui.SectionHeader
import app.mooncat.launcher.ui.SliderRow
import app.mooncat.launcher.ui.SwitchRow
import app.mooncat.launcher.ui.TextInputDialog
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun ProductivityScreen(l: Launcher, initialTab: Int) {
    var tab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    val tabs = listOf(
        R.string.notes_title, R.string.tasks_title, R.string.calendar_title, R.string.pomodoro_title, R.string.focus_title,
    )
    val dialogs = remember { ProductivityDialogs() }
    ScreenScaffold(l.string(R.string.productivity_title), onBack = { l.back() }) {
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tabs.forEachIndexed { i, res -> Pill(l.string(res), selected = tab == i) { tab = i } }
            }
        }
        when (tab) {
            0 -> notesTab(l, dialogs)
            1 -> tasksTab(l, dialogs)
            2 -> item { CalendarTab(l, dialogs) }
            3 -> item { PomodoroTab(l) }
            else -> item { FocusTab(l) }
        }
    }
    ProductivityDialogHost(l, dialogs)
}

/** Dialog state shared by the tabs. */
class ProductivityDialogs {
    var editNote by mutableStateOf<Note?>(null)
    var newNote by mutableStateOf(false)
    var noteMenu by mutableStateOf<Note?>(null)
    var editTask by mutableStateOf<TaskItem?>(null)
    var newTaskDay by mutableStateOf<Long?>(null)
    var newTask by mutableStateOf(false)
    var taskMenu by mutableStateOf<TaskItem?>(null)
}

// ------------------------------------------------------------------------ notes

private fun androidx.compose.foundation.lazy.LazyListScope.notesTab(l: Launcher, d: ProductivityDialogs) {
    item { ClickRow("＋  " + l.string(R.string.notes_new)) { d.newNote = true } }
    item {
        val notes by l.store.notes.collectAsState()
        if (notes.isEmpty()) InfoText(l.string(R.string.notes_empty))
        val moon = LocalMoon.current
        Column {
            notes.sortedByDescending { it.updated }.forEach { n ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button) { d.noteMenu = n }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text(n.text.lineSequence().first(), color = moon.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val rest = n.text.lineSequence().drop(1).joinToString(" ").trim()
                    if (rest.isNotEmpty()) Text(rest, color = moon.textMuted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------ tasks

private val dateFormat: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun androidx.compose.foundation.lazy.LazyListScope.tasksTab(l: Launcher, d: ProductivityDialogs) {
    item { ClickRow("＋  " + l.string(R.string.tasks_new)) { d.newTaskDay = null; d.newTask = true } }
    item {
        val tasks by l.store.tasks.collectAsState()
        if (tasks.isEmpty()) InfoText(l.string(R.string.tasks_empty))
        Column { TaskOps.sorted(tasks).forEach { TaskRow(l, it, d) } }
        if (tasks.any { it.done }) {
            ClickRow(l.string(R.string.tasks_clear_done)) { l.store.setTasks(TaskOps.clearDone(l.store.tasks.value)) }
        }
    }
}

@Composable
private fun TaskRow(l: Launcher, t: TaskItem, d: ProductivityDialogs) {
    val moon = LocalMoon.current
    val today = LocalDate.now().toEpochDay()
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(48.dp)
                .toggleable(value = t.done, role = Role.Checkbox) { done ->
                    l.store.setTasks(l.store.tasks.value.map { if (it.id == t.id) it.copy(done = done) else it })
                },
            contentAlignment = Alignment.Center,
        ) {
            Checkbox(t.done, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = moon.accent, checkmarkColor = moon.onAccent))
        }
        Column(Modifier.weight(1f).clickable(role = Role.Button) { d.taskMenu = t }.padding(vertical = 8.dp)) {
            Text(
                t.text,
                color = if (t.done) moon.textMuted else moon.text,
                fontSize = 16.sp,
                textDecoration = if (t.done) TextDecoration.LineThrough else null,
            )
            t.dueEpochDay?.let { due ->
                Text(
                    LocalDate.ofEpochDay(due).format(dateFormat),
                    color = if (!t.done && due < today) moon.accent else moon.textMuted,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

// ------------------------------------------------------------------------ calendar

@Composable
private fun CalendarTab(l: Launcher, d: ProductivityDialogs) {
    val moon = LocalMoon.current
    val tasks by l.store.tasks.collectAsState()
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val cells = CalendarOps.monthCells(month.year, month.monthValue, firstDay)
    val marked = TaskOps.pendingDays(tasks)
    val today = LocalDate.now()

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { month = month.minusMonths(1) }, modifier = Modifier.semantics { contentDescription = l.string(R.string.calendar_previous) }) {
                Text("‹", color = moon.accent, fontSize = 24.sp)
            }
            Text(
                month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) } + " " + month.year,
                color = moon.text, fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { month = month.plusMonths(1) }, modifier = Modifier.semantics { contentDescription = l.string(R.string.calendar_next) }) {
                Text("›", color = moon.accent, fontSize = 24.sp)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            for (i in 0 until 7) {
                val day = firstDay.plus(i.toLong())
                Text(
                    day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    color = moon.textMuted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
        cells.chunked(7).forEach { week ->
            if (week.any { it != null }) {
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                            if (date != null) {
                                val isSel = date == selected
                                val hasTasks = date.toEpochDay() in marked
                                Column(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(if (isSel) moon.accent else if (date == today) moon.surface else moon.background)
                                        .clickable(role = Role.Button) { selected = date }
                                        .size(44.dp)
                                        .semantics {
                                            contentDescription = date.format(dateFormat) + if (hasTasks) ", " + l.string(R.string.calendar_has_tasks) else ""
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        date.dayOfMonth.toString(),
                                        color = if (isSel) moon.onAccent else moon.text,
                                        fontSize = 15.sp,
                                        fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal,
                                    )
                                    Box(Modifier.size(5.dp).clip(CircleShape).background(if (hasTasks) (if (isSel) moon.onAccent else moon.accent) else androidx.compose.ui.graphics.Color.Transparent))
                                }
                            }
                        }
                    }
                }
            }
        }
        SectionHeader(selected.format(dateFormat))
        val dayTasks = TaskOps.sorted(tasks.filter { it.dueEpochDay == selected.toEpochDay() })
        if (dayTasks.isEmpty()) InfoText(l.string(R.string.calendar_no_tasks))
        dayTasks.forEach { TaskRow(l, it, d) }
        ClickRow("＋  " + l.string(R.string.calendar_add_task)) { d.newTaskDay = selected.toEpochDay(); d.newTask = true }
        ClickRow(l.string(R.string.calendar_open_app), l.string(R.string.calendar_open_app_summary)) { Actions.openCalendarApp(l.activity) }
    }
}

// ------------------------------------------------------------------------ pomodoro

@Composable
private fun PomodoroTab(l: Launcher) {
    val moon = LocalMoon.current
    val settings by l.store.settings.collectAsState()
    val state by l.store.pomodoro.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) {
        while (state.running(System.currentTimeMillis())) {
            now = System.currentTimeMillis()
            delay(1000)
        }
        now = System.currentTimeMillis()
    }
    val running = state.running(now)
    val remaining = ((state.endAtMillis - now) / 1000).coerceAtLeast(0)

    fun start(isBreak: Boolean) {
        val minutes = if (isBreak) settings.pomodoroBreak else settings.pomodoroWork
        val ok = Actions.setTimer(
            l.activity, minutes * 60,
            l.string(if (isBreak) R.string.pomodoro_break_message else R.string.pomodoro_work_message),
        )
        if (!ok) l.toast(R.string.pomodoro_no_clock)
        l.store.setPomodoro(PomodoroState(System.currentTimeMillis() + minutes * 60_000L, isBreak))
    }

    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (running) "%02d:%02d".format(remaining / 60, remaining % 60) else "%02d:00".format(settings.pomodoroWork),
                color = moon.text, fontSize = 64.sp, fontWeight = FontWeight.Light,
            )
            Text(
                l.string(
                    when {
                        !running -> R.string.pomodoro_idle
                        state.isBreak -> R.string.pomodoro_on_break
                        else -> R.string.pomodoro_working
                    }
                ),
                color = moon.textMuted, fontSize = 15.sp,
            )
        }
        if (!running) {
            ClickRow("▶  " + l.string(R.string.pomodoro_start_work)) { start(false) }
            ClickRow("☕  " + l.string(R.string.pomodoro_start_break)) { start(true) }
        } else {
            ClickRow("■  " + l.string(R.string.pomodoro_stop), l.string(R.string.pomodoro_stop_summary)) { l.store.setPomodoro(PomodoroState()) }
        }
        SliderRow(l.string(R.string.pomodoro_work_minutes), settings.pomodoroWork, Settings.POMODORO, label = { "$it min" }) { v ->
            l.store.updateSettings { it.copy(pomodoroWork = v) }
        }
        SliderRow(l.string(R.string.pomodoro_break_minutes), settings.pomodoroBreak, Settings.POMODORO, label = { "$it min" }) { v ->
            l.store.updateSettings { it.copy(pomodoroBreak = v) }
        }
        InfoText(l.string(R.string.pomodoro_info))
    }
}

// ------------------------------------------------------------------------ focus

private fun dayLabels(): List<String> = DayOfWeek.values().map { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }

private fun minuteLabel(l: Launcher, minute: Int): String {
    val cal = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, minute / 60)
        set(java.util.Calendar.MINUTE, minute % 60)
    }
    return DateFormat.getTimeFormat(l.activity).format(cal.time)
}

@Composable
private fun FocusTab(l: Launcher) {
    val focus by l.store.focus.collectAsState()
    val apps by l.apps.apps.collectAsState()
    var pickApps by remember { mutableStateOf(false) }
    var addSchedule by remember { mutableStateOf(false) }
    var deleteSchedule by remember { mutableStateOf<FocusSchedule?>(null) }
    val days = dayLabels()

    Column(Modifier.fillMaxWidth()) {
        InfoText(l.string(R.string.focus_info))
        InfoText(l.string(if (l.focusActiveNow()) R.string.focus_active_now else R.string.focus_inactive_now))
        ClickRow(l.string(R.string.focus_apps), l.string(R.string.focus_apps_count, focus.apps.size)) { pickApps = true }
        SwitchRow(l.string(R.string.focus_during_pomodoro), checked = focus.duringPomodoro) { v -> l.store.setFocus(focus.copy(duringPomodoro = v)) }
        SectionHeader(l.string(R.string.focus_schedules))
        if (focus.schedules.isEmpty()) InfoText(l.string(R.string.focus_no_schedules))
        focus.schedules.forEach { s ->
            val dayText = (0 until 7).filter { (s.days shr it) and 1 == 1 }.joinToString(" ") { days[it] }
            ClickRow("$dayText · ${minuteLabel(l, s.startMin)}–${minuteLabel(l, s.endMin)}", trailing = l.string(R.string.action_delete)) { deleteSchedule = s }
        }
        ClickRow("＋  " + l.string(R.string.focus_add_schedule)) { addSchedule = true }
    }

    if (pickApps) {
        AppPickerDialog(l.string(R.string.focus_apps), apps, focus.apps, onDismiss = { pickApps = false }) { set ->
            pickApps = false
            l.store.setFocus(l.store.focus.value.copy(apps = set))
        }
    }
    deleteSchedule?.let { s ->
        ConfirmDialog(l.string(R.string.focus_schedules), l.string(R.string.focus_delete_schedule), l.string(R.string.action_delete), onDismiss = { deleteSchedule = null }) {
            l.store.setFocus(l.store.focus.value.copy(schedules = l.store.focus.value.schedules - s))
        }
    }
    if (addSchedule) ScheduleDialog(l, days, onDismiss = { addSchedule = false }) { s ->
        addSchedule = false
        l.store.setFocus(l.store.focus.value.copy(schedules = l.store.focus.value.schedules + s))
    }
}

@Composable
private fun ScheduleDialog(l: Launcher, days: List<String>, onDismiss: () -> Unit, onConfirm: (FocusSchedule) -> Unit) {
    var mask by remember { mutableIntStateOf(0b001_1111) }
    var start by remember { mutableIntStateOf(9 * 60) }
    var end by remember { mutableIntStateOf(17 * 60) }
    val schedule = FocusSchedule(mask, start, end)
    val is24 = DateFormat.is24HourFormat(l.activity)
    MoonDialog(onDismiss) {
        DialogTitle(l.string(R.string.focus_add_schedule))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            days.forEachIndexed { i, label ->
                val on = (mask shr i) and 1 == 1
                Pill(label, on) { mask = mask xor (1 shl i) }
            }
        }
        ClickRow(l.string(R.string.focus_start), trailing = minuteLabel(l, start)) {
            TimePickerDialog(l.activity, { _, h, m -> start = h * 60 + m }, start / 60, start % 60, is24).show()
        }
        ClickRow(l.string(R.string.focus_end), trailing = minuteLabel(l, end)) {
            TimePickerDialog(l.activity, { _, h, m -> end = h * 60 + m }, end / 60, end % 60, is24).show()
        }
        if (start > end) InfoText(l.string(R.string.focus_overnight))
        DialogButtons(onDismiss = onDismiss, confirmEnabled = Focus.isValid(schedule)) { onConfirm(schedule) }
    }
}

// ------------------------------------------------------------------------ dialogs

@Composable
private fun ProductivityDialogHost(l: Launcher, d: ProductivityDialogs) {
    if (d.newNote) {
        TextInputDialog(
            l.string(R.string.notes_new), "", l.string(R.string.notes_text), singleLine = false, maxLength = DataCodec.MAX_NOTE_CHARS,
            validate = { if (it.isBlank()) "" else null },
            onDismiss = { d.newNote = false },
        ) { text ->
            d.newNote = false
            val notes = l.store.notes.value
            if (notes.size >= DataCodec.MAX_NOTES) l.toast(R.string.notes_limit)
            else l.store.setNotes(notes + Note(Ids.new("n"), text.trim(), System.currentTimeMillis()))
        }
    }
    d.editNote?.let { n ->
        TextInputDialog(
            l.string(R.string.action_edit), n.text, l.string(R.string.notes_text), singleLine = false, maxLength = DataCodec.MAX_NOTE_CHARS,
            validate = { if (it.isBlank()) "" else null },
            onDismiss = { d.editNote = null },
        ) { text ->
            d.editNote = null
            l.store.setNotes(l.store.notes.value.map { if (it.id == n.id) it.copy(text = text.trim(), updated = System.currentTimeMillis()) else it })
        }
    }
    d.noteMenu?.let { n ->
        MenuDialog(
            n.text.lineSequence().first().take(40),
            listOf(
                MenuEntry(l.string(R.string.action_edit)) { d.editNote = n },
                MenuEntry(l.string(R.string.action_delete)) { l.store.setNotes(l.store.notes.value.filterNot { it.id == n.id }) },
            ),
            onDismiss = { d.noteMenu = null },
        )
    }
    if (d.newTask) {
        TaskDialog(l, null, d.newTaskDay, onDismiss = { d.newTask = false }) { text, due ->
            d.newTask = false
            val next = TaskOps.add(l.store.tasks.value, TaskItem(Ids.new("t"), text, due, false, System.currentTimeMillis()))
            if (next == null) l.toast(R.string.tasks_limit) else l.store.setTasks(next)
        }
    }
    d.editTask?.let { t ->
        TaskDialog(l, t.text, t.dueEpochDay, onDismiss = { d.editTask = null }) { text, due ->
            d.editTask = null
            l.store.setTasks(l.store.tasks.value.map { if (it.id == t.id) it.copy(text = text.trim().take(DataCodec.MAX_TASK_CHARS), dueEpochDay = due) else it })
        }
    }
    d.taskMenu?.let { t ->
        MenuDialog(
            t.text.take(40),
            listOf(
                MenuEntry(l.string(R.string.action_edit)) { d.editTask = t },
                MenuEntry(l.string(if (t.done) R.string.tasks_mark_pending else R.string.tasks_mark_done)) {
                    l.store.setTasks(l.store.tasks.value.map { if (it.id == t.id) it.copy(done = !t.done) else it })
                },
                MenuEntry(l.string(R.string.action_delete)) { l.store.setTasks(l.store.tasks.value.filterNot { it.id == t.id }) },
            ),
            onDismiss = { d.taskMenu = null },
        )
    }
}

@Composable
private fun TaskDialog(l: Launcher, initialText: String?, initialDue: Long?, onDismiss: () -> Unit, onConfirm: (String, Long?) -> Unit) {
    var text by remember { mutableStateOf(initialText ?: "") }
    var due by remember { mutableStateOf(initialDue) }
    MoonDialog(onDismiss) {
        DialogTitle(l.string(if (initialText == null) R.string.tasks_new else R.string.action_edit))
        MoonTextField(
            text, { text = it.take(DataCodec.MAX_TASK_CHARS) },
            Modifier.padding(horizontal = 20.dp).fillMaxWidth(), label = l.string(R.string.tasks_text), singleLine = false,
        )
        ClickRow(
            l.string(R.string.tasks_due),
            trailing = due?.let { LocalDate.ofEpochDay(it).format(dateFormat) } ?: l.string(R.string.tasks_no_date),
        ) {
            val d = due?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
            DatePickerDialog(l.activity, { _, y, m, day -> due = LocalDate.of(y, m + 1, day).toEpochDay() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
        }
        if (due != null) ClickRow(l.string(R.string.tasks_remove_date)) { due = null }
        DialogButtons(onDismiss = onDismiss, confirmEnabled = text.isNotBlank()) { onConfirm(text.trim(), due) }
    }
}
