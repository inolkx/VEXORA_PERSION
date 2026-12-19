package com.vexora.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/** Measures the time to open a TCP connection to the server. This is not ICMP ping. */
object TcpPing {
    suspend fun measure(host: String, port: Int, timeoutMs: Int = 3000): Long? =
        withContext(Dispatchers.IO) {
            runCatching {
                Socket().use { socket ->
                    val start = System.nanoTime()
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                    (System.nanoTime() - start) / 1_000_000
                }
            }.getOrNull()
        }
}
