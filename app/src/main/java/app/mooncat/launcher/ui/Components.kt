package app.mooncat.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Checkbox
import androidx.compose.material.CheckboxDefaults
import androidx.compose.material.Divider
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.RadioButton
import androidx.compose.material.RadioButtonDefaults
import androidx.compose.material.Slider
import androidx.compose.material.SliderDefaults
import androidx.compose.material.Switch
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.mooncat.launcher.R
import app.mooncat.launcher.core.IconStyle
import app.mooncat.launcher.data.AppEntry
import kotlin.math.roundToInt

/**
 * Overlay screens sit above home in the same Box. Any pointer input here stops touches
 * on empty areas of the overlay from reaching home underneath.
 */
fun Modifier.blockTouches(): Modifier = this.pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

private val Grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** App icon in one of the four styles. Loads off the main thread and caches. */
@Composable
fun AppIcon(entry: AppEntry, style: IconStyle, size: Dp, modifier: Modifier = Modifier) {
    val launcher = LocalLauncher.current
    val moon = LocalMoon.current
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(8)
    val wantThemed = style == IconStyle.THEMED
    val pack = LocalIconPack.current
    var image by remember(entry.id, px, wantThemed, pack) {
        mutableStateOf<Pair<ImageBitmap, Boolean>?>(
            launcher.icons.cached(entry, px, wantThemed)?.takeIf { wantThemed }?.let { it to true }
                ?: launcher.icons.cached(entry, px, false, pack)?.takeIf { !wantThemed }?.let { it to false }
        )
    }
    LaunchedEffect(entry.id, px, wantThemed, pack) {
        if (image == null) {
            val themed = if (wantThemed) launcher.icons.load(entry, px, true) else null
            image = if (themed != null) themed to true else launcher.icons.load(entry, px, false, pack)?.let { it to false }
        }
    }
    val current = image
    val circle = style == IconStyle.CIRCLE
    Box(
        modifier
            .size(size)
            .then(if (circle) Modifier.clip(CircleShape).background(moon.surface) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (current == null) {
            Box(Modifier.size(size * 0.8f).clip(CircleShape).background(moon.surface))
        } else {
            val filter = when {
                current.second -> ColorFilter.tint(moon.accent)
                style == IconStyle.MONO || style == IconStyle.THEMED -> Grayscale
                else -> null
            }
            Image(
                bitmap = current.first,
                contentDescription = null,
                colorFilter = filter,
                modifier = Modifier.size(if (circle) size * 0.72f else size),
            )
        }
    }
}

/** Grayscale filter for the home "monochrome" mode. */
val MonoFilter: ColorFilter get() = Grayscale

// --------------------------------------------------------------------------- screens

@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    action: Pair<String, () -> Unit>? = null,
    content: LazyListScope.() -> Unit,
) {
    val moon = LocalMoon.current
    Column(Modifier.fillMaxSize().blockTouches().background(moon.screen).systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val back = stringResource(R.string.action_back)
            TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = back }) {
                Text("←", fontSize = 22.sp, color = moon.text)
            }
            Text(
                title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = moon.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (action != null) {
                TextButton(onClick = action.second) { Text(action.first, color = moon.accent) }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), content = content)
    }
}

@Composable
fun SectionHeader(text: String) {
    Text(
        text,
        color = LocalMoon.current.accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp).semantics { heading() },
    )
}

@Composable
fun InfoText(text: String) {
    Text(text, color = LocalMoon.current.textMuted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
}

@Composable
fun ClickRow(title: String, summary: String? = null, trailing: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val moon = LocalMoon.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) moon.text else moon.textMuted, fontSize = 16.sp)
            if (summary != null) Text(summary, color = moon.textMuted, fontSize = 13.sp)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            Text(trailing, color = moon.accent, fontSize = 14.sp, maxLines = 1)
        }
    }
}

@Composable
fun SwitchRow(title: String, summary: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val moon = LocalMoon.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = moon.text, fontSize = 16.sp)
            if (summary != null) Text(summary, color = moon.textMuted, fontSize = 13.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedThumbColor = moon.accent, checkedTrackColor = moon.accent),
        )
    }
}

@Composable
fun SliderRow(title: String, value: Int, range: IntRange, label: (Int) -> String = { it.toString() }, onChange: (Int) -> Unit) {
    val moon = LocalMoon.current
    var local by remember(value) { mutableStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = moon.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text(label(local.roundToInt()), color = moon.accent, fontSize = 14.sp)
        }
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onChange(local.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
            colors = SliderDefaults.colors(thumbColor = moon.accent, activeTrackColor = moon.accent),
        )
    }
}

@Composable
fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ClickRow(title, trailing = options.firstOrNull { it.first == selected }?.second ?: "", onClick = { open = true })
    if (open) {
        ChoiceDialog(title, options, selected, onDismiss = { open = false }) { onSelect(it); open = false }
    }
}

@Composable
fun <T> ChoiceDialog(title: String, options: List<Pair<T, String>>, selected: T?, onDismiss: () -> Unit, onSelect: (T) -> Unit) {
    val moon = LocalMoon.current
    MoonDialog(onDismiss) {
        DialogTitle(title)
        Column(Modifier.verticalScroll(rememberScrollState()).weight(1f, fill = false)) {
            options.forEach { (value, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = value == selected, role = Role.RadioButton, onClick = { onSelect(value) })
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = value == selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = moon.accent))
                    Spacer(Modifier.width(12.dp))
                    Text(label, color = moon.text, fontSize = 16.sp)
                }
            }
        }
        DialogButtons(onDismiss = onDismiss)
    }
}

