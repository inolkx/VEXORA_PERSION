package com.vexora.app.ui
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vexora.app.R
import com.vexora.app.data.ConnectionRecord
import com.vexora.app.data.ServerConfig
import com.vexora.app.data.Subscription
import com.vexora.app.vpn.AppViewModel
import com.vexora.app.vpn.VpnState
import com.google.zxing.integration.android.IntentIntegrator
import kotlin.math.roundToInt

/** The Activity behind this context, unwrapping any ContextWrapper. */
private fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: AppViewModel,
    onNeedPermission: (Intent) -> Unit,
    modifier: Modifier = Modifier
) {
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val servers by viewModel.servers.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedId.collectAsStateWithLifecycle()
    val pings by viewModel.pings.collectAsStateWithLifecycle()
    val pinging by viewModel.pinging.collectAsStateWithLifecycle()
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val groupByProtocol = settingsState?.groupByProtocol ?: true
    val selected = servers.firstOrNull { it.id == selectedId }
    val alertSub = subscriptions.firstOrNull { needsAlert(it, System.currentTimeMillis() / 1000) }
    val recommendedId = remember(pings) { pings.entries.filter { it.value != null }.minByOrNull { it.value!! }?.key }
    val connected = vpnState == VpnState.Connected
    val realDelay by viewModel.realDelay.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.pingAll() }

    var showSheet by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val testingText = stringResource(R.string.ping_testing)
    val notTestedText = stringResource(R.string.ping_not_tested)
    val failedText = stringResource(R.string.ping_failed)
    val okColor = Color(0xFF3FB950)
    val fabSrc = remember { MutableInteractionSource() }
    val fabPressed by fabSrc.collectIsPressedAsState()
    val fabScale by animateFloatAsState(
        targetValue = if (fabPressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 550f),
        label = "fab"
    )
    val groups = remember(servers) { servers.groupBy { it.protocol }.toList().sortedBy { it.first } }

    Box(modifier = modifier.fillMaxSize()) {
        GalaxyBackground(connected = connected)
        LazyColumn(
            modifier = Modifier.statusBarsPadding().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (alertSub != null) {
                item(key = "alert") { Box(Modifier.animateItem()) { AlertBanner(alertSub) } }
            }
            item { ConnectButton(state = vpnState, onClick = { viewModel.toggleConnection(onNeedPermission) }) }
            item { SpeedBox(viewModel) }
            item {
                AnimatedContent(
                    targetState = vpnState,
                    transitionSpec = {
                        (fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 3 }) togetherWith fadeOut(tween(180))
                    },
                    label = "status"
                ) { st ->
                    Text(
                        text = stringResource(statusText(st)),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            item {
                Text(
                    text = if (selected != null) stringResource(R.string.home_server, selected.name)
                    else stringResource(R.string.home_no_server),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            item {
                AppButton(
                    onClick = { viewModel.autoConnect(onNeedPermission) },
                    enabled = servers.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.auto_connect))
                }
            }

            item { SectionTitle(stringResource(R.string.sub_section)) }
            if (subscriptions.isEmpty()) {
                item { EmptyText(stringResource(R.string.sub_empty)) }
            }
            items(subscriptions, key = { it.id }) { sub ->
                Box(Modifier.animateItem()) {
                    SubscriptionCard(
                        sub = sub,
                        onRefresh = { viewModel.fetchSubscription(sub.url, sub.id) { } },
                        onDelete = { viewModel.deleteSubscription(sub.id) }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SectionTitle(stringResource(R.string.servers_section))
                    PingButton(pinging = pinging.isNotEmpty()) { viewModel.pingAll(force = true) }
                }
            }
            if (servers.isEmpty()) {
                item { EmptyText(stringResource(R.string.servers_empty)) }
            }
            val sections = if (groupByProtocol) groups else listOf("" to servers)
            sections.forEach { (protocol, list) ->
                if (protocol.isNotEmpty()) {
                    item(key = "group-$protocol") { GroupHeader(protocol = protocol, count = list.size) }
                }
                item(key = "list-$protocol") {
                    // All servers of one protocol sit together in one card.
                    Column(
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        list.forEach { server ->
                            key(server.id) {
                                val testing = server.id in pinging
                                val ms = pings[server.id]
                                val label = when {
                                    realDelay != null && connected && server.id == selectedId ->
                                        stringResource(R.string.ping_real, realDelay!!)
                                    testing -> testingText
                                    !pings.containsKey(server.id) -> notTestedText
                                    ms == null -> failedText
                                    else -> if (server.id == recommendedId)
                                        stringResource(R.string.ping_recommended, ms, stringResource(qualityRes(ms)))
                                    else stringResource(R.string.ping_quality, ms, stringResource(qualityRes(ms)))
                                }
                                val color = when {
                                    realDelay != null && connected && server.id == selectedId -> okColor
                                    testing || !pings.containsKey(server.id) -> MaterialTheme.colorScheme.onSurfaceVariant
                                    ms == null -> MaterialTheme.colorScheme.primary
                                    else -> if (ms >= 250) Color(0xFFFFA726) else okColor
                                }
                                ServerRow(
                                    server = server,
                                    selected = server.id == selectedId,
                                    pingLabel = label,
                                    pingColor = color,
                                    showProtocol = !groupByProtocol,
                                    onSelect = { viewModel.selectServer(server.id) },
                                    onDelete = { viewModel.deleteServer(server.id) }
                                )
                            }
                        }
                    }
                }
            }
            item(key = "history") {
                Box(Modifier.animateItem()) {
                    HistorySection(records = history, onClear = viewModel::clearHistory)
                }
            }
        }
        FloatingActionButton(
            onClick = { showSheet = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 96.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_config))
        }
    }

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = sheetState
        ) {
            AddConfigSheet(viewModel = viewModel, onDone = { showSheet = false })
        }
    }
}

