package com.vexora.app.vpn
import android.os.SystemClock
import kotlinx.coroutines.withTimeoutOrNull

import android.app.Application
import java.net.HttpURLConnection
import java.net.URL
import android.content.Intent
import android.net.VpnService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vexora.app.data.AppPrefs
import com.vexora.app.data.ExpiryAlerts
import com.vexora.app.data.AppSettings
import com.vexora.app.data.ConnectionRecord
import com.vexora.app.data.ServerConfig
import com.vexora.app.data.ServerParser
import com.vexora.app.data.Subscription
import com.vexora.app.data.SubscriptionFetcher
import com.vexora.app.data.NetSpeed
import com.vexora.app.data.TcpPing
import com.vexora.app.data.VpnPrefs
import com.vexora.app.data.TraceLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPrefs(application)
    private val engine: VpnEngine = SingBoxEngine(application)

    val vpnState: StateFlow<VpnState> = engine.state

    val servers: StateFlow<List<ServerConfig>> =
        prefs.servers
            .map { list -> list.filterNot { ServerParser.isInfoNode(it) } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val subscriptions: StateFlow<List<Subscription>> =
        prefs.subscriptions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val selectedId: StateFlow<String?> =
        prefs.selectedId.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Finished VPN sessions, newest first. */
    val history: StateFlow<List<ConnectionRecord>> =
        prefs.history.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Null until DataStore has loaded, so screens never show default values by mistake.
    val settings: StateFlow<AppSettings?> =
        prefs.settings.map<AppSettings, AppSettings?> { it }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _pings = MutableStateFlow<Map<String, Long?>>(emptyMap())
    val pings: StateFlow<Map<String, Long?>> = _pings.asStateFlow()

    private val _pinging = MutableStateFlow<Set<String>>(emptySet())
    val pinging: StateFlow<Set<String>> = _pinging.asStateFlow()

    /** Connects or disconnects. [onNeedPermission] is called when Android asks the user to allow the VPN. */
    private val _traffic = MutableStateFlow(0L to 0L)
    /** Bytes downloaded and uploaded through the tunnel in the current connection. */
    val traffic: StateFlow<Pair<Long, Long>> = _traffic.asStateFlow()

    private val _realDelay = MutableStateFlow<Long?>(null)
    /** Delay measured through the tunnel while connected. */
    val realDelay: StateFlow<Long?> = _realDelay.asStateFlow()

    init {
        viewModelScope.launch { subscriptions.collect { ExpiryAlerts.check(getApplication(), it) } }
        viewModelScope.launch {
            var wasConnected = false
            var session: ConnectionRecord? = null
            while (true) {
                delay(1000)
                val connected = vpnState.value == VpnState.Connected
                if (connected && !wasConnected) {
                    NetSpeed.reset()
                    NetSpeed.delta()
                    _traffic.value = 0L to 0L
                    // Start recording a session for the history.
                    val server = servers.value.firstOrNull { it.id == selectedId.value }
                        ?: servers.value.firstOrNull()
                    session = ConnectionRecord(
                        id = java.util.UUID.randomUUID().toString(),
                        serverName = server?.name ?: "?",
                        protocol = server?.protocol ?: "",
                        startedAt = System.currentTimeMillis(),
                        endedAt = 0L,
                        downBytes = 0L,
                        upBytes = 0L
                    )
                }
                if (connected) {
                    NetSpeed.delta()?.let { (down, up) ->
                        val cur = _traffic.value
                        _traffic.value = (cur.first + down) to (cur.second + up)
                    }
                }
                if (!connected && wasConnected) {
                    // Save the finished session with its traffic totals.
                    session?.let { started ->
                        val (down, up) = _traffic.value
                        prefs.addHistoryRecord(
                            started.copy(
                                endedAt = System.currentTimeMillis(),
                                downBytes = down,
                                upBytes = up
                            )
                        )
                    }
                    session = null
                }
                wasConnected = connected
            }
        }
        viewModelScope.launch {
            var failures = 0
            while (true) {
                if (vpnState.value == VpnState.Connected) {
                    val ms = measureRealDelay()
                    if (ms != null) {
                        _realDelay.value = ms
                        failures = 0
                    } else {
                        failures++
                        if (failures >= 3) {
                            failures = 0
                            _realDelay.value = null
                            if (settings.value?.autoSwitch == true) switchToBest() else reconnectTo(null)
                        }
                    }
                    delay(15_000)
                } else {
                    failures = 0
                    _realDelay.value = null
                    delay(2_000)
                }
            }
        }
    }

    private suspend fun waitUntilDisconnected() {
        withTimeoutOrNull(5_000) { vpnState.first { it == VpnState.Disconnected || it == VpnState.EngineUnavailable } }
        delay(1_200)
    }

    /** Disconnects, then connects to the given server (or the selected one). */
    private suspend fun reconnectTo(serverId: String?) {
        engine.disconnect()
        waitUntilDisconnected()
        val server = servers.value.firstOrNull { it.id == (serverId ?: selectedId.value) }
            ?: servers.value.firstOrNull() ?: return
        val current = settings.value ?: return
        if (VpnService.prepare(getApplication()) == null) engine.connect(server, current)
    }

    /** Requests a small page through the tunnel and measures how long it takes. */
    private suspend fun measureRealDelay(): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("http://connectivitycheck.gstatic.com/generate_204").openConnection() as HttpURLConnection
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            val start = System.nanoTime()
            val code = conn.responseCode
            val ms = (System.nanoTime() - start) / 1_000_000
            conn.disconnect()
            if (code == 204 || code in 200..399) ms else null
        }.getOrNull()
    }

    fun toggleConnection(onNeedPermission: (Intent) -> Unit) {
        viewModelScope.launch {
            when (vpnState.value) {
                VpnState.Connected, VpnState.Connecting -> engine.disconnect()
                VpnState.Disconnected, VpnState.EngineUnavailable -> {
                    TraceLog.reset(getApplication())
                    TraceLog.log(getApplication(), "tap: connect requested")
                    val server = servers.value.firstOrNull { it.id == selectedId.value }
                        ?: servers.value.firstOrNull()
                        ?: return@launch
                    val current = settings.value ?: return@launch
                    val permission = VpnService.prepare(getApplication())
                    TraceLog.log(getApplication(), "tap: permission needed=${permission != null}")
                    if (permission != null) {
                        onNeedPermission(permission)
                    } else {
                        connectWithFallback(server, current)
                    }
                }
            }
        }
    }

    /** Called when the app is opened: shows expiry or low-data alerts if needed. */
    fun checkAlerts() {
        ExpiryAlerts.check(getApplication(), subscriptions.value)
    }

    /** Connect request from the quick settings tile. */
    fun connectFromTile(onNeedPermission: (Intent) -> Unit) {
        viewModelScope.launch {
            val current = withTimeoutOrNull(5_000) { settings.filterNotNull().first() } ?: return@launch
            if (vpnState.value == VpnState.Connected || vpnState.value == VpnState.Connecting) return@launch
            val list = prefs.servers.first().filterNot { ServerParser.isInfoNode(it) }
            if (list.isEmpty()) return@launch
            val id = prefs.selectedId.first()
            val server = list.firstOrNull { it.id == id } ?: list.first()
            val permission = VpnService.prepare(getApplication())
            if (permission != null) onNeedPermission(permission) else connectWithFallback(server, current)
        }
    }

    /** Connects; if that fails, tries the best other server once (when auto switch is on). */
    private suspend fun connectWithFallback(server: ServerConfig, current: AppSettings) {
        engine.connect(server, current)
        if (!current.autoSwitch || vpnState.value != VpnState.EngineUnavailable) return
        val others = servers.value.filter { it.id != server.id }
        if (others.isEmpty()) return
        val results = runPings(others)
        val nextId = results.entries.filter { it.value != null }.minByOrNull { it.value!! }?.key ?: return
        val next = others.firstOrNull { it.id == nextId } ?: return
        delay(1_500)
        prefs.selectServer(nextId)
        engine.connect(next, current)
    }

    /** Picks the best working server other than the current one and reconnects to it. */
    private suspend fun switchToBest() {
        val currentId = selectedId.value
        val results = runPings(servers.value.filter { it.id != currentId })
        val best = results.entries.filter { it.value != null }.minByOrNull { it.value!! }?.key
        if (best != null) prefs.selectServer(best)
        reconnectTo(best)
    }

    fun addServerLink(link: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(prefs.addServerLink(link)) }
    }

    fun fetchSubscription(url: String, existingId: String?, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = runCatching {
                val result = withContext(Dispatchers.IO) { SubscriptionFetcher.fetch(url) }
                prefs.saveSubscription(url, result, existingId)
            }.isSuccess
            onResult(ok)
        }
    }

    fun deleteSubscription(id: String) {
        viewModelScope.launch { prefs.deleteSubscription(id) }
    }

    fun selectServer(id: String) {
        viewModelScope.launch {
            prefs.selectServer(id)
            val state = vpnState.value
            if (state == VpnState.Connected || state == VpnState.Connecting) reconnectTo(id)
        }
    }

    fun deleteServer(id: String) {
        viewModelScope.launch { prefs.deleteServer(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { prefs.clearHistory() }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val app = getApplication<Application>()
        val next = transform(settings.value ?: AppSettings())
        VpnPrefs.setKillSwitch(app, next.killSwitch)
        VpnPrefs.setSplitOn(app, next.splitTunneling)
        viewModelScope.launch { prefs.updateSettings(transform) }
    }

    /** Tests every server, selects the fastest one and connects to it. */
    fun autoConnect(onNeedPermission: (Intent) -> Unit) {
        viewModelScope.launch {
            when (vpnState.value) {
                VpnState.Connected, VpnState.Connecting -> engine.disconnect()
                VpnState.Disconnected, VpnState.EngineUnavailable -> {
                    val list = servers.value
                    if (list.isEmpty()) return@launch
                    val results = runPings(list)
                    val best = results.entries.filter { it.value != null }.minByOrNull { it.value!! }?.key
                    val chosen = list.firstOrNull { it.id == best } ?: list.first()
                    prefs.selectServer(chosen.id)
                    val current = settings.value ?: return@launch
                    val permission = VpnService.prepare(getApplication())
                    if (permission != null) {
                        onNeedPermission(permission)
                    } else {
                        engine.connect(chosen, current)
                    }
                }
            }
        }
    }

    private var lastRefresh = 0L

    /**
     * Refreshes every subscription (usage and servers) and then tests all servers.
     * Without [force] it is skipped if it ran less than 45 seconds ago.
     */
    fun pingAll(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastRefresh < 45_000L) return
        lastRefresh = now
        viewModelScope.launch {
            val st = settings.filterNotNull().first()
            if (force || st.autoUpdateSubs) refreshSubscriptions(st)
            if (force || st.autoPing) {
                val list = prefs.servers.first().filterNot { ServerParser.isInfoNode(it) }
                runPings(list)
            }
        }
    }

    /** Reconnects now (used by the logs screen, so a changed log level applies). */
    fun reconnectNow() {
        viewModelScope.launch {
            val state = vpnState.value
            if (state == VpnState.Connected || state == VpnState.Connecting) reconnectTo(null)
        }
    }

    suspend fun exportBackup(): String = prefs.exportBackup()

    fun importBackup(raw: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(prefs.importBackup(raw.trim())) }
    }

    private suspend fun refreshSubscriptions(st: AppSettings) {
        for (sub in prefs.subscriptions.first()) {
            runCatching {
                val result = withContext(Dispatchers.IO) { SubscriptionFetcher.fetch(sub.url) }
                prefs.saveSubscription(sub.url, result, sub.id)
            }
        }
        if (st.autoDeleteExpired) {
            val nowSec = System.currentTimeMillis() / 1000
            for (sub in prefs.subscriptions.first()) {
                if (sub.expire > 0 && nowSec - sub.expire > 30L * 86400) prefs.deleteSubscription(sub.id)
            }
        }
    }

    fun selectFastest() {
        viewModelScope.launch {
            val results = runPings(servers.value)
            results.entries
                .filter { it.value != null }
                .minByOrNull { it.value!! }
                ?.let { prefs.selectServer(it.key) }
        }
    }

    /** Three tries; the median is used, and null only if all three fail. */
    private suspend fun measureServer(s: ServerConfig): Long? {
        val endpoint = ServerParser.endpoint(s.link) ?: return null
        val timeout = (settings.value?.pingTimeoutSec ?: 3) * 1000
        val samples = mutableListOf<Long>()
        repeat(3) { TcpPing.measure(endpoint.first, endpoint.second, timeout)?.let { samples.add(it) } }
        return if (samples.isEmpty()) null else samples.sorted()[samples.size / 2]
    }

    private suspend fun runPings(list: List<ServerConfig>): Map<String, Long?> {
        if (list.isEmpty()) return emptyMap()
        _pinging.update { it + list.map { s -> s.id } }
        return coroutineScope {
            list.map { s ->
                async {
                    val ms = measureServer(s)
                    _pings.update { it + (s.id to ms) }
                    _pinging.update { it - s.id }
                    s.id to ms
                }
            }.awaitAll().toMap()
        }
    }
}
