package com.vexora.app.data
import kotlinx.coroutines.flow.first

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "vexora")

data class ServerConfig(
    val id: String,
    val name: String,
    val protocol: String,
    val link: String,
    val subscriptionId: String? = null
)

data class Subscription(
    val id: String,
    val name: String,
    val url: String,
    val upload: Long,
    val download: Long,
    val total: Long,
    val expire: Long,
    val updatedAt: Long
)

/** One finished VPN session: which server, when, for how long and how many bytes. */
data class ConnectionRecord(
    val id: String,
    val serverName: String,
    val protocol: String,
    val startedAt: Long,
    val endedAt: Long,
    val downBytes: Long,
    val upBytes: Long
)

data class AppSettings(
    val dns: String = "1.1.1.1",
    val mtu: Int = 1500,
    val killSwitch: Boolean = false,
    val splitTunneling: Boolean = false,
    val ipv6: Boolean = false,
    val fakeDns: Boolean = false,
    val mux: Boolean = false,
    val tlsFragment: Boolean = false,
    val pingTimeoutSec: Int = 3,
    val autoSwitch: Boolean = false,
    val autoUpdateSubs: Boolean = true,
    val autoDeleteExpired: Boolean = false,
    val groupByProtocol: Boolean = true,
    val autoPing: Boolean = true,
    val routingMode: String = "global",
    val customDns: String = "",
    val stack: String = "system",
    val fullLog: Boolean = false,
    val core: String = "libbox"
)

private object Keys {
    val SERVERS = stringPreferencesKey("servers")
    val SUBS = stringPreferencesKey("subscriptions")
    val SELECTED = stringPreferencesKey("selected")
    val HISTORY = stringPreferencesKey("history")
    val DNS = stringPreferencesKey("dns")
    val MTU = intPreferencesKey("mtu")
    val KILL = booleanPreferencesKey("kill_switch")
    val SPLIT = booleanPreferencesKey("split_tunneling")
    val IPV6 = booleanPreferencesKey("ipv6")
    val FAKE_DNS = booleanPreferencesKey("fake_dns")
    val MUX = booleanPreferencesKey("mux")
    val TLS = booleanPreferencesKey("tls_fragment")
    val PING_TIMEOUT = intPreferencesKey("ping_timeout")
    val AUTO_SWITCH = booleanPreferencesKey("auto_switch")
    val AUTO_UPDATE = booleanPreferencesKey("auto_update_subs")
    val AUTO_DELETE = booleanPreferencesKey("auto_delete_expired")
    val GROUP = booleanPreferencesKey("group_by_protocol")
    val AUTO_PING = booleanPreferencesKey("auto_ping")
    val ROUTING = stringPreferencesKey("routing_mode")
    val CUSTOM_DNS = stringPreferencesKey("custom_dns")
    val STACK = stringPreferencesKey("stack")
    val FULL_LOG = booleanPreferencesKey("full_log")
    val CORE = stringPreferencesKey("core")
}

private fun readSettings(p: Preferences) = AppSettings(
    dns = p[Keys.DNS] ?: "1.1.1.1",
    mtu = p[Keys.MTU] ?: 1500,
    killSwitch = p[Keys.KILL] ?: false,
    splitTunneling = p[Keys.SPLIT] ?: false,
    ipv6 = p[Keys.IPV6] ?: false,
    fakeDns = p[Keys.FAKE_DNS] ?: false,
    mux = p[Keys.MUX] ?: false,
    tlsFragment = p[Keys.TLS] ?: false,
    pingTimeoutSec = p[Keys.PING_TIMEOUT] ?: 3,
    autoSwitch = p[Keys.AUTO_SWITCH] ?: false,
    autoUpdateSubs = p[Keys.AUTO_UPDATE] ?: true,
    autoDeleteExpired = p[Keys.AUTO_DELETE] ?: false,
    groupByProtocol = p[Keys.GROUP] ?: true,
    autoPing = p[Keys.AUTO_PING] ?: true,
    routingMode = p[Keys.ROUTING] ?: "global",
    customDns = p[Keys.CUSTOM_DNS] ?: "",
    stack = p[Keys.STACK] ?: "system",
    fullLog = p[Keys.FULL_LOG] ?: false,
    core = p[Keys.CORE] ?: "libbox"
)

