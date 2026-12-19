package com.vexora.app.ui
import com.vexora.app.ui.theme.previewOf
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState

import com.vexora.app.data.VpnPrefs

import androidx.compose.material.icons.filled.Apps

import androidx.compose.material.icons.filled.Speed

import androidx.compose.material.icons.filled.Lock

import kotlinx.coroutines.withContext

import kotlinx.coroutines.Dispatchers

import androidx.compose.runtime.produceState

import androidx.compose.material3.Checkbox

import androidx.compose.foundation.lazy.items

import android.content.Intent

import android.content.Context

import android.app.Activity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vexora.app.R
import com.vexora.app.data.AppSettings
import com.vexora.app.data.CrashLog
import com.vexora.app.data.TraceLog
import com.vexora.app.ui.theme.accentColorOf
import kotlin.math.roundToInt

private enum class SettingsDialog { THEME, LANGUAGE, DNS, MTU, APPS, LOGS }

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val theme = UiState.theme
    val accent = UiState.accent
    var language by remember { mutableStateOf(UiPrefs.language(context)) }
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }

    val themeLabel = when (theme) {
        "light" -> stringResource(R.string.theme_light)
        "navy" -> stringResource(R.string.theme_navy)
        "redNight" -> stringResource(R.string.theme_red_night)
        else -> stringResource(R.string.theme_dark)
    }
    val languageLabel = if (language == "en") "English" else "فارسی"

    LazyColumn(
        modifier = modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { SectionHeader(stringResource(R.string.set_display)) }
        item {
            SettingsCard {
                ValueRow(Icons.Default.Palette, stringResource(R.string.set_theme), themeLabel, null) {
                    dialog = SettingsDialog.THEME
                }
                RowDivider()
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        text = stringResource(R.string.set_accent),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        listOf("teal", "blue", "purple", "yellow", "red").forEach { name ->
                            Swatch(color = accentColorOf(name), selected = accent == name) {
                                UiState.accent = name
                                UiPrefs.setAccent(context, name)
                            }
                        }
                    }
                }
                RowDivider()
                ValueRow(Icons.Default.Translate, stringResource(R.string.set_language), languageLabel, null) {
                    dialog = SettingsDialog.LANGUAGE
                }
            }
        }

        item { SectionHeader(stringResource(R.string.set_connection)) }
        item {
            SettingsCard {
                ValueRow(Icons.Default.Dns, stringResource(R.string.set_dns), settings.dns, null) {
                    dialog = SettingsDialog.DNS
                }
                RowDivider()
                SliderRow(
                    icon = Icons.Default.Timer,
                    title = stringResource(R.string.set_ping_timeout),
                    desc = stringResource(R.string.set_ping_timeout_desc),
                    value = settings.pingTimeoutSec,
                    onChange = { v -> onUpdate { it.copy(pingTimeoutSec = v) } }
                )
            }
        }

        item { SectionHeader(stringResource(R.string.set_network)) }
        item {
            SettingsCard {
                ToggleRow(
                    icon = Icons.Default.Hub,
                    title = stringResource(R.string.set_mux),
                    desc = stringResource(R.string.set_mux_desc),
                    checked = settings.mux,
                    onChange = { v -> onUpdate { it.copy(mux = v) } }
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.Default.Refresh,
                    title = stringResource(R.string.set_auto_switch),
                    desc = stringResource(R.string.set_auto_switch_desc),
                    checked = settings.autoSwitch,
                    onChange = { v -> onUpdate { it.copy(autoSwitch = v) } }
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.Default.Public,
                    title = stringResource(R.string.set_ipv6),
                    desc = stringResource(R.string.set_ipv6_desc),
                    checked = settings.ipv6,
                    onChange = { v -> onUpdate { it.copy(ipv6 = v) } }
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.Default.Lock,
                    title = stringResource(R.string.set_kill_switch),
                    desc = stringResource(R.string.set_kill_switch_desc),
                    checked = settings.killSwitch,
                    onChange = { v -> onUpdate { it.copy(killSwitch = v) } }
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.Default.Speed,
                    title = stringResource(R.string.set_fake_dns),
                    desc = stringResource(R.string.set_fake_dns_desc),
                    checked = settings.fakeDns,
                    onChange = { v -> onUpdate { it.copy(fakeDns = v) } }
                )
                RowDivider()
                ToggleRow(
                    icon = Icons.Default.Apps,
                    title = stringResource(R.string.set_split),
                    desc = stringResource(R.string.set_split_desc),
                    checked = settings.splitTunneling,
                    onChange = { v -> onUpdate { it.copy(splitTunneling = v) } }
                )
                RowDivider()
                ValueRow(Icons.Default.Tune, stringResource(R.string.set_mtu), settings.mtu.toString(), null) {
                    dialog = SettingsDialog.MTU
                }
                RowDivider()
                ValueRow(
                    Icons.Default.Apps,
                    stringResource(R.string.set_split_apps),
                    stringResource(R.string.set_apps_count, VpnPrefs.apps(context).size),
                    null
                ) { dialog = SettingsDialog.APPS }
            }
        }

        item { SectionHeader(stringResource(R.string.set_logs)) }
        item {
            SettingsCard {
                ValueRow(
                    Icons.Default.Description,
                    stringResource(R.string.set_logs),
                    null,
                    stringResource(R.string.set_logs_desc)
                ) { dialog = SettingsDialog.LOGS }
            }
        }

        item { SectionHeader(stringResource(R.string.set_about)) }
        item {
            SettingsCard {
                ValueRow(Icons.Default.Info, stringResource(R.string.app_version), null, null) { }
            }
        }
    }

    when (dialog) {
        SettingsDialog.THEME -> ThemePickerDialog(
            selected = theme,
            onSelect = { v ->
                UiState.theme = v
                UiPrefs.setTheme(context, v)
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.LANGUAGE -> ChoiceDialog(
            title = stringResource(R.string.set_language),
            options = listOf("fa" to "فارسی", "en" to "English"),
            selected = language,
            onSelect = { v ->
                UiPrefs.setLanguage(context, v)
                language = v
                dialog = null
                activity?.recreate()
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.DNS -> ChoiceDialog(
            title = stringResource(R.string.set_dns),
            options = listOf(
                "1.1.1.1" to "1.1.1.1 · Cloudflare",
                "8.8.8.8" to "8.8.8.8 · Google",
                "9.9.9.9" to "9.9.9.9 · Quad9"
            ),
            selected = settings.dns,
            onSelect = { v ->
                onUpdate { it.copy(dns = v) }
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.MTU -> MtuDialog(
            current = settings.mtu,
            onSave = { v ->
                onUpdate { it.copy(mtu = v) }
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        SettingsDialog.APPS -> AppPickerDialog(onDismiss = { dialog = null })
        SettingsDialog.LOGS -> LogsDialog(onDismiss = { dialog = null })
        null -> Unit
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
    ) {
        content()
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    )
}

@Composable
private fun ValueRow(
    icon: ImageVector,
    title: String,
    value: String?,
    desc: String?,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(src)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconChip(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (desc != null) {
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        Icon(
            Icons.Default.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    desc: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconChip(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(
    icon: ImageVector = Icons.Default.Timer,
    title: String,
    desc: String,
    value: Int,
    onChange: (Int) -> Unit
) {
    var local by remember(value) { mutableStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconChip(icon)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = stringResource(R.string.set_seconds, local.roundToInt()),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onChange(local.roundToInt()) },
            valueRange = 1f..10f,
            steps = 8
        )
    }
}

@Composable
private fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.85f else if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
        label = "swatch"
    )
    Box(
        modifier = Modifier
            .size(44.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(color)
            .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.set_close)) }
        },
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(value) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    )
}

@Composable
private fun MtuDialog(current: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current.toString()) }
    val value = text.toIntOrNull()
    val valid = value != null && value in 576..9000
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { if (value != null && valid) onSave(value) },
                enabled = valid
            ) { Text(stringResource(R.string.set_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.set_close)) }
        },
        title = { Text(stringResource(R.string.set_mtu)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { c -> c.isDigit() }.take(4) },
                singleLine = true,
                isError = !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        }
    )
}

