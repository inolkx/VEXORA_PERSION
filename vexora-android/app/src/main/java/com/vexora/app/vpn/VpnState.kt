package com.vexora.app.vpn

sealed interface VpnState {
    data object Disconnected : VpnState
    data object Connecting : VpnState
    data object Connected : VpnState
    /** The engine is missing; the UI must say so instead of faking a connection. */
    data object EngineUnavailable : VpnState
}