private fun encodeServers(list: List<ServerConfig>): String {
    val arr = JSONArray()
    list.forEach {
        arr.put(
            JSONObject()
                .put("id", it.id)
                .put("name", it.name)
                .put("protocol", it.protocol)
                .put("link", it.link)
                .put("sub", it.subscriptionId ?: "")
        )
    }
    return arr.toString()
}

private fun decodeServers(raw: String): List<ServerConfig> {
    val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        ServerConfig(
            id = o.getString("id"),
            name = o.getString("name"),
            protocol = o.getString("protocol"),
            link = o.getString("link"),
            subscriptionId = o.optString("sub").ifBlank { null }
        )
    }
}

private fun encodeSubs(list: List<Subscription>): String {
    val arr = JSONArray()
    list.forEach {
        arr.put(
            JSONObject()
                .put("id", it.id)
                .put("name", it.name)
                .put("url", it.url)
                .put("upload", it.upload)
                .put("download", it.download)
                .put("total", it.total)
                .put("expire", it.expire)
                .put("updatedAt", it.updatedAt)
        )
    }
    return arr.toString()
}

private fun decodeSubs(raw: String): List<Subscription> {
    val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        Subscription(
            id = o.getString("id"),
            name = o.getString("name"),
            url = o.getString("url"),
            upload = o.optLong("upload"),
            download = o.optLong("download"),
            total = o.optLong("total"),
            expire = o.optLong("expire"),
            updatedAt = o.optLong("updatedAt")
        )
    }
}

private fun hostOf(url: String): String =
    runCatching { java.net.URI(url).host }.getOrNull() ?: url

/** Newest first; only the last [HISTORY_LIMIT] sessions are kept. */
private const val HISTORY_LIMIT = 50

private fun encodeHistory(list: List<ConnectionRecord>): String {
    val arr = JSONArray()
    list.forEach {
        arr.put(
            JSONObject()
                .put("id", it.id)
                .put("server", it.serverName)
                .put("protocol", it.protocol)
                .put("startedAt", it.startedAt)
                .put("endedAt", it.endedAt)
                .put("down", it.downBytes)
                .put("up", it.upBytes)
        )
    }
    return arr.toString()
}

private fun decodeHistory(raw: String): List<ConnectionRecord> {
    val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        ConnectionRecord(
            id = o.getString("id"),
            serverName = o.getString("server"),
            protocol = o.optString("protocol"),
            startedAt = o.optLong("startedAt"),
            endedAt = o.optLong("endedAt"),
            downBytes = o.optLong("down"),
            upBytes = o.optLong("up")
        )
    }
}

private fun MutablePreferences.keepSelection(all: List<ServerConfig>) {
    val sel = this[Keys.SELECTED]
    when {
        all.isEmpty() -> remove(Keys.SELECTED)
        sel == null || all.none { it.id == sel } -> this[Keys.SELECTED] = all.first().id
    }
}

private fun MutablePreferences.writeSettings(s: AppSettings) {
    this[Keys.DNS] = s.dns
    this[Keys.MTU] = s.mtu
    this[Keys.KILL] = s.killSwitch
    this[Keys.SPLIT] = s.splitTunneling
    this[Keys.IPV6] = s.ipv6
    this[Keys.FAKE_DNS] = s.fakeDns
    this[Keys.MUX] = s.mux
    this[Keys.TLS] = s.tlsFragment
    this[Keys.PING_TIMEOUT] = s.pingTimeoutSec
    this[Keys.AUTO_SWITCH] = s.autoSwitch
    this[Keys.AUTO_UPDATE] = s.autoUpdateSubs
    this[Keys.AUTO_DELETE] = s.autoDeleteExpired
    this[Keys.GROUP] = s.groupByProtocol
    this[Keys.AUTO_PING] = s.autoPing
    this[Keys.ROUTING] = s.routingMode
    this[Keys.CUSTOM_DNS] = s.customDns
    this[Keys.STACK] = s.stack
    this[Keys.FULL_LOG] = s.fullLog
    this[Keys.CORE] = s.core
}

