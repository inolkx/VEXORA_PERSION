package com.vexora.app.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class BgStar(val x: Float, val y: Float, val size: Float, val seed: Float)
private class BgDust(val t: Float, val seed: Float, val arm: Int, val size: Float)

private fun buildBgStars(n: Int): List<BgStar> {
    val r = Random(77)
    return List(n) { BgStar(r.nextFloat(), r.nextFloat(), 0.5f + r.nextFloat() * 1.4f, r.nextFloat() * 6.2832f) }
}

private fun buildBgDust(n: Int): List<BgDust> {
    val r = Random(21)
    return List(n) { i -> BgDust(r.nextFloat(), r.nextFloat() * 6.2832f, i % 2, 0.8f + r.nextFloat() * 1.6f) }
}

/** A starfield with a drifting spiral that covers the whole screen behind the content. */
@Composable
fun GalaxyBackground(connected: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lowEnd = remember {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
    val stars = remember(lowEnd) { buildBgStars(if (lowEnd) 24 else 60) }
    val dust = remember(lowEnd) { buildBgDust(if (lowEnd) 24 else 60) }
    val primary = MaterialTheme.colorScheme.primary
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val starColor = if (isLight) Color(0xFF5E626D) else Color.White
    val boost = if (isLight) 1.4f else 1f

    val rate by animateFloatAsState(
        targetValue = if (connected) 1.6f else 0.6f,
        animationSpec = tween(900),
        label = "bgRate"
    )
    val rateNow = rememberUpdatedState(rate)
    val clock by produceState(initialValue = 0f) {
        var last = withFrameNanos { it }
        var phase = 0f
        var sinceEmit = 0f
        while (true) {
            withFrameNanos { frame ->
                val dt = ((frame - last) / 1_000_000_000f).coerceAtMost(0.05f)
                last = frame
                phase += dt * rateNow.value
                sinceEmit += dt
                if (sinceEmit >= 0.033f) {
                    sinceEmit = 0f
                    value = phase
                }
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = clock
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.28f
        val radius = w * 0.95f

        drawCircle(
            brush = Brush.radialGradient(
                listOf(primary.copy(alpha = (0.14f * boost).coerceAtMost(0.5f)), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius
            ),
            radius = radius,
            center = Offset(cx, cy)
        )

        stars.forEach { s ->
            val a = 0.2f + 0.8f * abs(sin(t * 1.1f + s.seed))
            drawCircle(
                color = starColor.copy(alpha = (a * 0.45f * boost).coerceAtMost(1f)),
                radius = s.size,
                center = Offset(s.x * w, s.y * h)
            )
        }

        dust.forEach { d ->
            val k = (d.t + t * 0.05f) % 1f
            val rad = radius * (0.12f + 0.85f * k)
            val ang = k * 5f + d.arm * PI.toFloat() + t * 0.25f
            val x = cx + cos(ang) * rad
            val y = cy + sin(ang) * rad * 0.55f
            drawCircle(
                color = primary.copy(alpha = ((0.10f + 0.3f * (1f - k)) * boost).coerceAtMost(0.8f)),
                radius = d.size,
                center = Offset(x, y)
            )
        }
    }
}
