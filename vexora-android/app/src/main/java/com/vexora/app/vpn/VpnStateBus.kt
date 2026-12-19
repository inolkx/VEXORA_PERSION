package com.vexora.app.vpn

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The VPN service runs in its own process, so it sends its state to the app with a broadcast.
 * The app process receives it and updates this flow.
 */
object VpnStateBus {
    const val ACTION = "com.vexora.app.action.STATE"
    const val EXTRA = "state"

    private val _state = MutableStateFlow<VpnState>(VpnState.Disconnected)
    val state: StateFlow<VpnState> = _state.asStateFlow()

    fun set(value: VpnState) {
        _state.value = value
    }

    fun publish(context: Context, value: VpnState) {
        set(value)
        context.sendBroadcast(
            Intent(ACTION).setPackage(context.packageName).putExtra(EXTRA, value.javaClass.simpleName)
        )
    }

    fun fromName(name: String?): VpnState? = when (name) {
        "Disconnected" -> VpnState.Disconnected
        "Connecting" -> VpnState.Connecting
        "Connected" -> VpnState.Connected
        "EngineUnavailable" -> VpnState.EngineUnavailable
        else -> null
    }
}
