package com.vexora.app.data

import java.net.HttpURLConnection
import java.net.URL

data class SubscriptionResult(
    val upload: Long,
    val download: Long,
    val total: Long,
    val expire: Long,
    val servers: List<ServerConfig>
)

object SubscriptionFetcher {

    fun fetch(url: String): SubscriptionResult {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "VEXORA/0.2")
            if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
            val info = parseUserInfo(conn.getHeaderField("subscription-userinfo"))
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val servers = parseBody(body)
            if (servers.isEmpty()) throw IllegalStateException("no servers in subscription")
            return SubscriptionResult(
                upload = info["upload"] ?: 0L,
                download = info["download"] ?: 0L,
                total = info["total"] ?: 0L,
                expire = info["expire"] ?: 0L,
                servers = servers
            )
        } finally {
            conn.disconnect()
        }
    }

    fun parseUserInfo(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(';').mapNotNull { part ->
            val kv = part.split('=', limit = 2)
            if (kv.size == 2) kv[0].trim().lowercase() to (kv[1].trim().toLongOrNull() ?: 0L) else null
        }.toMap()
    }

    fun parseBody(body: String): List<ServerConfig> {
        val text = body.trim()
        val content = if (text.contains("://")) text else ServerParser.decodeBase64(text.filterNot { it.isWhitespace() })
        return content.lines().mapNotNull { ServerParser.parse(it) }
    }
}
