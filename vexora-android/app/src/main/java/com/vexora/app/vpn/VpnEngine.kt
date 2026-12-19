package com.vexora.app.vpn

import com.vexora.app.data.AppSettings
import com.vexora.app.data.ServerConfig
import kotlinx.coroutines.flow.StateFlow

interface VpnEngine {
    val state: StateFlow<VpnState>
    suspend fun connect(server: ServerConfig, settings: AppSettings)
    suspend fun disconnect()
}
