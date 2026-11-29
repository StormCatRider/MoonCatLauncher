package app.mooncat.launcher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mooncat.launcher.R
import app.mooncat.launcher.core.BackupCrypto
import app.mooncat.launcher.core.Ids
import app.mooncat.launcher.core.ThemeSpec
import app.mooncat.launcher.core.Themes
import app.mooncat.launcher.system.Actions
import app.mooncat.launcher.system.PermissionInspector
import app.mooncat.launcher.ui.ClickRow
import app.mooncat.launcher.ui.ConfirmDialog
import app.mooncat.launcher.ui.DialogButtons
import app.mooncat.launcher.ui.DialogTitle
import app.mooncat.launcher.ui.InfoText
import app.mooncat.launcher.ui.Launcher
import app.mooncat.launcher.ui.LocalMoon
import app.mooncat.launcher.ui.MenuDialog
import app.mooncat.launcher.ui.MenuEntry
import app.mooncat.launcher.ui.MoonColors
import app.mooncat.launcher.ui.MoonDialog
import app.mooncat.launcher.ui.MoonTextField
import app.mooncat.launcher.ui.Screen
import app.mooncat.launcher.ui.ScreenScaffold
import app.mooncat.launcher.ui.SectionHeader
import app.mooncat.launcher.ui.SwitchRow
import app.mooncat.launcher.ui.TextInputDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ------------------------------------------------------------------------ themes

@Composable
fun ThemePreview(theme: ThemeSpec, modifier: Modifier = Modifier) {
    val c = MoonColors.from(theme)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                // See-through themes are previewed over a sample wallpaper gradient.
                if (c.background.alpha < 1f) Modifier.background(Brush.verticalGradient(listOf(Color(0xFF5B3FA8), Color(0xFF15182E))))
                else Modifier.background(c.background)
            )
            .border(1.dp, c.divider, RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Text("21:30", color = c.text, fontSize = 32.sp)
        Text(stringResource(R.string.preview_date), color = c.textMuted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        listOf(stringResource(R.string.preview_app1), stringResource(R.string.preview_app2), stringResource(R.string.preview_app3)).forEach { Text(it, color = c.text, fontSize = 18.sp, modifier = Modifier.padding(vertical = 2.dp)) }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Moon Cat", color = c.onAccent, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.accent).padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(28.dp).clip(CircleShape).background(c.surface))
        }
    }
}