/** Shows the live download and upload speed (calculated by the ViewModel). */
@Composable
private fun SpeedBox(viewModel: AppViewModel) {
    // Only this box recomposes every second, not the whole home screen.
    val traffic by viewModel.traffic.collectAsStateWithLifecycle()
    val down = traffic.first
    val up = traffic.second
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SpeedItem(Icons.Default.KeyboardArrowDown, stringResource(R.string.speed_down), down)
        SpeedItem(Icons.Default.KeyboardArrowUp, stringResource(R.string.speed_up), up)
    }
}

@Composable
private fun SpeedItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, bytesPerSecond: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = bytesText(bytesPerSecond),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** Recent VPN sessions: server, start time, duration and traffic. Newest first. */
@Composable
private fun HistorySection(records: List<ConnectionRecord>, onClear: () -> Unit) {
    val shown = remember(records) { records.take(10) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(stringResource(R.string.stats_history_title))
            if (records.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Text(
                        text = stringResource(R.string.history_clear),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            EmptyText(stringResource(R.string.stats_history_empty))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                shown.forEach { rec -> HistoryRow(rec) }
            }
        }
    }
}

@Composable
private fun HistoryRow(rec: ConnectionRecord) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = rec.serverName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${timeText(rec.startedAt)} · ${durationText((rec.endedAt - rec.startedAt).coerceAtLeast(0))}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (rec.protocol.isNotEmpty()) {
            Text(
                text = rec.protocol.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "↓ ${bytesText(rec.downBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "↑ ${bytesText(rec.upBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** A round refresh button. While pinging, it spins; tapping it pings every server. */
@Composable
private fun PingButton(pinging: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val transition = rememberInfiniteTransition(label = "pingSpin")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "spin"
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .pressScale(src)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = stringResource(R.string.ping_all),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = if (pinging) spin else 0f }
        )
    }
}

@Composable
private fun GroupHeader(protocol: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(protocol, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AddConfigSheet(viewModel: AppViewModel, onDone: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var linkInput by rememberSaveable { mutableStateOf("") }
    var linkInvalid by rememberSaveable { mutableStateOf(false) }
    var subInput by rememberSaveable { mutableStateOf("") }
    var subBusy by remember { mutableStateOf(false) }
    var subError by rememberSaveable { mutableStateOf(false) }
    var camDenied by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    // Fills the link field with whatever the camera reads.
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val contents = IntentIntegrator.parseActivityResult(result.resultCode, result.data)?.contents
        if (!contents.isNullOrBlank()) {
            linkInput = contents.trim()
            linkInvalid = false
            camDenied = false
        }
    }

    fun startScan() {
        val host = activity ?: return
        val intent = IntentIntegrator(host).apply {
            setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
            setPrompt(context.getString(R.string.scan_prompt))
            setBeepEnabled(false)
            setBarcodeImageEnabled(false)
        }.createScanIntent()
        scanLauncher.launch(intent)
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            camDenied = false
            startScan()
        } else {
            camDenied = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.add_config),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        OutlinedTextField(
            value = linkInput,
            onValueChange = { linkInput = it; linkInvalid = false; camDenied = false },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.servers_hint)) },
            singleLine = true,
            isError = linkInvalid,
            supportingText = {
                when {
                    linkInvalid -> Text(stringResource(R.string.servers_invalid))
                    camDenied -> Text(stringResource(R.string.scan_camera_denied))
                }
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AppOutlinedButton(
                onClick = { clipboard.getText()?.text?.let { linkInput = it.trim() } },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.paste))
            }
            AppOutlinedButton(
                onClick = {
                    camDenied = false
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) startScan() else cameraLauncher.launch(Manifest.permission.CAMERA)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.scan_qr))
            }
            AppButton(
                onClick = {
                    viewModel.addServerLink(linkInput) { ok ->
                        if (ok) {
                            linkInput = ""
                            onDone()
                        } else {
                            linkInvalid = true
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.servers_add))
            }
        }

        OutlinedTextField(
            value = subInput,
            onValueChange = { subInput = it; subError = false },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.sub_url_hint)) },
            singleLine = true,
            isError = subError,
            supportingText = { if (subError) Text(stringResource(R.string.sub_invalid)) }
        )
        AppButton(
            onClick = {
                subBusy = true
                viewModel.fetchSubscription(subInput.trim(), null) { ok ->
                    subBusy = false
                    if (ok) {
                        subInput = ""
                        onDone()
                    } else {
                        subError = true
                    }
                }
            },
            enabled = subInput.isNotBlank() && !subBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (subBusy) stringResource(R.string.sub_loading) else stringResource(R.string.sub_add))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SubscriptionCard(sub: Subscription, onRefresh: () -> Unit, onDelete: () -> Unit) {
    val nowSec = System.currentTimeMillis() / 1000
    val used = sub.upload + sub.download
    val hasLimit = sub.total > 0
    val remaining = (sub.total - used).coerceAtLeast(0L)
    val percent = if (hasLimit) (used.toDouble() / sub.total).coerceIn(0.0, 1.0) else 0.0
    val expired = sub.expire in 1..nowSec
    val daysLeft = if (sub.expire > nowSec) ((sub.expire - nowSec) / 86400).toInt() else 0
    val warn = !expired && ((sub.expire > nowSec && daysLeft <= 3) || (hasLimit && percent >= 0.9))
    val animatedPercent by animateFloatAsState(
        targetValue = percent.toFloat(),
        animationSpec = tween(900),
        label = "subBar"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = sub.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                text = if (expired) stringResource(R.string.sub_expired)
                else if (warn) stringResource(R.string.sub_ending)
                else stringResource(R.string.sub_active),
                active = !expired
            )
        }
        if (hasLimit) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { animatedPercent },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = stringResource(R.string.sub_used, bytesText(used)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.sub_remaining, bytesText(remaining)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.sub_used, bytesText(used)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    hasLimit -> stringResource(R.string.sub_percent, (percent * 100).roundToInt())
                    sub.expire <= 0 -> stringResource(R.string.sub_no_expire)
                    expired -> stringResource(R.string.sub_expired)
                    else -> stringResource(R.string.sub_days_short, daysLeft)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.sub_refresh))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.sub_delete))
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, active: Boolean) {
    val bg = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

@Composable
private fun ServerRow(
    server: ServerConfig,
    selected: Boolean,
    pingLabel: String,
    pingColor: Color,
    showProtocol: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val rowColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(250),
        label = "row"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(rowColor)
            .clickable(interactionSource = src, indication = null, onClick = onSelect)
            .pressBubble(src, MaterialTheme.colorScheme.primary)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = server.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showProtocol) {
                Text(
                    text = server.protocol,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        AnimatedContent(
            targetState = pingLabel,
            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) },
            label = "ping"
        ) { text ->
            Text(text = text, style = MaterialTheme.typography.labelSmall, color = pingColor)
        }
        SelectMark(selected)
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Delete,
                contentDescription = stringResource(R.string.servers_delete),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
}