private fun settingsToJson(s: AppSettings): JSONObject = JSONObject()
    .put("dns", s.dns).put("mtu", s.mtu).put("killSwitch", s.killSwitch)
    .put("splitTunneling", s.splitTunneling).put("ipv6", s.ipv6).put("fakeDns", s.fakeDns)
    .put("mux", s.mux).put("tlsFragment", s.tlsFragment).put("pingTimeoutSec", s.pingTimeoutSec)
    .put("autoSwitch", s.autoSwitch).put("autoUpdateSubs", s.autoUpdateSubs)
    .put("autoDeleteExpired", s.autoDeleteExpired).put("groupByProtocol", s.groupByProtocol)
    .put("autoPing", s.autoPing).put("routingMode", s.routingMode).put("customDns", s.customDns)
    .put("stack", s.stack).put("fullLog", s.fullLog).put("core", s.core)

private fun settingsFromJson(o: JSONObject, d: AppSettings) = AppSettings(
    dns = o.optString("dns", d.dns),
    mtu = o.optInt("mtu", d.mtu),
    killSwitch = o.optBoolean("killSwitch", d.killSwitch),
    splitTunneling = o.optBoolean("splitTunneling", d.splitTunneling),
    ipv6 = o.optBoolean("ipv6", d.ipv6),
    fakeDns = o.optBoolean("fakeDns", d.fakeDns),
    mux = o.optBoolean("mux", d.mux),
    tlsFragment = o.optBoolean("tlsFragment", d.tlsFragment),
    pingTimeoutSec = o.optInt("pingTimeoutSec", d.pingTimeoutSec),
    autoSwitch = o.optBoolean("autoSwitch", d.autoSwitch),
    autoUpdateSubs = o.optBoolean("autoUpdateSubs", d.autoUpdateSubs),
    autoDeleteExpired = o.optBoolean("autoDeleteExpired", d.autoDeleteExpired),
    groupByProtocol = o.optBoolean("groupByProtocol", d.groupByProtocol),
    autoPing = o.optBoolean("autoPing", d.autoPing),
    routingMode = o.optString("routingMode", d.routingMode),
    customDns = o.optString("customDns", d.customDns),
    stack = o.optString("stack", d.stack),
    fullLog = o.optBoolean("fullLog", d.fullLog),
    core = o.optString("core", d.core)
)

/** Reads and unseals the stored servers. */
private fun MutablePreferences.readServers(): List<ServerConfig> =
    decodeServers(SecureStore.unseal(this[Keys.SERVERS] ?: "[]"))

/** Reads and unseals the stored subscriptions. */
private fun MutablePreferences.readSubs(): List<Subscription> =
    decodeSubs(SecureStore.unseal(this[Keys.SUBS] ?: "[]"))

/** Seals and stores the servers. */
private fun MutablePreferences.writeServers(list: List<ServerConfig>) {
    this[Keys.SERVERS] = SecureStore.seal(encodeServers(list))
}

/** Seals and stores the subscriptions. */
private fun MutablePreferences.writeSubs(list: List<Subscription>) {
    this[Keys.SUBS] = SecureStore.seal(encodeSubs(list))
}

class AppPrefs(private val context: Context) {

    val servers: Flow<List<ServerConfig>> =
        context.dataStore.data.map { decodeServers(SecureStore.unseal(it[Keys.SERVERS] ?: "[]")) }

    val subscriptions: Flow<List<Subscription>> =
        context.dataStore.data.map { decodeSubs(SecureStore.unseal(it[Keys.SUBS] ?: "[]")) }

    val selectedId: Flow<String?> = context.dataStore.data.map { it[Keys.SELECTED] }

    val settings: Flow<AppSettings> = context.dataStore.data.map { readSettings(it) }