@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, leading: (@Composable () -> Unit)? = null) {
    val moon = LocalMoon.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = moon.accent, checkmarkColor = moon.onAccent))
        Spacer(Modifier.width(12.dp))
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Text(label, color = moon.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// --------------------------------------------------------------------------- dialogs

@Composable
fun MoonDialog(onDismiss: () -> Unit, fullScreen: Boolean = false, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val moon = LocalMoon.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            if (fullScreen) {
                Modifier.fillMaxSize().background(moon.screen).systemBarsPadding()
            } else {
                Modifier
                    .padding(24.dp)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(moon.panel)
                    .padding(vertical = 12.dp)
            },
            content = content,
        )
    }
}

@Composable
fun DialogTitle(text: String) {
    Text(
        text,
        color = LocalMoon.current.text,
        fontSize = 19.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).semantics { heading() },
    )
}

@Composable
fun DialogButtons(
    onDismiss: () -> Unit,
    confirmLabel: String? = null,
    confirmEnabled: Boolean = true,
    onConfirm: (() -> Unit)? = null,
) {
    val moon = LocalMoon.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = moon.textMuted) }
        if (onConfirm != null) {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(confirmLabel ?: stringResource(R.string.action_ok), color = if (confirmEnabled) moon.accent else moon.textMuted)
            }
        }
    }
}

data class MenuEntry(val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

/** A list of actions in a dialog; used for long-press menus in lists and grids. */
@Composable
fun MenuDialog(title: String, entries: List<MenuEntry>, onDismiss: () -> Unit) {
    val moon = LocalMoon.current
    MoonDialog(onDismiss) {
        DialogTitle(title)
        Divider(color = moon.divider)
        Column(Modifier.verticalScroll(rememberScrollState()).weight(1f, fill = false)) {
            entries.forEach { e ->
                Text(
                    e.label,
                    color = if (e.enabled) moon.text else moon.textMuted,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(enabled = e.enabled, role = Role.Button) { e.onClick(); onDismiss() }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                )
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val moon = LocalMoon.current
    AlertDialog(
        onDismissRequest = onDismiss,
        backgroundColor = moon.panel,
        contentColor = moon.text,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirmLabel, color = moon.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = moon.textMuted) } },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String = "",
    label: String? = null,
    password: Boolean = false,
    singleLine: Boolean = true,
    maxLength: Int = 60,
    validate: (String) -> String? = { null },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val error = validate(text)
    MoonDialog(onDismiss) {
        DialogTitle(title)
        MoonTextField(
            value = text,
            onValueChange = { text = it.take(maxLength) },
            label = label,
            password = password,
            singleLine = singleLine,
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        )
        if (error != null) {
            Text(error, color = LocalMoon.current.textMuted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        }
        DialogButtons(onDismiss = onDismiss, confirmEnabled = error == null) { onConfirm(text) }
    }
}

@Composable
fun MoonTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    password: Boolean = false,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val moon = LocalMoon.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = if (label != null) { { Text(label) } } else null,
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 8,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
        colors = TextFieldDefaults.outlinedTextFieldColors(
            textColor = moon.text,
            cursorColor = moon.accent,
            focusedBorderColor = moon.accent,
            unfocusedBorderColor = moon.divider,
            focusedLabelColor = moon.accent,
            unfocusedLabelColor = moon.textMuted,
        ),
    )
}

/** Multi-select list of apps with a search box. */
@Composable
fun AppPickerDialog(title: String, apps: List<AppEntry>, initial: Set<String>, onDismiss: () -> Unit, onConfirm: (Set<String>) -> Unit) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(initial) }
    val launcher = LocalLauncher.current
    val filtered = remember(query, apps) { app.mooncat.launcher.core.SearchText.filter(apps, query) { launcher.labelOf(it) } }
    MoonDialog(onDismiss, fullScreen = true) {
        DialogTitle(title)
        MoonTextField(query, { query = it }, Modifier.padding(horizontal = 16.dp).fillMaxWidth(), label = stringResource(R.string.search_hint))
        LazyColumn(Modifier.weight(1f)) {
            items(filtered, key = { it.id }) { entry ->
                CheckRow(
                    label = launcher.labelOf(entry),
                    checked = entry.id in selected,
                    onChange = { on -> selected = if (on) selected + entry.id else selected - entry.id },
                    leading = { AppIcon(entry, IconStyle.ORIGINAL, 28.dp) },
                )
            }
        }
        DialogButtons(onDismiss = onDismiss) { onConfirm(selected) }
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val moon = LocalMoon.current
    Text(
        text,
        color = if (selected) moon.onAccent else moon.text,
        fontSize = 14.sp,
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) moon.accent else moon.surface)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** Pick one app from a searchable list. */
@Composable
fun AppChooserDialog(title: String, apps: List<AppEntry>, onDismiss: () -> Unit, onPick: (AppEntry) -> Unit) {
    var query by remember { mutableStateOf("") }
    val launcher = LocalLauncher.current
    val moon = LocalMoon.current
    val filtered = remember(query, apps) { app.mooncat.launcher.core.SearchText.filter(apps, query) { launcher.labelOf(it) } }
    MoonDialog(onDismiss, fullScreen = true) {
        DialogTitle(title)
        MoonTextField(query, { query = it }, Modifier.padding(horizontal = 16.dp).fillMaxWidth(), label = stringResource(R.string.search_hint))
        LazyColumn(Modifier.weight(1f)) {
            items(filtered, key = { it.id }) { entry ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable(role = Role.Button) { onPick(entry) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(entry, IconStyle.ORIGINAL, 32.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(launcher.labelOf(entry), color = moon.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        DialogButtons(onDismiss = onDismiss)
    }
}
