package com.vexora.app.ui

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vexora.app.R
import com.vexora.app.vpn.AppViewModel

enum class Tab(val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, Icons.Default.Home),
    SPEED(R.string.tab_speed, Icons.Default.Speed),
    SETTINGS(R.string.tab_settings, Icons.Default.Settings)
}

@Composable
fun VexoraApp(viewModel: AppViewModel, onNeedPermission: (Intent) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var showLogs by rememberSaveable { mutableStateOf(false) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) },
            label = "tabs"
        ) { current ->
            when (current) {
                Tab.HOME -> HomeScreen(
                    viewModel = viewModel,
                    onNeedPermission = onNeedPermission,
                    modifier = Modifier.fillMaxSize()
                )
                Tab.SPEED -> SpeedTestScreen(
                    modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 92.dp)
                )
                Tab.SETTINGS -> {
                    val loaded = settings
                    if (loaded != null) {
                        SettingsScreen(
                            settings = loaded,
                            onUpdate = viewModel::updateSettings,
                            viewModel = viewModel,
                            onOpenLogs = { showLogs = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
        GlassNavBar(
            tabs = Tab.entries,
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        AnimatedVisibility(
            visible = showLogs,
            enter = slideInVertically(tween(320)) { it / 6 } + fadeIn(tween(320)),
            exit = slideOutVertically(tween(260)) { it / 6 } + fadeOut(tween(220))
        ) {
            val loaded = settings
            if (loaded != null) {
                LogsScreen(
                    viewModel = viewModel,
                    settings = loaded,
                    onUpdate = viewModel::updateSettings,
                    onBack = { showLogs = false }
                )
            }
        }
    }
}
