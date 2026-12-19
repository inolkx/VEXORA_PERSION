package com.vexora.app.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.vexora.app.data.AppSettings
import com.vexora.app.data.CoreLog
import com.vexora.app.data.ServerConfig
import com.vexora.app.data.SingBoxConfig
import com.vexora.app.data.TraceLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

class SingBoxEngine(private val context: Context) : VpnEngine {

    override val state: StateFlow<VpnState> = VpnStateBus.state

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            VpnStateBus.fromName(intent?.getStringExtra(VpnStateBus.EXTRA))?.let { VpnStateBus.set(it) }
        }
    }

    init {
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(VpnStateBus.ACTION), ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override suspend fun connect(server: ServerConfig, settings: AppSettings) {
        CoreLog.trim(context)
        for (attempt in 1..MAX_ATTEMPTS) {
            // If gVisor or mixed does not start, the next attempts use the system stack.
            val effective = if (attempt >= 2 && settings.stack != "system") settings.copy(stack = "system") else settings
            val config = SingBoxConfig.build(server, effective, CoreLog.file(context).absolutePath)
            if (config == null) {
                TraceLog.log(context, "engine: config is null (unsupported or bad link)")
                VpnStateBus.set(VpnState.EngineUnavailable)
                return
            }
            VpnStateBus.set(VpnState.Connecting)
            val started = runCatching { VexoraVpnService.start(context, config, server.name) }.isSuccess
            val result: VpnState? = if (started) {
                withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
                    VpnStateBus.state.first { it == VpnState.Connected || it == VpnState.EngineUnavailable }
                }
            } else {
                VpnState.EngineUnavailable
            }
            if (result == VpnState.Connected) return
            TraceLog.log(context, "engine: attempt $attempt failed ($result)")
            if (attempt < MAX_ATTEMPTS) delay(RETRY_DELAY_MS)
        }
        VpnStateBus.set(VpnState.EngineUnavailable)
    }

    override suspend fun disconnect() {
        TraceLog.log(context, "engine: disconnect")
        VexoraVpnService.stop(context)
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
        const val CONNECT_TIMEOUT_MS = 25_000L
        const val RETRY_DELAY_MS = 2_500L
    }
}
