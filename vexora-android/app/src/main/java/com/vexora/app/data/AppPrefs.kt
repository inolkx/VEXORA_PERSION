package com.vexora.app.data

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
    val autoSwitch: Boolean = false
)

private object Keys {
    val SERVERS = stringPreferencesKey("servers")
    val SUBS = stringPreferencesKey("subscriptions")
    val SELECTED = stringPreferencesKey("selected")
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
    autoSwitch = p[Keys.AUTO_SWITCH] ?: false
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

private fun MutablePreferences.keepSelection(all: List<ServerConfig>) {
    val sel = this[Keys.SELECTED]
    when {
        all.isEmpty() -> remove(Keys.SELECTED)
        sel == null || all.none { it.id == sel } -> this[Keys.SELECTED] = all.first().id
    }
}

class AppPrefs(private val context: Context) {

    val servers: Flow<List<ServerConfig>> =
        context.dataStore.data.map { decodeServers(it[Keys.SERVERS] ?: "[]") }

    val subscriptions: Flow<List<Subscription>> =
        context.dataStore.data.map { decodeSubs(it[Keys.SUBS] ?: "[]") }

    val selectedId: Flow<String?> = context.dataStore.data.map { it[Keys.SELECTED] }

    val settings: Flow<AppSettings> = context.dataStore.data.map { readSettings(it) }

    suspend fun addServerLink(link: String): Boolean {
        val server = ServerParser.parse(link) ?: return false
        context.dataStore.edit { p ->
            val all = decodeServers(p[Keys.SERVERS] ?: "[]") + server
            p[Keys.SERVERS] = encodeServers(all)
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
            val subs = decodeSubs(p[Keys.SUBS] ?: "[]")
            p[Keys.SUBS] = encodeSubs(
                if (subs.any { it.id == id }) subs.map { if (it.id == id) sub else it } else subs + sub
            )
            val all = decodeServers(p[Keys.SERVERS] ?: "[]").filterNot { it.subscriptionId == id } + fresh
            p[Keys.SERVERS] = encodeServers(all)
            p.keepSelection(all)
        }
    }

    suspend fun deleteSubscription(id: String) {
        context.dataStore.edit { p ->
            p[Keys.SUBS] = encodeSubs(decodeSubs(p[Keys.SUBS] ?: "[]").filterNot { it.id == id })
            val all = decodeServers(p[Keys.SERVERS] ?: "[]").filterNot { it.subscriptionId == id }
            p[Keys.SERVERS] = encodeServers(all)
            p.keepSelection(all)
        }
    }

    suspend fun deleteServer(id: String) {
        context.dataStore.edit { p ->
            val all = decodeServers(p[Keys.SERVERS] ?: "[]").filterNot { it.id == id }
            p[Keys.SERVERS] = encodeServers(all)
            p.keepSelection(all)
        }
    }

    suspend fun selectServer(id: String) {
        context.dataStore.edit { it[Keys.SELECTED] = id }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val s = transform(readSettings(p))
            p[Keys.DNS] = s.dns
            p[Keys.MTU] = s.mtu
            p[Keys.KILL] = s.killSwitch
            p[Keys.SPLIT] = s.splitTunneling
            p[Keys.IPV6] = s.ipv6
            p[Keys.FAKE_DNS] = s.fakeDns
            p[Keys.MUX] = s.mux
            p[Keys.TLS] = s.tlsFragment
            p[Keys.PING_TIMEOUT] = s.pingTimeoutSec
            p[Keys.AUTO_SWITCH] = s.autoSwitch
        }
    }
}
