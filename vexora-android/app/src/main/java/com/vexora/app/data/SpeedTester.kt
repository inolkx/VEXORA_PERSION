package com.vexora.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

/** Progress of a speed test. phase is one of: idle, ping, down, up, done, error. */
data class SpeedProgress(
    val phase: String = "idle",
    val mbps: Double = 0.0,
    val pingMs: Long = 0L,
    val downMbps: Double = 0.0,
    val upMbps: Double = 0.0,
    val server: String = "",
    val detail: String = "",
    val done: Boolean = false,
    val error: Boolean = false
)

/**
 * Speed test: pings several public servers at once, uses the nearest one that works (and falls back to the
 * next one if it does not deliver data), then measures download and upload with parallel streams for a
 * fixed time, ignoring the first second. A whole test takes about 12 seconds.
 */
object SpeedTester {
    private class Server(val name: String, val pingUrl: String, val downloadUrl: String, val uploadUrl: String?)

    private val servers = listOf(
        Server(
            "Cloudflare",
            "https://speed.cloudflare.com/__down?bytes=1",
            "https://speed.cloudflare.com/__down?bytes=100000000",
            "https://speed.cloudflare.com/__up"
        ),
        Server(
            "Tele2",
            "https://speedtest.tele2.net/1KB.zip",
            "https://speedtest.tele2.net/100MB.zip",
            "https://speedtest.tele2.net/upload.php"
        ),
        Server("OVH", "https://proof.ovh.net/files/1Mb.dat", "https://proof.ovh.net/files/100Mb.dat", null),
        Server("Hetzner", "https://speed.hetzner.de/100MB.bin", "https://speed.hetzner.de/100MB.bin", null),
        Server("CacheFly", "https://cachefly.cachefly.net/10mb.test", "https://cachefly.cachefly.net/100mb.test", null),
        Server("ThinkBroadband", "https://download.thinkbroadband.com/5MB.zip", "https://download.thinkbroadband.com/100MB.zip", null)
    )

    private const val DOWNLOAD_SECONDS = 6
    private const val UPLOAD_SECONDS = 4
    private const val WARMUP_NANOS = 1_000_000_000L
    private const val NO_DATA_NANOS = 2_500_000_000L
    private const val DOWNLOAD_STREAMS = 4
    private const val UPLOAD_STREAMS = 3
    private const val UPLOAD_CHUNK = 1_000_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(SpeedProgress())
    val state: StateFlow<SpeedProgress> = _state.asStateFlow()

    @Volatile
    private var lastError = ""

    private fun isBusy(phase: String) = phase == "ping" || phase == "down" || phase == "up"

    /** Starts a test unless one is already running. It keeps running if the screen is left. */
    fun start() {
        if (isBusy(_state.value.phase)) return
        _state.value = SpeedProgress(phase = "ping")
        scope.launch {
            lastError = ""
            // 1) ping every server at once, keep the ones that answer, nearest first
            val reachable = coroutineScope {
                servers.map { s -> async { s to ping(s) } }.awaitAll()
            }.filter { it.second != null }.sortedBy { it.second }
            if (reachable.isEmpty()) {
                fail("ping: $lastError")
                return@launch
            }

            // 2) download: the nearest server, and if it gives no data, the next ones
            var chosen: Server? = null
            var chosenPing = 0L
            var down = 0.0
            for ((server, pingMs) in reachable.take(3)) {
                _state.value = SpeedProgress(phase = "down", pingMs = pingMs ?: 0L, server = server.name)
                val result = measure(DOWNLOAD_STREAMS, DOWNLOAD_SECONDS, { mbps ->
                    _state.value = _state.value.copy(phase = "down", mbps = mbps)
                }) { deadline, counter -> downloadWork(server.downloadUrl, deadline, counter) }
                if (result != null) {
                    chosen = server
                    chosenPing = pingMs ?: 0L
                    down = result
                    break
                }
            }
            val server = chosen
            if (server == null) {
                fail("download: $lastError")
                return@launch
            }
            _state.value = _state.value.copy(phase = "up", downMbps = down, mbps = 0.0)

            // 3) upload, on the same server or the nearest one that accepts uploads
            val uploadServer = if (server.uploadUrl != null) server
            else reachable.map { it.first }.firstOrNull { it.uploadUrl != null }
            var up = 0.0
            if (uploadServer != null) {
                val uploadUrl = uploadServer.uploadUrl ?: ""
                up = measure(UPLOAD_STREAMS, UPLOAD_SECONDS, { mbps ->
                    _state.value = _state.value.copy(phase = "up", mbps = mbps)
                }) { deadline, counter -> uploadWork(uploadUrl, deadline, counter) } ?: 0.0
            }
            _state.value = SpeedProgress(
                phase = "done", pingMs = chosenPing, downMbps = down, upMbps = up, server = server.name, done = true
            )
        }
    }

