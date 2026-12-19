package com.vexora.app.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vexora.app.R
import com.vexora.app.data.AppSettings
import com.vexora.app.data.CoreLog
import com.vexora.app.data.CrashLog
import com.vexora.app.data.TraceLog
import com.vexora.app.vpn.AppViewModel
import com.vexora.app.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class LogLine(val time: String, val source: String, val level: String, val text: String)

private val CORE_RE = Regex("""(\d{2}:\d{2}:\d{2})(?:\.\d+)?\s+(TRACE|DEBUG|INFO|WARN|ERROR|FATAL|PANIC)\b(.*)""")
private val APP_RE = Regex("""^(\d{2}:\d{2}:\d{2})\.\d{3} (.*)$""")

private fun normalizeLevel(raw: String): String = when (raw) {
    "ERROR", "FATAL", "PANIC" -> "ERROR"
    "WARN" -> "WARN"
    else -> "INFO"
}

/** Reads the core log file and the app trace, newest part only, so a long log never slows the screen down. */
private fun readLogs(context: Context): List<LogLine> {
    val out = ArrayList<LogLine>()
    var lastTime = "--:--:--"
    var lastLevel = "INFO"
    for (raw in CoreLog.tail(context, 60_000).lines().takeLast(500)) {
        if (raw.isBlank()) continue
        val m = CORE_RE.find(raw)
        if (m != null) {
            lastTime = m.groupValues[1]
            lastLevel = normalizeLevel(m.groupValues[2])
            out.add(LogLine(lastTime, "core", lastLevel, m.groupValues[2] + m.groupValues[3]))
        } else {
            out.add(LogLine(lastTime, "core", lastLevel, raw.trim()))
        }
    }
    for (raw in (TraceLog.read(context) ?: "").lines().takeLast(200)) {
        if (raw.isBlank()) continue
        val m = APP_RE.find(raw)
        val time = m?.groupValues?.get(1) ?: "--:--:--"
        val msg = m?.groupValues?.get(2) ?: raw
        val lower = msg.lowercase()
        val level = when {
            "error" in lower || "fail" in lower || "crash" in lower || "exception" in lower -> "ERROR"
            "warn" in lower -> "WARN"
            else -> "INFO"
        }
        out.add(LogLine(time, "app", level, "$level $msg"))
    }
    (CrashLog.read(context) ?: "").lines().filter { it.isNotBlank() }.take(12).forEach {
        out.add(LogLine("--:--:--", "app", "ERROR", "ERROR $it"))
    }
    return out.sortedBy { it.time }
}

private fun passes(filter: String, level: String): Boolean = when (filter) {
    "error" -> level == "ERROR"
    "warn" -> level == "WARN" || level == "ERROR"
    else -> true
}

@Composable
fun LogsScreen(
    viewModel: AppViewModel,
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    BackHandler(onBack = onBack)

    var source by rememberSaveable { mutableStateOf("all") }
    var level by rememberSaveable { mutableStateOf("info") }
    var paused by rememberSaveable { mutableStateOf(false) }
    var lines by remember { mutableStateOf(emptyList<LogLine>()) }
    var refresh by remember { mutableStateOf(0) }

    // Reads the files once a second, off the main thread, and stops while paused.
    LaunchedEffect(paused, refresh) {
        while (true) {
            if (!paused) lines = withContext(Dispatchers.Default) { readLogs(context) }
            delay(1000)
        }
    }

    val shown = remember(lines, source, level) {
        lines.filter { (source == "all" || it.source == source) && passes(level, it.level) }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(shown.size, paused) {
        if (!paused && shown.isNotEmpty()) listState.scrollToItem(shown.lastIndex)
    }

    val copiedText = stringResource(R.string.logs_copied)
    val connectFirst = stringResource(R.string.logs_connect_first)
    val warningColor = Color(0xFFFFA726)
    val errorColor = Color(0xFFFF5A5F)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            }
            Text(
                text = stringResource(R.string.set_logs),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(48.dp))
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.logs_full), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(stringResource(R.string.logs_full_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = settings.fullLog, onCheckedChange = { v -> onUpdate { it.copy(fullLog = v) } })
            }

            val reconnectSrc = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .pressScale(reconnectSrc)
                    .clickable(interactionSource = reconnectSrc, indication = null) {
                        if (vpnState == VpnState.Connected || vpnState == VpnState.Connecting) {
                            viewModel.reconnectNow()
                        } else {
                            Toast.makeText(context, connectFirst, Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.logs_reconnect), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SegmentGroup(
                    options = listOf(
                        "all" to stringResource(R.string.logs_all),
                        "app" to stringResource(R.string.logs_app),
                        "core" to stringResource(R.string.logs_core)
                    ),
                    selected = source,
                    onSelect = { source = it }
                )
                SegmentGroup(
                    options = listOf(
                        "error" to stringResource(R.string.logs_error),
                        "warn" to stringResource(R.string.logs_warn),
                        "info" to stringResource(R.string.logs_info)
                    ),
                    selected = level,
                    onSelect = { level = it }
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        runCatching { CoreLog.file(context).writeText("") }
                        TraceLog.reset(context)
        runCatching { CrashLog.clear(context) }
                        lines = emptyList()
                        refresh++
                    }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        val text = shown.takeLast(2000).joinToString("\n") { "${it.time} ${it.source} ${it.text}" }
                        clipboard.setText(AnnotatedString(text))
                        Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { paused = !paused }) {
                        Icon(
                            imageVector = if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = shown.size.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                if (shown.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.logs_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(count = shown.size) { i ->
                            val l = shown[i]
                            Text(
                                text = "${l.time} ${l.source} ${l.text}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp),
                                color = when (l.level) {
                                    "ERROR" -> errorColor
                                    "WARN" -> warningColor
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.size(12.dp))
    }
}

@Composable
private fun SegmentGroup(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val background by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                animationSpec = tween(200),
                label = "segment"
            )
            val src = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(background)
                    .clickable(interactionSource = src, indication = null) { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
