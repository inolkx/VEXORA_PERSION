package com.vexora.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Shrinks while pressed and springs back with a bounce, with a light tap. Read in the draw phase, so it is cheap. */
@Composable
fun Modifier.pressScale(src: MutableInteractionSource): Modifier {
    val haptic = LocalHapticFeedback.current
    val pressed by src.collectIsPressedAsState()
    LaunchedEffect(pressed) {
        if (pressed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    val s by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.38f, stiffness = 650f),
        label = "press"
    )
    return this.graphicsLayer {
        scaleX = s
        scaleY = s
        alpha = 1f - (1f - s) * 2f
    }
}

/** A soft bubble spreads from the touch point and fades. Put it after clip(), so it stays inside the shape. */
@Composable
fun Modifier.pressBubble(src: MutableInteractionSource, color: Color = Color.White): Modifier {
    val progress = remember { Animatable(1f) }
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(src) {
        src.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) {
                origin = interaction.pressPosition
                progress.snapTo(0f)
                progress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            }
        }
    }
    return this.drawWithContent {
        drawContent()
        val p = progress.value
        if (p < 1f && origin.isSpecified) {
            drawCircle(
                color = color.copy(alpha = (1f - p) * 0.30f),
                radius = size.maxDimension * (0.2f + 0.9f * p),
                center = origin
            )
        }
    }
}

@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val src = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier.pressScale(src).clip(CircleShape).pressBubble(src, Color.White),
        enabled = enabled,
        interactionSource = src,
        content = content
    )
}

@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val src = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.pressScale(src).clip(CircleShape).pressBubble(src, MaterialTheme.colorScheme.primary),
        enabled = enabled,
        interactionSource = src,
        content = content
    )
}
