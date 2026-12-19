package com.vexora.app.data

import android.util.Base64
import org.json.JSONObject
import java.net.URLDecoder
import java.util.UUID

object ServerParser {
    private val protocols = mapOf(
        "vless" to "VLESS", "vmess" to "VMess", "trojan" to "Trojan", "ss" to "Shadowsocks",
        "hy2" to "Hysteria2", "hysteria2" to "Hysteria2", "tuic" to "TUIC", "wireguard" to "WireGuard"
    )

    fun parse(raw: String): ServerConfig? {
        val link = raw.trim()
        val scheme = link.substringBefore("://", "").lowercase()
        val protocol = protocols[scheme] ?: return null
        val name = if (scheme == "vmess") vmessName(link) else fragmentName(link)
        return ServerConfig(
            id = UUID.randomUUID().toString(),
            name = name?.takeIf { it.isNotBlank() } ?: protocol,
            protocol = protocol,
            link = link
        )
    }

    fun endpoint(link: String): Pair<String, Int>? = runCatching {
        val scheme = link.substringBefore("://").lowercase()
        if (scheme == "vmess") {
            val json = JSONObject(decodeBase64(link.substringAfter("://")))
            return@runCatching json.getString("add") to json.optString("port").toInt()
        }
        val raw = link.substringAfter("://").substringBefore('#')
        val authority = if (scheme == "ss" && !raw.contains('@')) {
            decodeBase64(raw).substringAfter('@')
        } else {
            raw.substringAfter('@', raw)
        }
        val hostPort = authority.substringBefore('?').substringBefore('/')
        hostPort.substringBeforeLast(':') to hostPort.substringAfterLast(':').toInt()
    }.getOrNull()

    /** The first line of some subscriptions is an info entry, not a real server. */
    fun isInfoNode(s: ServerConfig): Boolean =
        s.name.equals("VEXORA", ignoreCase = true) ||
        s.link.contains("00000000-0000-0000-0000-000000000000")

    fun decodeBase64(s: String): String {
        val clean = s.trim().substringBefore('?')
        val bytes = runCatching { Base64.decode(clean, Base64.DEFAULT) }
            .getOrElse { Base64.decode(clean, Base64.URL_SAFE) }
        return String(bytes, Charsets.UTF_8)
    }

    private fun fragmentName(link: String): String? {
        val fragment = link.substringAfter('#', "")
        if (fragment.isEmpty()) return null
        return runCatching { URLDecoder.decode(fragment, "UTF-8") }.getOrDefault(fragment)
    }

    private fun vmessName(link: String): String? = runCatching {
        JSONObject(decodeBase64(link.substringAfter("://"))).optString("ps")
    }.getOrNull()
}
