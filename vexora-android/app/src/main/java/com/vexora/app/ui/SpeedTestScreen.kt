package com.vexora.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vexora.app.R
import com.vexora.app.data.SpeedProgress
import com.vexora.app.data.SpeedTester

@Composable
fun SpeedTestScreen(modifier: Modifier = Modifier) {
    val p by SpeedTester.state.collectAsState()
    val running = p.phase == "ping" || p.phase == "down" || p.phase == "up"

    // The gauge shows the live value: download while downloading, upload while uploading.
    val live = when (p.phase) {
        "down", "up" -> p.mbps
        "done" -> p.downMbps
        else -> 0.0
    }
    val gauge by animateFloatAsState(
        targetValue = live.toFloat().coerceIn(0f, 200f),
        animationSpec = tween(durationMillis = 450),
        label = "gauge"
    )
    val phaseLabel = when (p.phase) {
        "ping" -> stringResource(R.string.st_phase_ping)
        "down" -> stringResource(R.string.st_phase_down)
        "up" -> stringResource(R.string.st_phase_up)
        "done" -> stringResource(R.string.st_phase_done)
        else -> stringResource(R.string.st_phase_idle)
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.st_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Gauge(value = gauge, max = 200f, centerText = "%.1f".format(live), unit = phaseLabel)
        if (p.server.isNotBlank()) {
            Text(
                text = p.server,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard(stringResource(R.string.st_ping), if (p.pingMs > 0) "${p.pingMs} ms" else "—", Modifier.weight(1f))
            StatCard(stringResource(R.string.st_down), if (p.downMbps > 0) "%.1f Mbps".format(p.downMbps) else "—", Modifier.weight(1f))
            StatCard(stringResource(R.string.st_up), if (p.upMbps > 0) "%.1f Mbps".format(p.upMbps) else "—", Modifier.weight(1f))
        }
        AppButton(onClick = { SpeedTester.start() }, enabled = !running, modifier = Modifier.fillMaxWidth()) {
            Text(if (running) stringResource(R.string.st_testing) else stringResource(R.string.st_start))
        }
        if (p.error) {
            Text(
                text = stringResource(R.string.st_fail),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            if (p.detail.isNotBlank()) {
                Text(
                    text = p.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (p.done) {
            Verdict(p)
        }
        Text(
            text = stringResource(R.string.st_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Gauge(value: Float, max: Float, centerText: String, unit: String) {
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier = Modifier.size(230.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(230.dp)) {
            val stroke = 16.dp.toPx()
            val inset = stroke / 2f + 6f
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = track,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            val frac = (value / max).coerceIn(0f, 1f)
            drawArc(
                color = primary,
                startAngle = 135f,
                sweepAngle = 270f * frac,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerText,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Verdict(p: SpeedProgress) {
    val ping = p.pingMs
    val down = p.downMbps
    val up = p.upMbps
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.st_verdict),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        UseRow(stringResource(R.string.st_use_web), levelOf(0, ping, down, up))
        UseRow(stringResource(R.string.st_use_game), levelOf(1, ping, down, up))
        UseRow(stringResource(R.string.st_use_stream), levelOf(2, ping, down, up))
        UseRow(stringResource(R.string.st_use_call), levelOf(3, ping, down, up))
    }
}

@Composable
private fun UseRow(name: String, level: Int) {
    val label: String
    val color: Color
    when (level) {
        0 -> { label = stringResource(R.string.level_great); color = Color(0xFF3FB950) }
        1 -> { label = stringResource(R.string.level_good); color = MaterialTheme.colorScheme.primary }
        2 -> { label = stringResource(R.string.level_mid); color = Color(0xFFFFA726) }
        else -> { label = stringResource(R.string.level_weak); color = Color(0xFFFF5A5F) }
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Text(label, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** 0 = great, 1 = good, 2 = average, 3 = weak. use: 0 web, 1 gaming, 2 streaming, 3 video calls. */
private fun levelOf(use: Int, ping: Long, down: Double, up: Double): Int = when (use) {
    0 -> when {
        ping < 100 && down >= 10 -> 0
        ping < 200 && down >= 5 -> 1
        ping < 300 && down >= 2 -> 2
        else -> 3
    }
    1 -> when {
        ping < 50 -> 0
        ping < 100 -> 1
        ping < 150 -> 2
        else -> 3
    }
    2 -> when {
        down >= 25 -> 0
        down >= 10 -> 1
        down >= 5 -> 2
        else -> 3
    }
    else -> when {
        up >= 5 && ping < 100 -> 0
        up >= 2.5 && ping < 200 -> 1
        up >= 1 && ping < 300 -> 2
        else -> 3
    }
}