@Composable
fun ThemesScreen(l: Launcher) {
    val settings by l.store.settings.collectAsState()
    val custom by l.store.customThemes.collectAsState()
    var preview by remember { mutableStateOf<ThemeSpec?>(null) }
    var saveAs by remember { mutableStateOf(false) }
    var renameFor by remember { mutableStateOf<ThemeSpec?>(null) }
    var deleteFor by remember { mutableStateOf<ThemeSpec?>(null) }
    val current = Themes.resolve(settings.themeId, custom)

    fun nameError(name: String, except: String? = null, adding: Boolean = true): String? = when (Themes.checkName(name, custom, except, adding)) {
        Themes.NameCheck.Ok -> null
        Themes.NameCheck.Empty -> l.string(R.string.themes_name_empty)
        Themes.NameCheck.Duplicate -> l.string(R.string.themes_name_taken)
        Themes.NameCheck.TooMany -> l.string(R.string.themes_too_many, Themes.MAX_CUSTOM)
    }

    fun export(t: ThemeSpec) {
        l.createDocument("${themeName(l, t)}.json", json = true) { uri ->
            if (uri != null) {
                val ok = runCatching {
                    l.activity.contentResolver.openOutputStream(uri, "wt")?.use { it.write(Themes.exportFile(t)) } != null
                }.getOrDefault(false)
                l.toast(if (ok) R.string.done_export else R.string.error_export)
            }
        }
    }

    ScreenScaffold(l.string(R.string.settings_themes), onBack = { l.back() }) {
        item { ThemePreview(current, Modifier.padding(16.dp)) }
        item { SectionHeader(l.string(R.string.themes_presets)) }
        items(Themes.PRESETS, key = { it.id }) { t ->
            ClickRow(themeName(l, t), trailing = if (t.id == current.id) "✓" else null) { preview = t }
        }
        item { SectionHeader(l.string(R.string.themes_mine)) }
        if (custom.isEmpty()) item { InfoText(l.string(R.string.themes_mine_empty)) }
        items(custom, key = { it.id }) { t ->
            ClickRow(t.name, trailing = if (t.id == current.id) "✓" else null) { preview = t }
        }
        item { ClickRow(l.string(R.string.themes_save_current), enabled = custom.size < Themes.MAX_CUSTOM) { saveAs = true } }
        item {
            ClickRow(l.string(R.string.themes_import), l.string(R.string.themes_import_summary)) {
                l.openDocument(arrayOf("application/json", "text/plain", "application/octet-stream")) { uri ->
                    if (uri != null) {
                        val bytes = readLimited(l, uri, Themes.MAX_FILE_BYTES)
                        val theme = bytes?.let { runCatching { Themes.importFile(it, Ids.new("t"), l.store.customThemes.value) }.getOrNull() }
                        if (theme == null) l.toast(R.string.themes_import_invalid) else {
                            l.store.setCustomThemes(l.store.customThemes.value + theme)
                            l.toast(R.string.done_import)
                        }
                    }
                }
            }
        }
    }

    preview?.let { t ->
        val isCustom = custom.any { it.id == t.id }
        MoonDialog(onDismiss = { preview = null }) {
            DialogTitle(themeName(l, t))
            ThemePreview(t, Modifier.padding(horizontal = 16.dp))
            val entries = buildList {
                add(MenuEntry(l.string(R.string.themes_apply)) { l.store.updateSettings { it.copy(themeId = t.id) } })
                if (isCustom) add(MenuEntry(l.string(R.string.themes_edit_colors)) { l.push(Screen.ThemeEdit(t.id)) })
                if (isCustom) add(MenuEntry(l.string(R.string.action_rename)) { renameFor = t })
                add(MenuEntry(l.string(R.string.themes_duplicate), enabled = custom.size < Themes.MAX_CUSTOM) {
                    val copy = t.copy(id = Ids.new("t"), name = Themes.uniqueName(themeName(l, t), custom))
                    l.store.setCustomThemes(custom + copy)
                })
                add(MenuEntry(l.string(R.string.themes_export)) { export(t) })
                if (isCustom) add(MenuEntry(l.string(R.string.action_delete)) { deleteFor = t })
            }
            entries.forEach { e ->
                ClickRow(e.label, enabled = e.enabled) { preview = null; e.onClick() }
            }
            DialogButtons(onDismiss = { preview = null })
        }
    }

    if (saveAs) {
        TextInputDialog(
            l.string(R.string.themes_save_current),
            Themes.uniqueName(themeName(l, current), custom),
            l.string(R.string.label_name),
            validate = { nameError(it) },
            onDismiss = { saveAs = false },
        ) { name ->
            saveAs = false
            val t = current.copy(id = Ids.new("t"), name = name.trim())
            l.store.setCustomThemes(custom + t)
            l.store.updateSettings { it.copy(themeId = t.id) }
        }
    }

    renameFor?.let { t ->
        TextInputDialog(
            l.string(R.string.action_rename), t.name, l.string(R.string.label_name),
            validate = { nameError(it, except = t.id, adding = false) },
            onDismiss = { renameFor = null },
        ) { name ->
            renameFor = null
            l.store.setCustomThemes(custom.map { if (it.id == t.id) it.copy(name = name.trim()) else it })
        }
    }

    deleteFor?.let { t ->
        ConfirmDialog(l.string(R.string.action_delete), l.string(R.string.themes_delete_confirm, t.name), l.string(R.string.action_delete), onDismiss = { deleteFor = null }) {
            l.store.setCustomThemes(custom.filterNot { it.id == t.id })
            if (settings.themeId == t.id) l.store.updateSettings { it.copy(themeId = Themes.LUNAR_ID) }
        }
    }
}