@Composable
private fun LogsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val content = remember {
        listOfNotNull(CrashLog.read(context), TraceLog.read(context)).joinToString("\n\n")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.set_close)) }
        },
        title = { Text(stringResource(R.string.set_logs)) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(
                    text = if (content.isBlank()) stringResource(R.string.set_no_logs) else content,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    )
}

@Composable
private fun AppPickerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(VpnPrefs.apps(context)) }
    val apps by produceState(initialValue = emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) { loadLauncherApps(context) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.set_close)) }
        },
        title = { Text(stringResource(R.string.set_split_apps)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(apps, key = { it.second }) { app ->
                    val label = app.first
                    val pkg = app.second
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = if (pkg in selected) selected - pkg else selected + pkg
                                selected = next
                                VpnPrefs.setApps(context, next)
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = pkg in selected, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    )
}

private fun loadLauncherApps(context: Context): List<Pair<String, String>> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { info -> info.loadLabel(pm).toString() to info.activityInfo.packageName }
        .filter { it.second != context.packageName }
        .distinctBy { it.second }
        .sortedBy { it.first.lowercase() }
}

@Composable
private fun ThemePickerDialog(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(
        "light" to stringResource(R.string.theme_light),
        "dark" to stringResource(R.string.theme_dark),
        "navy" to stringResource(R.string.theme_navy),
        "redNight" to stringResource(R.string.theme_red_night)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.set_close)) }
        },
        title = { Text(stringResource(R.string.set_theme)) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    val isSelected = value == selected
                    val src = remember { MutableInteractionSource() }
                    val rowBg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                        animationSpec = tween(250),
                        label = "themeRow"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(rowBg)
                            .pressScale(src)
                            .clickable(interactionSource = src, indication = null) { onSelect(value) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ThemeSwatch(themeName = value)
                        Spacer(Modifier.width(12.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (isSelected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun ThemeSwatch(themeName: String) {
    val (bg, card) = previewOf(themeName)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(18.dp).clip(CircleShape).background(card))
        Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
private fun IconChip(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}
