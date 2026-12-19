package com.vexora.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.vexora.app.R
import com.vexora.app.ui.theme.previewOf
import com.vexora.app.vpn.AppViewModel

private const val STEPS = 4

/** First-run steps: language, theme, notifications, first subscription. */
@Composable
fun Onboarding(
    viewModel: AppViewModel,
    requestNotifications: (() -> Unit) -> Unit,
    onFinished: () -> Unit
) {
    var step by rememberSaveable { mutableStateOf(0) }
    val dir = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    BackHandler(enabled = step > 0) { step -= 1 }

    Box(Modifier.fillMaxSize()) {
        GalaxyBackground(connected = false)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StepDots(current = step, total = STEPS)
            Spacer(Modifier.height(28.dp))
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val forward = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(380)) { forward * dir * it / 4 } + fadeIn(tween(380))) togetherWith
                        (slideOutHorizontally(tween(300)) { -forward * dir * it / 4 } + fadeOut(tween(250)))
                },
                label = "onboardingSteps"
            ) { s ->
                when (s) {
                    0 -> LanguageStep(onNext = { step = 1 })
                    1 -> ThemeStep(onNext = { step = 2 })
                    2 -> NotificationStep(requestNotifications = requestNotifications, onNext = { step = 3 })
                    else -> SubscriptionStep(viewModel = viewModel, onFinished = onFinished)
                }
            }
        }
    }
}

@Composable
private fun StepDots(current: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until total) {
            val dotWidth by animateDpAsState(
                targetValue = if (i == current) 28.dp else 8.dp,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
                label = "dotWidth"
            )
            val dotColor by animateColorAsState(
                targetValue = if (i <= current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                animationSpec = tween(250),
                label = "dotColor"
            )
            Box(
                Modifier
                    .height(8.dp)
                    .width(dotWidth)
                    .clip(RoundedCornerShape(50))
                    .background(dotColor)
            )
        }
    }
}

/** One page: an icon, a title, a short text, the content, and the buttons at the bottom. */
@Composable
private fun StepFrame(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit,
    bottom: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(24.dp))
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content()
        }
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            bottom()
        }
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit, leading: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val background by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        animationSpec = tween(250),
        label = "optionBg"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(src)
            .clip(RoundedCornerShape(24.dp))
            .background(background)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun LanguageStep(onNext: () -> Unit) {
    val context = LocalContext.current
    val activity = context.findHostActivity()
    var selected by remember { mutableStateOf(UiPrefs.language(context)) }
    // To add a language, add its strings file and one line here.
    val options = listOf("fa" to "فارسی", "en" to "English")

    StepFrame(
        icon = Icons.Default.Translate,
        title = "زبان · Language",
        subtitle = "",
        content = {
            options.forEach { (code, name) ->
                OptionRow(
                    label = name,
                    selected = selected == code,
                    onClick = {
                        if (selected != code) {
                            selected = code
                            UiPrefs.setLanguage(context, code)
                            activity?.recreate()
                        }
                    }
                ) {
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(code.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(
                text = stringResource(R.string.ob_lang_more),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
        },
        bottom = {
            AppButton(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ob_continue))
            }
        }
    )
}

@Composable
private fun ThemeStep(onNext: () -> Unit) {
    val context = LocalContext.current
    val options = listOf(
        "light" to stringResource(R.string.theme_light),
        "dark" to stringResource(R.string.theme_dark),
        "navy" to stringResource(R.string.theme_navy),
        "redNight" to stringResource(R.string.theme_red_night)
    )
    StepFrame(
        icon = Icons.Default.Palette,
        title = stringResource(R.string.ob_theme_title),
        subtitle = stringResource(R.string.ob_theme_desc),
        content = {
            options.forEach { (value, label) ->
                OptionRow(
                    label = label,
                    selected = UiState.theme == value,
                    onClick = {
                        UiState.theme = value
                        UiPrefs.setTheme(context, value)
                    }
                ) {
                    val (bg, card) = previewOf(value)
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
            }
        },
        bottom = {
            AppButton(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ob_continue))
            }
        }
    )
}

@Composable
private fun NotificationStep(requestNotifications: (() -> Unit) -> Unit, onNext: () -> Unit) {
    StepFrame(
        icon = Icons.Default.Notifications,
        title = stringResource(R.string.ob_notif_title),
        subtitle = stringResource(R.string.ob_notif_desc),
        content = {
            PointRow(stringResource(R.string.ob_notif_point1))
            PointRow(stringResource(R.string.ob_notif_point2))
        },
        bottom = {
            AppButton(onClick = { requestNotifications(onNext) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ob_allow))
            }
            TextButton(onClick = onNext) { Text(stringResource(R.string.ob_later)) }
        }
    )
}

@Composable
private fun PointRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SubscriptionStep(viewModel: AppViewModel, onFinished: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var input by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf(false) }

    StepFrame(
        icon = Icons.Default.Link,
        title = stringResource(R.string.ob_sub_title),
        subtitle = stringResource(R.string.ob_sub_desc),
        content = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; error = false },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ob_sub_hint)) },
                singleLine = true,
                isError = error,
                supportingText = { if (error) Text(stringResource(R.string.sub_invalid)) }
            )
            AppOutlinedButton(
                onClick = { clipboard.getText()?.text?.let { input = it.trim(); error = false } },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.paste))
            }
        },
        bottom = {
            AppButton(
                onClick = {
                    val text = input.trim()
                    busy = true
                    if (text.startsWith("http", ignoreCase = true)) {
                        viewModel.fetchSubscription(text, null) { ok ->
                            busy = false
                            if (ok) onFinished() else error = true
                        }
                    } else {
                        viewModel.addServerLink(text) { ok ->
                            busy = false
                            if (ok) onFinished() else error = true
                        }
                    }
                },
                enabled = input.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (busy) stringResource(R.string.sub_loading) else stringResource(R.string.ob_add))
            }
            TextButton(onClick = onFinished) { Text(stringResource(R.string.ob_skip)) }
        }
    )
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