    /** Finished VPN sessions, newest first. */
    val history: Flow<List<ConnectionRecord>> =
        context.dataStore.data.map { decodeHistory(it[Keys.HISTORY] ?: "[]") }

    /** Appends a finished session and drops anything beyond [HISTORY_LIMIT]. */
    suspend fun addHistoryRecord(record: ConnectionRecord) {
        context.dataStore.edit { p ->
            val all = listOf(record) + decodeHistory(p[Keys.HISTORY] ?: "[]")
            p[Keys.HISTORY] = encodeHistory(all.take(HISTORY_LIMIT))
        }
    }

    suspend fun clearHistory() {
        context.dataStore.edit { p -> p[Keys.HISTORY] = "[]" }
    }

    suspend fun addServerLink(link: String): Boolean {
        val server = ServerParser.parse(link) ?: return false
        context.dataStore.edit { p ->
            val all = p.readServers() + server
            p.writeServers(all)
            p.keepSelection(all)
        }
        return true
    }

    suspend fun saveSubscription(url: String, result: SubscriptionResult, existingId: String?) {
        val id = existingId ?: UUID.randomUUID().toString()
        val sub = Subscription(
            id = id,
            name = hostOf(url),
            url = url,
            upload = result.upload,
            download = result.download,
            total = result.total,
            expire = result.expire,
            updatedAt = System.currentTimeMillis()
        )
        val fresh = result.servers.map { it.copy(subscriptionId = id) }
        context.dataStore.edit { p ->
            val subs = p.readSubs()
            p.writeSubs(
                if (subs.any { it.id == id }) subs.map { if (it.id == id) sub else it } else subs + sub
            )
            val all = p.readServers().filterNot { it.subscriptionId == id } + fresh
            p.writeServers(all)
            p.keepSelection(all)
        }
    }

    suspend fun deleteSubscription(id: String) {
        context.dataStore.edit { p ->
            p.writeSubs(p.readSubs().filterNot { it.id == id })
            val all = p.readServers().filterNot { it.subscriptionId == id }
            p.writeServers(all)
            p.keepSelection(all)
        }
    }

    suspend fun deleteServer(id: String) {
        context.dataStore.edit { p ->
            val all = p.readServers().filterNot { it.id == id }
            p.writeServers(all)
            p.keepSelection(all)
        }
    }

    suspend fun selectServer(id: String) {
        context.dataStore.edit { it[Keys.SELECTED] = id }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p -> p.writeSettings(transform(readSettings(p))) }
    }

    /** All servers, subscriptions, the selected server and the settings as one JSON text. */
    suspend fun exportBackup(): String {
        val p = context.dataStore.data.first()
        // Exports stay plain text on purpose: a backup is meant to be pasted somewhere else.
        return JSONObject()
            .put("version", 1)
            .put("servers", JSONArray(SecureStore.unseal(p[Keys.SERVERS] ?: "[]")))
            .put("subscriptions", JSONArray(SecureStore.unseal(p[Keys.SUBS] ?: "[]")))
            .put("selected", p[Keys.SELECTED] ?: "")
            .put("settings", settingsToJson(readSettings(p)))
            .toString()
    }

    /** Restores a backup made by [exportBackup]. Returns false if the text is not a valid backup. */
    suspend fun importBackup(raw: String): Boolean {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return false
        val serversArr = o.optJSONArray("servers") ?: return false
        val subsArr = o.optJSONArray("subscriptions") ?: return false
        val servers = decodeServers(serversArr.toString())
        val subs = decodeSubs(subsArr.toString())
        val st = o.optJSONObject("settings")
        val selected = o.optString("selected")
        context.dataStore.edit { p ->
            p.writeServers(servers)
            p.writeSubs(subs)
            if (selected.isNotBlank() && servers.any { it.id == selected }) p[Keys.SELECTED] = selected
            p.keepSelection(servers)
            if (st != null) p.writeSettings(settingsFromJson(st, readSettings(p)))
        }
        return true
    }
}