@Composable
private fun EmptyText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun statusText(state: VpnState): Int = when (state) {
    VpnState.Disconnected -> R.string.status_disconnected
    VpnState.Connecting -> R.string.status_connecting
    VpnState.Connected -> R.string.status_connected
    VpnState.EngineUnavailable -> R.string.status_engine_unavailable
}

/** Quality of a ping in milliseconds, as a label. */
private fun qualityRes(ms: Long): Int = when {
    ms < 100 -> R.string.level_great
    ms < 200 -> R.string.level_good
    ms < 300 -> R.string.level_mid
    else -> R.string.level_weak
}

/** True when a subscription is expired, ends within 3 days, or is almost out of data. */
private fun needsAlert(sub: Subscription, now: Long): Boolean {
    if (sub.expire in 1..now) return true
    if (sub.expire > now && (sub.expire - now) / 86400 <= 3) return true
    if (sub.total > 0) {
        val remaining = (sub.total - sub.upload - sub.download).coerceAtLeast(0L)
        return remaining <= maxOf((sub.total * 0.10).toLong(), 500L * 1024L * 1024L)
    }
    return false
}

@Composable
private fun AlertBanner(sub: Subscription) {
    val now = System.currentTimeMillis() / 1000
    val text = when {
        sub.expire in 1..now -> stringResource(R.string.alert_expired, sub.name)
        sub.expire > now && (sub.expire - now) / 86400 <= 3 ->
            stringResource(R.string.alert_expiring, sub.name, ((sub.expire - now) / 86400).toInt())
        else -> stringResource(
            R.string.alert_low_data, sub.name,
            bytesText((sub.total - sub.upload - sub.download).coerceAtLeast(0L))
        )
    }
    val warning = Color(0xFFFFA726)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(warning.copy(alpha = 0.16f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = warning, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** A check that pops in with a bounce, with a ring that expands, when a server gets selected. */
@Composable
private fun SelectMark(selected: Boolean) {
    val primary = MaterialTheme.colorScheme.primary
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.35f, stiffness = 300f),
        label = "markScale"
    )
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(650))
        }
    }
    Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(28.dp)) {
            val p = pulse.value
            if (selected && p < 0.99f) {
                drawCircle(
                    color = primary.copy(alpha = (1f - p) * 0.55f),
                    radius = size.minDimension / 2f * (0.45f + 0.55f * p)
                )
            }
        }
        Icon(
            Icons.Default.Check,
            contentDescription = null,
            tint = primary,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    rotationZ = (1f - scale.coerceIn(0f, 1f)) * -60f
                }
        )
    }
}
