package com.vexora.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vexora.app.R
import com.vexora.app.data.SpeedProgress
import com.vexora.app.data.SpeedTester
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun SpeedTestScreen(modifier: Modifier = Modifier) {
    val p by SpeedTester.state.collectAsState()
    val running = p.phase == "ping" || p.phase == "down" || p.phase == "up"

    // The bubble shows the live value: download while downloading, upload while uploading.
    val live = when (p.phase) {
        "down", "up" -> p.mbps
        "done" -> p.downMbps
        else -> 0.0
    }
    val fill by animateFloatAsState(
        targetValue = (live / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600),
        label = "bubbleFill"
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
        BubbleGauge(fraction = fill, centerText = "%.1f".format(live), unit = phaseLabel)
        if (p.server.isNotBlank()) {
            Text(
                text = p.server,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard(stringResource(R.string.st_ping), if (p.pingMs > 0) "${p.pingMs} ms" else "—", Modifier.weight(1f))
            StatCard(stringResource(R.string.st_down), if (p.downMbps > 0) "%.1f Mbps".format(p.downMbps) else "—", Modifier.weight(1f))
            StatCard(stringResource(R.string.st_up), if (p.upMbps > 0) "%.1f Mbps".format(p.upMbps) else "—", Modifier.weight(1f))
        }
        AppButton(onClick = { SpeedTester.start() }, enabled = !running, modifier = Modifier.fillMaxWidth()) {
            Text(if (running) stringResource(R.string.st_testing) else stringResource(R.string.st_start))
        }
        if (p.error) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.st_fail),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = stringResource(R.string.st_fail_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (p.detail.isNotBlank()) {
                    Text(
                        text = p.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (p.done) {
            Verdict(p)
        }
        Text(
            text = stringResource(R.string.st_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/** A glass bubble that fills with a waving liquid as the speed goes up, with small bubbles rising in it. */
@Composable
private fun BubbleGauge(fraction: Float, centerText: String, unit: String) {
    val primary = MaterialTheme.colorScheme.primary
    val glass = MaterialTheme.colorScheme.surfaceVariant
    val transition = rememberInfiniteTransition(label = "bubble")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "wavePhase"
    )
    val rise by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing)),
        label = "bubbleRise"
    )
    Box(modifier = Modifier.size(250.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(250.dp)) {
            val d = size.minDimension
            val r = d / 2f
            val stroke = 5.dp.toPx()
            val inner = r - stroke
            val circle = Path().apply { addOval(Rect(center = Offset(r, r), radius = inner)) }
            drawCircle(color = glass.copy(alpha = 0.35f), radius = inner, center = Offset(r, r))
            val bottom = r + inner
            val surfaceY = bottom - 2f * inner * fraction
            if (fraction > 0.001f) {
                clipPath(circle) {
                    drawWave(surfaceY, 7.dp.toPx(), phase, primary.copy(alpha = 0.45f), d, bottom, 1.7f)
                    drawWave(surfaceY, 9.dp.toPx(), phase, primary.copy(alpha = 0.85f), d, bottom, 0f)
                    for (i in 0 until 6) {
                        val t = (rise + i / 6f) % 1f
                        val bx = r - inner * 0.6f + inner * 1.2f * ((i * 37 % 100) / 100f)
                        val by = bottom - t * (bottom - surfaceY)
                        drawCircle(
                            color = Color.White.copy(alpha = (1f - t) * 0.5f),
                            radius = (3f + (i % 3) * 2f).dp.toPx(),
                            center = Offset(bx, by)
                        )
                    }
                }
            }
            drawCircle(color = primary.copy(alpha = 0.55f), radius = r - stroke / 2f, center = Offset(r, r), style = Stroke(width = stroke))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerText,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
            )
        }
    }
}

private fun DrawScope.drawWave(
    surfaceY: Float,
    amplitude: Float,
    phase: Float,
    color: Color,
    width: Float,
    bottom: Float,
    shift: Float
) {
    val path = Path()
    path.moveTo(0f, bottom)
    path.lineTo(0f, surfaceY)
    var x = 0f
    while (x <= width) {
        val y = surfaceY + amplitude * sin(x / width * 2f * PI.toFloat() * 1.5f + phase + shift)
        path.lineTo(x, y)
        x += 6f
    }
    path.lineTo(width, bottom)
    path.close()
    drawPath(path, color)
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
