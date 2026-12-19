package com.vexora.app.ui.theme
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

fun accentColorOf(name: String): Color = when (name) {
    "teal" -> Color(0xFF1ED6C7)
    "blue" -> Color(0xFF2D7FFF)
    "purple" -> Color(0xFF9B5CFF)
    "yellow" -> Color(0xFFFFC233)
    "pink" -> Color(0xFFF778B8)
    else -> VexoraRed
}

private fun onAccentOf(accent: Color): Color =
    if (accent.luminance() > 0.6f) Color(0xFF14141A) else Color.White

/** The color scheme of a theme preset, with the chosen accent. */
fun schemeFor(themeName: String, accent: Color): ColorScheme = when (themeName) {
    "light" -> lightColorScheme(
        primary = accent, onPrimary = onAccentOf(accent),
        background = Color(0xFFF5F5F7), onBackground = Color(0xFF14141A),
        surface = Color.White, onSurface = Color(0xFF14141A),
        surfaceVariant = Color(0xFFE7E7EC), onSurfaceVariant = Color(0xFF5A5E68),
        secondary = Color(0xFFE7E7EC), error = accent
    )
    "navy" -> darkColorScheme(
        primary = accent, onPrimary = onAccentOf(accent),
        background = Color(0xFF0A1420), onBackground = Color(0xFFD6E4F0),
        surface = Color(0xFF10202F), onSurface = Color(0xFFD6E4F0),
        surfaceVariant = Color(0xFF16304A), onSurfaceVariant = Color(0xFF8FA3B8),
        secondary = Color(0xFF16304A), error = accent
    )
    "redNight" -> darkColorScheme(
        primary = accent, onPrimary = onAccentOf(accent),
        background = Color(0xFF140708), onBackground = Color(0xFFF5DADD),
        surface = Color(0xFF220C0E), onSurface = Color(0xFFF5DADD),
        surfaceVariant = Color(0xFF3A1418), onSurfaceVariant = Color(0xFFC9A3A8),
        secondary = Color(0xFF3A1418), error = accent
    )
    else -> darkColorScheme(
        primary = accent, onPrimary = onAccentOf(accent),
        background = VexoraBlack, onBackground = VexoraSilver,
        surface = VexoraSurface, onSurface = VexoraSilver,
        surfaceVariant = VexoraGraphite, onSurfaceVariant = VexoraSilver,
        secondary = VexoraGraphite, error = accent
    )
}

/** Background and card colors of a preset, for the theme picker. */
fun previewOf(themeName: String): Pair<Color, Color> = when (themeName) {
    "light" -> Color(0xFFF5F5F7) to Color.White
    "navy" -> Color(0xFF0A1420) to Color(0xFF10202F)
    "redNight" -> Color(0xFF140708) to Color(0xFF220C0E)
    else -> VexoraBlack to VexoraSurface
}

/** Changing the theme or the accent animates every color of the app. */
@Composable
fun VexoraTheme(themeName: String = "dark", accent: Color = VexoraRed, content: @Composable () -> Unit) {
    val target = schemeFor(themeName, accent)
    val spec = tween<Color>(durationMillis = 550)
    val background by animateColorAsState(target.background, spec, label = "bg")
    val surface by animateColorAsState(target.surface, spec, label = "surface")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "onBg")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "onSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "surfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "onSurfaceVariant")
    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "onPrimary")
    val scheme = target.copy(
        background = background,
        surface = surface,
        onBackground = onBackground,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        primary = primary,
        onPrimary = onPrimary
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = VexoraTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(16.dp),
            small = RoundedCornerShape(20.dp),
            medium = RoundedCornerShape(24.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp)
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.background,
            contentColor = scheme.onBackground
        ) {
            content()
        }
    }
}
