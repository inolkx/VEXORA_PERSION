package com.vexora.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.core.content.ContextCompat
import com.vexora.app.ui.Onboarding
import com.vexora.app.ui.UiPrefs
import com.vexora.app.ui.UiState
import com.vexora.app.ui.VexoraApp
import com.vexora.app.ui.theme.VexoraTheme
import com.vexora.app.ui.theme.accentColorOf
import com.vexora.app.vpn.AppViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()
    private lateinit var permissionLauncher: ActivityResultLauncher<Intent>
    private lateinit var notificationLauncher: ActivityResultLauncher<String>
    private var notificationDone: (() -> Unit)? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(UiPrefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        UiState.load(this)
        permissionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                viewModel.toggleConnection(::requestPermission)
            }
        }
        notificationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.checkAlerts()
            notificationDone?.invoke()
            notificationDone = null
        }
        // Android 13 and later need this permission before any notification can be shown.
        // On a fresh install the welcome steps ask for it, with an explanation.
        if (UiState.onboarded && !hasNotificationPermission()) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            VexoraTheme(themeName = UiState.theme, accent = accentColorOf(UiState.accent)) {
                AnimatedContent(
                    targetState = UiState.onboarded,
                    transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(300)) },
                    label = "root"
                ) { done ->
                    if (done) {
                        VexoraApp(viewModel = viewModel, onNeedPermission = ::requestPermission)
                    } else {
                        Onboarding(
                            viewModel = viewModel,
                            requestNotifications = ::requestNotifications,
                            onFinished = {
                                UiPrefs.setOnboarded(this@MainActivity, true)
                                UiState.onboarded = true
                            }
                        )
                    }
                }
            }
        }
        if (intent?.action == ACTION_CONNECT) {
            viewModel.connectFromTile(::requestPermission)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkAlerts()
    }

    private fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Asks for the notification permission, then calls [done] (also when it is already granted). */
    private fun requestNotifications(done: () -> Unit) {
        if (hasNotificationPermission()) {
            done()
        } else {
            notificationDone = done
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requestPermission(intent: Intent) {
        permissionLauncher.launch(intent)
    }

    companion object {
        const val ACTION_CONNECT = "com.vexora.app.action.CONNECT"
    }
}