@Composable
fun ThemeEditScreen(l: Launcher, themeId: String) {
    val custom by l.store.customThemes.collectAsState()
    val theme = custom.firstOrNull { it.id == themeId }
    if (theme == null) { l.back(); return }
    val moon = LocalMoon.current
    val labels = mapOf(
        "background" to R.string.color_background,
        "surface" to R.string.color_surface,
        "text" to R.string.color_text,
        "textMuted" to R.string.color_text_muted,
        "accent" to R.string.color_accent,
        "onAccent" to R.string.color_on_accent,
        "divider" to R.string.color_divider,
    )
    fun save(t: ThemeSpec) = l.store.setCustomThemes(custom.map { if (it.id == themeId) t else it })

    ScreenScaffold(theme.name, onBack = { l.back() }) {
        item { ThemePreview(theme, Modifier.padding(16.dp)) }
        item { InfoText(l.string(R.string.themes_hex_info)) }
        items(Themes.KEYS, key = { it }) { key ->
            val value = theme.colors()[key] ?: 0
            var text by remember(themeId, key) { mutableStateOf(Themes.formatColor(value)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(Color(value)).border(1.dp, moon.divider, CircleShape))
                Spacer(Modifier.width(12.dp))
                MoonTextField(
                    value = text,
                    onValueChange = { v ->
                        text = v.uppercase().take(9)
                        Themes.parseColor(text)?.let { save(theme.withColor(key, it)) }
                    },
                    label = l.string(labels[key] ?: R.string.label_name),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            SwitchRow(l.string(R.string.themes_dark), l.string(R.string.themes_dark_summary), theme.isDark) { v -> save(theme.copy(isDark = v)) }
        }
    }
}

// ------------------------------------------------------------------------ permissions

@Composable
fun PermissionsScreen(l: Launcher) {
    var advanced by remember { mutableStateOf(false) }
    val rows = remember { PermissionInspector.requested(l.activity) }
    val specials = remember { PermissionInspector.specialAccess(l.activity) }
    val offline = remember { PermissionInspector.isOffline(l.activity) }
    ScreenScaffold(l.string(R.string.permissions_title), onBack = { l.back() }) {
        item { InfoText(l.string(R.string.permissions_intro)) }
        item {
            InfoText(l.string(if (offline) R.string.permissions_offline_ok else R.string.permissions_offline_bad))
        }
        item { SwitchRow(l.string(R.string.permissions_advanced), checked = advanced) { advanced = it } }
        item { SectionHeader(l.string(R.string.permissions_special)) }
        items(specials) { s ->
            ClickRow(
                l.string(s.title),
                l.string(s.explanation),
                trailing = l.string(if (s.enabled) R.string.status_on else R.string.status_off),
            ) { Actions.openSettingsAction(l.activity, s.action) }
        }
        item { SectionHeader(l.string(R.string.permissions_list)) }
        val shown = if (advanced) rows else rows.filter { it.sensitive }
        if (shown.isEmpty()) item { InfoText(l.string(R.string.permissions_none_sensitive)) }
        items(shown, key = { it.name }) { p ->
            val summary = l.string(p.explanation) + if (advanced) "\n" + p.name else ""
            ClickRow(
                l.string(p.title),
                summary,
                trailing = l.string(if (p.granted) R.string.permissions_allowed else R.string.permissions_not_allowed),
            ) { Actions.openOwnAppDetails(l.activity) }
        }
        item { InfoText(l.string(R.string.permissions_revoke_info)) }
    }
}

// ------------------------------------------------------------------------ backup

@Composable
fun BackupScreen(l: Launcher) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val moon = LocalMoon.current

    fun errorText(e: Throwable): Int = when ((e as? BackupCrypto.BackupException)?.error) {
        BackupCrypto.Error.PASSWORD_TOO_SHORT -> R.string.backup_password_short
        BackupCrypto.Error.NOT_A_BACKUP -> R.string.backup_not_backup
        BackupCrypto.Error.UNSUPPORTED_VERSION -> R.string.backup_unsupported
        BackupCrypto.Error.WRONG_PASSWORD_OR_DAMAGED -> R.string.backup_wrong_password
        BackupCrypto.Error.TOO_LARGE -> R.string.backup_too_large
        BackupCrypto.Error.INVALID_CONTENT, null -> R.string.backup_invalid
    }

    ScreenScaffold(l.string(R.string.backup_title), onBack = { if (!busy) l.back() }) {
        item { InfoText(l.string(R.string.backup_intro)) }
        if (busy) item {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = moon.accent, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(l.string(R.string.backup_working), color = moon.text)
            }
        }
        item { ClickRow(l.string(R.string.backup_create), l.string(R.string.backup_create_summary), enabled = !busy) { create = true } }
        item {
            ClickRow(l.string(R.string.backup_restore), l.string(R.string.backup_restore_summary), enabled = !busy) {
                l.openDocument(arrayOf("*/*")) { uri -> restoreUri = uri }
            }
        }
        item { InfoText(l.string(R.string.backup_not_included)) }
    }

    if (create) {
        PasswordDialog(l, confirm = true, onDismiss = { create = false }) { password ->
            create = false
            val name = "mooncat-backup-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".mclb"
            l.createDocument(name, json = false) { uri ->
                if (uri == null) { java.util.Arrays.fill(password, ' '); return@createDocument }
                busy = true
                scope.launch {
                    val result = withContext(Dispatchers.Default) {
                        runCatching {
                            val data = BackupCrypto().encrypt(l.store.exportAll(), password)
                            withContext(Dispatchers.IO) {
                                l.activity.contentResolver.openOutputStream(uri, "wt")?.use { it.write(data) } ?: error("no stream")
                            }
                        }
                    }
                    java.util.Arrays.fill(password, ' ')
                    busy = false
                    result.fold({ l.toast(R.string.backup_created) }, { l.toast(errorText(it)) })
                }
            }
        }
    }

    restoreUri?.let { uri ->
        PasswordDialog(l, confirm = false, onDismiss = { restoreUri = null }) { password ->
            restoreUri = null
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.Default) {
                    runCatching {
                        val bytes = withContext(Dispatchers.IO) { readLimited(l, uri, BackupCrypto.MAX_FILE) }
                            ?: throw BackupCrypto.BackupException(BackupCrypto.Error.TOO_LARGE)
                        BackupCrypto().decrypt(bytes, password)
                    }
                }
                java.util.Arrays.fill(password, ' ')
                result.fold(
                    { values ->
                        // Everything was decrypted and parsed; now validate and replace in one commit.
                        if (l.store.importAll(values)) {
                            l.widgets.cleanUp()
                            if (l.store.settings.value.searchFiles) l.files.rebuild(l.store.fileRoots.value)
                            l.toast(R.string.backup_restored)
                        } else l.toast(R.string.backup_invalid)
                    },
                    { l.toast(errorText(it)) },
                )
                busy = false
            }
        }
    }
}

