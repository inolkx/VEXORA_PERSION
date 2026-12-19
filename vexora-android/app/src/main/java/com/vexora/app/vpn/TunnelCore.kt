package com.vexora.app.vpn

/** The proxy core. [LibboxCore] is the sing-box implementation. */
interface TunnelCore {
    fun start(config: String): Boolean
    fun stop()
}
