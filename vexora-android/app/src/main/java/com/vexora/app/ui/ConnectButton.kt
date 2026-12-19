package com.vexora.app.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vexora.app.vpn.VpnState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Dust(val t: Float, val seed: Float, val arm: Int, val speed: Float, val size: Float)
private class Star(val x: Float, val y: Float, val size: Float, val seed: Float)

private fun buildDust(n: Int): List<Dust> {
    val r = Random(42)
    return List(n) { i ->
        Dust(
            t = r.nextFloat(),
            seed = r.nextFloat() * 6.2832f,
            arm = i % 2,
            speed = 0.7f + r.nextFloat() * 0.6f,
            size = 0.9f + r.nextFloat() * 1.6f
        )
    }
}

private fun buildStars(n: Int): List<Star> {
    val r = Random(9)
    return List(n) { Star(r.nextFloat(), r.nextFloat(), 0.5f + r.nextFloat() * 1.0f, r.nextFloat() * 6.2832f) }
}

@Composable
fun ConnectButton(
    state: VpnState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Weak phones get fewer particles, so the animation stays smooth.
    val lowEnd = remember {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
    val dust = remember(lowEnd) { buildDust(if (lowEnd) 30 else 60) }
    val stars = remember(lowEnd) { buildStars(if (lowEnd) 14 else 32) }

    val connected = state == VpnState.Connected
    val connecting = state == VpnState.Connecting
    val primary = MaterialTheme.colorScheme.primary
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    // On a light background everything is drawn stronger and darker, so the shape is clearly visible.
    val boost = if (isLight) 1.6f else 1f
    val silver = if (isLight) Color(0xFF3B3F4A) else Color(0xFFC0C4CC)
    val starColor = if (isLight) Color(0xFF5E626D) else Color.White

    val accent by animateColorAsState(
        targetValue = primary,
        animationSpec = tween(450),
        label = "accent"
    )
    val intensity by animateFloatAsState(
        targetValue = if (connected) 1f else if (connecting) 0.7f else 0.3f,
        animationSpec = tween(600),
        label = "intensity"
    )
    val speed by animateFloatAsState(
        targetValue = when {
            connecting -> 3f
            connected -> 0.9f
            else -> 0.35f
        },
        animationSpec = tween(700),
        label = "speed"
    )
    val speedNow = rememberUpdatedState(speed)
    val clock by produceState(initialValue = 0f) {
        var last = withFrameNanos { it }
        var phase = 0f
        while (true) {
            withFrameNanos { frame ->
                val dt = ((frame - last) / 1_000_000_000f).coerceAtMost(0.05f)
                last = frame
                phase += dt * speedNow.value
                value = phase
            }
        }
    }

    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = 600f),
        label = "press"
    )

    Box(
        modifier = modifier
            .size(200.dp)
            .graphicsLayer {
                // Breathing while disconnected; read in the draw phase, so no recomposition per frame.
                val breath = if (!connected && !connecting) 1f + 0.015f * sin(clock * 2f) else 1f
                scaleX = press * breath
                scaleY = press * breath
            }
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(200.dp)) {
            val t = clock
            val c = center
            val r = size.minDimension / 2f

            // Ambient glow that pulses slowly.
            val glowA = ((0.10f + 0.22f * intensity) * (0.8f + 0.2f * sin(t * 1.6f)) * boost).coerceAtMost(0.6f)
            drawCircle(
                brush = Brush.radialGradient(listOf(accent.copy(alpha = glowA), Color.Transparent), center = c, radius = r),
                radius = r,
                center = c
            )

            // Outline of the whole shape, so it reads well on light backgrounds.
            drawCircle(
                color = accent.copy(alpha = (0.35f * boost).coerceAtMost(1f)),
                radius = r * 0.94f,
                center = c,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Twinkling stars.
            stars.forEach { s ->
                val a = 0.25f + 0.75f * abs(sin(t * 1.2f + s.seed))
                drawCircle(
                    color = starColor.copy(alpha = (a * 0.6f * boost).coerceAtMost(1f)),
                    radius = s.size,
                    center = Offset(s.x * size.width, s.y * size.height)
                )
            }

            // Spiral dust. When connected, it flows outward like a warp.
            dust.forEach { d ->
                val flow = if (connected) ((t * 0.25f + d.seed) % 1f) * 0.35f else 0f
                val k = (d.t + flow) % 1f
                val rad = r * (0.2f + 0.72f * k)
                val ang = k * 5.0f + d.arm * PI.toFloat() + t * 0.8f * d.speed
                val x = c.x + cos(ang) * rad
                val y = c.y + sin(ang) * rad * 0.5f
                val alpha = ((0.25f + 0.75f * intensity) * (0.5f + 0.5f * k) * boost).coerceAtMost(1f)
                drawCircle(
                    color = lerp(silver, accent, k).copy(alpha = alpha),
                    radius = d.size * (0.7f + 0.5f * intensity),
                    center = Offset(x, y)
                )
            }

            // Two orbit rings turning in opposite directions.
            rotate(t * 22f, c) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Color.Transparent, accent, Color.Transparent, Color.Transparent),
                        center = c
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(c.x - r * 0.9f, c.y - r * 0.9f),
                    size = Size(r * 1.8f, r * 1.8f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            rotate(-t * 38f, c) {
                drawArc(
                    color = accent.copy(alpha = (0.55f * intensity * boost).coerceAtMost(1f)),
                    startAngle = 0f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = Offset(c.x - r * 0.68f, c.y - r * 0.68f),
                    size = Size(r * 1.36f, r * 1.36f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Energy waves while connected.
            if (connected) {
                for (i in 0..2) {
                    val p = (t * 0.4f + i / 3f) % 1f
                    drawCircle(
                        color = accent.copy(alpha = ((1f - p) * 0.5f * boost).coerceAtMost(1f)),
                        radius = r * (0.42f + 0.56f * p),
                        center = c,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }

            // Core.
            drawCircle(
                brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.25f * intensity), Color.Transparent), center = c, radius = r * 0.42f),
                radius = r * 0.42f,
                center = c
            )
            drawCircle(color = Color(0xFF07070A), radius = r * 0.4f, center = c)
            drawCircle(
                color = accent.copy(alpha = 0.35f + 0.65f * intensity),
                radius = r * 0.4f,
                center = c,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        Icon(
            imageVector = Icons.Default.PowerSettingsNew,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(34.dp)
        )
    }
}