/** Masked password entry; with [confirm] the password must be typed twice. */
@Composable
private fun PasswordDialog(l: Launcher, confirm: Boolean, onDismiss: () -> Unit, onConfirm: (CharArray) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val tooShort = first.length < BackupCrypto.MIN_PASSWORD
    val mismatch = confirm && first != second
    val moon = LocalMoon.current
    MoonDialog(onDismiss) {
        DialogTitle(l.string(if (confirm) R.string.backup_create else R.string.backup_restore))
        MoonTextField(first, { first = it }, Modifier.padding(horizontal = 20.dp).fillMaxWidth(), label = l.string(R.string.backup_password), password = true)
        if (confirm) {
            Spacer(Modifier.height(8.dp))
            MoonTextField(second, { second = it }, Modifier.padding(horizontal = 20.dp).fillMaxWidth(), label = l.string(R.string.backup_password_repeat), password = true)
        }
        val hint = when {
            tooShort -> l.string(R.string.backup_password_short)
            mismatch -> l.string(R.string.backup_password_mismatch)
            else -> null
        }
        if (hint != null) Text(hint, color = moon.textMuted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        DialogButtons(onDismiss = onDismiss, confirmEnabled = !tooShort && !mismatch) {
            val chars = first.toCharArray()
            first = ""; second = ""
            onConfirm(chars)
        }
    }
}