    private fun fail(detail: String) {
        _state.value = SpeedProgress(phase = "error", error = true, detail = detail)
    }

    /** Warm-up request first (it opens the connection), then the best of three on that connection. */
    private fun ping(server: Server): Long? {
        if (!probe(server.pingUrl)) return null
        val samples = mutableListOf<Long>()
        repeat(3) {
            val start = System.nanoTime()
            if (probe(server.pingUrl)) samples.add(((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L))
        }
        return samples.minOrNull()
    }

    /** Asks for the first byte only. If the server ignores that and sends a big file, the body is not read. */
    private fun probe(url: String): Boolean = try {
        val conn = open(url)
        conn.requestMethod = "GET"
        conn.setRequestProperty("Range", "bytes=0-0")
        val ok = conn.responseCode in 200..299
        if (conn.contentLengthLong in 0L..4096L) {
            runCatching { conn.inputStream.use { it.readBytes() } }
        } else {
            conn.disconnect()
        }
        ok
    } catch (e: Exception) {
        lastError = describe(e)
        false
    }

    /**
     * Runs [workers] parallel workers until the deadline and returns the average speed in Mbps,
     * ignoring the first second. Returns null if no data arrives. [onProgress] gets a smoothed live value.
     */
    private suspend fun measure(
        workers: Int,
        seconds: Int,
        onProgress: (Double) -> Unit,
        work: (Long, AtomicLong) -> Unit
    ): Double? {
        val counter = AtomicLong(0)
        val startNs = System.nanoTime()
        val deadline = startNs + seconds * 1_000_000_000L
        repeat(workers) {
            scope.launch {
                try {
                    work(deadline, counter)
                } catch (e: Exception) {
                    lastError = describe(e)
                }
            }
        }
        var prevBytes = 0L
        var prevNs = startNs
        var live = 0.0
        var warmBytes = -1L
        var warmNs = 0L
        while (System.nanoTime() < deadline) {
            delay(250)
            val now = System.nanoTime()
            val bytes = counter.get()
            if (bytes == 0L && now - startNs > NO_DATA_NANOS) return null
            val instant = mbps(bytes - prevBytes, now - prevNs)
            live = if (live == 0.0) instant else live * 0.6 + instant * 0.4
            onProgress(live)
            prevBytes = bytes
            prevNs = now
            if (warmBytes < 0 && now - startNs >= WARMUP_NANOS) {
                warmBytes = bytes
                warmNs = now
            }
        }
        val endNs = System.nanoTime()
        val endBytes = counter.get()
        if (endBytes <= 0L) return null
        return if (warmBytes >= 0 && endNs > warmNs) mbps(endBytes - warmBytes, endNs - warmNs)
        else mbps(endBytes, endNs - startNs)
    }

    private fun downloadWork(url: String, deadline: Long, counter: AtomicLong) {
        val buf = ByteArray(65536)
        while (System.nanoTime() < deadline) {
            val conn = open(url)
            try {
                conn.inputStream.use { input ->
                    while (System.nanoTime() < deadline) {
                        val n = input.read(buf)
                        if (n < 0) break
                        counter.addAndGet(n.toLong())
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun uploadWork(url: String, deadline: Long, counter: AtomicLong) {
        val chunk = ByteArray(UPLOAD_CHUNK)
        while (System.nanoTime() < deadline) {
            val conn = open(url)
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(UPLOAD_CHUNK)
            conn.setRequestProperty("Content-Type", "application/octet-stream")
            conn.outputStream.use { it.write(chunk) }
            val code = conn.responseCode
            (if (code in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes() }
            if (code !in 200..299) throw IOException("HTTP $code")
            counter.addAndGet(UPLOAD_CHUNK.toLong())
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            useCaches = false
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) VEXORA")
        }

    private fun describe(e: Exception): String =
        e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")

    private fun mbps(bytes: Long, nanos: Long): Double =
        if (nanos <= 0L) 0.0 else bytes * 8.0 / (nanos / 1_000_000_000.0) / 1_000_000.0
}
