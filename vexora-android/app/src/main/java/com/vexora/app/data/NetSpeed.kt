package com.vexora.app.data

import android.net.TrafficStats
import android.os.Process
import java.io.File

/**
 * Counts the bytes that went through the network since the last call. It reads the physical
 * interfaces (the tunnel interface is skipped, so traffic is not counted twice). If that file
 * is unavailable, it falls back to this app's counters.
 */
object NetSpeed {
    private var lastRx = -1L
    private var lastTx = -1L

    fun reset() {
        lastRx = -1L
        lastTx = -1L
    }

    /** Bytes received and sent since the previous call (0 on the first call after reset). */
    fun delta(): Pair<Long, Long>? {
        val (rx, tx) = counters() ?: return null
        if (lastRx < 0L || lastTx < 0L) {
            lastRx = rx
            lastTx = tx
            return 0L to 0L
        }
        val down = (rx - lastRx).coerceAtLeast(0L)
        val up = (tx - lastTx).coerceAtLeast(0L)
        lastRx = rx
        lastTx = tx
        return down to up
    }

    private fun counters(): Pair<Long, Long>? = fromProc() ?: fromUid()

    private fun fromProc(): Pair<Long, Long>? = runCatching {
        var rx = 0L
        var tx = 0L
        var found = false
        File("/proc/net/dev").forEachLine { line ->
            val colon = line.indexOf(':')
            if (colon < 0) return@forEachLine
            val name = line.substring(0, colon).trim()
            if (name == "lo" || name.startsWith("tun") || name.startsWith("dummy")) return@forEachLine
            val cols = line.substring(colon + 1).trim().split(Regex("\\s+"))
            if (cols.size < 9) return@forEachLine
            rx += cols[0].toLong()
            tx += cols[8].toLong()
            found = true
        }
        if (found) rx to tx else null
    }.getOrNull()

    private fun fromUid(): Pair<Long, Long>? {
        val uid = Process.myUid()
        val rx = TrafficStats.getUidRxBytes(uid)
        val tx = TrafficStats.getUidTxBytes(uid)
        return if (rx >= 0L && tx >= 0L) rx to tx else null
    }

    /** Formats bytes per second for the notification, e.g. "2.2 KB/s". */
    fun formatRate(bytesPerSecond: Long): String {
        val b = bytesPerSecond.coerceAtLeast(0L).toDouble()
        return when {
            b < 1024 -> "${b.toLong()} B/s"
            b < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f KB/s", b / 1024)
            else -> String.format(java.util.Locale.US, "%.2f MB/s", b / (1024 * 1024))
        }
    }
}
