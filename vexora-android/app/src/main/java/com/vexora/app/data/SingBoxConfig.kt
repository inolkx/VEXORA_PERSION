package com.vexora.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

/**
 * Builds a sing-box JSON config from a VEXORA server link and the user's settings.
 * Returns null for unsupported or malformed links (for example WireGuard, for now).
 */
object SingBoxConfig {

    fun build(server: ServerConfig, s: AppSettings, logPath: String): String? = runCatching {
        val outbound = outbound(server) ?: return null
        outbound.put("tag", "proxy")
        if (s.mux) outbound.put("multiplex", JSONObject().put("enabled", true))
        // TLS fragment only applies to servers that use TLS (not Reality, not Shadowsocks)
        if (s.tlsFragment) {
            outbound.optJSONObject("tls")?.let { if (!it.has("reality")) it.put("fragment", true) }
        }

        val dnsServers = JSONArray().put(
            JSONObject().put("tag", "dns-remote").put("address", "tcp://${dnsHost(s)}").put("detour", "proxy")
        )
        val dns = JSONObject().put("servers", dnsServers)
        if (s.fakeDns) {
            dnsServers.put(JSONObject().put("tag", "fakeip").put("address", "fakeip"))
            dns.put("fakeip", JSONObject().put("enabled", true).put("inet4_range", "198.18.0.0/15"))
            dns.put(
                "rules",
                JSONArray().put(
                    JSONObject().put("query_type", JSONArray().put("A").put("AAAA")).put("server", "fakeip")
                )
            )
        }

        JSONObject()
            .put(
                "log",
                JSONObject()
                    .put("level", if (s.fullLog) "info" else "warn")
                    .put("output", logPath)
                    .put("timestamp", true)
                    .put("disable_color", true)
            )
            .put("dns", dns)
            .put(
                "inbounds",
                JSONArray().put(
                    JSONObject()
                        .put("type", "tun")
                        .put("tag", "tun-in")
                        .put("address", JSONArray().put("172.19.0.1/30").apply {
                            if (s.ipv6) put("fdfe:dcba:9876::1/126")
                        })
                        .put("mtu", s.mtu)
                        .put("auto_route", true)
                        .put("route_address", JSONArray().put("0.0.0.0/0"))
                        .put("stack", if (s.stack == "gvisor" || s.stack == "mixed") s.stack else "system")
                )
            )
            .put(
                "outbounds",
                JSONArray()
                    .put(outbound)
                    .put(JSONObject().put("type", "direct").put("tag", "direct"))
            )
            .put(
                "route",
                JSONObject()
                    .put("auto_detect_interface", true)
                    .put("final", "proxy")
                    .put("rules", routeRules(s))
            )
            .toString(2)
    }.getOrNull()

    /** The DNS server to use: the first valid custom address, otherwise the chosen provider. */
    private fun dnsHost(s: AppSettings): String {
        val custom = s.customDns.split(',', ' ', '\n', ';').map { it.trim() }
            .firstOrNull { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() || c == '.' || c == ':' || c == '-' } }
        return custom ?: s.dns
    }

    /** Routing rules by mode: everything through the proxy, or local (and .ir) addresses direct. */
    private fun routeRules(s: AppSettings): JSONArray {
        val rules = JSONArray()
            .put(JSONObject().put("action", "sniff"))
            .put(JSONObject().put("protocol", "dns").put("action", "hijack-dns"))
        if (s.routingMode == "lan" || s.routingMode == "ir") {
            rules.put(JSONObject().put("ip_is_private", true).put("action", "route").put("outbound", "direct"))
        }
        if (s.routingMode == "ir") {
            rules.put(JSONObject().put("domain_suffix", JSONArray().put(".ir")).put("action", "route").put("outbound", "direct"))
        }
        return rules
    }

    private fun outbound(server: ServerConfig): JSONObject? {
        val link = server.link
        return when (link.substringBefore("://").lowercase()) {
            "vmess" -> vmess(link)
            "vless" -> vless(link)
            "trojan" -> trojan(link)
            "ss" -> shadowsocks(link)
            "hy2", "hysteria2" -> hysteria2(link)
            "tuic" -> tuic(link)
            "wireguard" -> wireguard(link)
            else -> null
        }
    }

    private class Link(val user: String, val host: String, val port: Int, val params: Map<String, String>)

    private fun parseUrl(link: String): Link {
        val body = link.substringAfter("://").substringBefore('#')
        val main = body.substringBefore('?')
        val query = body.substringAfter('?', "")
        val user = URLDecoder.decode(main.substringBeforeLast('@', ""), "UTF-8")
        val hostPort = main.substringAfterLast('@')
        val params = query.split('&')
            .filter { it.contains('=') }
            .associate { kv ->
                kv.substringBefore('=') to URLDecoder.decode(kv.substringAfter('='), "UTF-8")
            }
        return Link(
            user = user,
            host = hostPort.substringBeforeLast(':'),
            port = hostPort.substringAfterLast(':').toInt(),
            params = params
        )
    }

    private fun vless(link: String): JSONObject {
        val l = parseUrl(link)
        val p = l.params
        val o = JSONObject()
            .put("type", "vless")
            .put("server", l.host)
            .put("server_port", l.port)
            .put("uuid", l.user)
        p["flow"]?.takeIf { it.isNotBlank() }?.let { o.put("flow", it) }
        val security = p["security"] ?: "none"
        if (security == "tls" || security == "reality") {
            o.put("tls", tls(p["sni"] ?: l.host, p, reality = security == "reality"))
        }
        transport(o, p, fallbackHost = p["sni"] ?: l.host)
        return o
    }

    private fun trojan(link: String): JSONObject {
        val l = parseUrl(link)
        val p = l.params
        val o = JSONObject()
            .put("type", "trojan")
            .put("server", l.host)
            .put("server_port", l.port)
            .put("password", l.user)
            .put("tls", tls(p["sni"] ?: l.host, p, reality = false))
        transport(o, p, fallbackHost = p["sni"] ?: l.host)
        return o
    }

    private fun hysteria2(link: String): JSONObject {
        val l = parseUrl(link)
        val p = l.params
        val o = JSONObject()
            .put("type", "hysteria2")
            .put("server", l.host)
            .put("server_port", l.port)
            .put("password", l.user)
            .put("tls", tls(p["sni"] ?: l.host, p, reality = false))
        p["obfs"]?.takeIf { it.isNotBlank() }?.let {
            o.put("obfs", JSONObject().put("type", it).put("password", p["obfs-password"] ?: ""))
        }
        return o
    }

    private fun tuic(link: String): JSONObject {
        val l = parseUrl(link)
        val p = l.params
        return JSONObject()
            .put("type", "tuic")
            .put("server", l.host)
            .put("server_port", l.port)
            .put("uuid", l.user.substringBefore(':'))
            .put("password", l.user.substringAfter(':', ""))
            .put("congestion_control", p["congestion_control"] ?: "bbr")
            .put("udp_relay_mode", p["udp_relay_mode"] ?: "native")
            .put(
                "tls",
                tls(p["sni"] ?: l.host, p, reality = false)
                    .put("alpn", JSONArray().put(p["alpn"] ?: "h3"))
            )
    }

    private fun wireguard(link: String): JSONObject? {
        return runCatching {
            val body = link.substringAfter("://").substringBefore('#')
            val configJson = JSONObject(ServerParser.decodeBase64(body))
            val ipArray = JSONArray().apply { put(configJson.optString("ip", "10.0.0.1/32")) }
            val dnsArray = JSONArray().apply {
                val dns = configJson.optJSONArray("dns")
                if (dns != null) {
                    for (i in 0 until dns.length()) put(dns.getString(i))
                } else {
                    put("8.8.8.8")
                }
            }
            JSONObject()
                .put("type", "wireguard")
                .put("server", configJson.optString("server", ""))
                .put("server_port", configJson.optInt("port", 51820))
                .put("key", configJson.optString("key", ""))
                .put("ip", ipArray)
                .put("dns", dnsArray)
                .put("password", configJson.optString("password", ""))
                .put("username", configJson.optString("username", ""))
                .put("persistent_keepalive", configJson.optInt("persistent_keepalive", 25))
        }.getOrNull()
    }

    private fun shadowsocks(link: String): JSONObject {
        val raw = link.substringAfter("://").substringBefore('#')
        val (creds, hostPort) = if (raw.contains('@')) {
            raw.substringBeforeLast('@') to raw.substringAfterLast('@')
        } else {
            val decoded = ServerParser.decodeBase64(raw)
            decoded.substringBeforeLast('@') to decoded.substringAfterLast('@')
        }
        val plain = if (creds.contains(':')) creds else ServerParser.decodeBase64(creds)
        val target = hostPort.substringBefore('?')
        return JSONObject()
            .put("type", "shadowsocks")
            .put("server", target.substringBeforeLast(':'))
            .put("server_port", target.substringAfterLast(':').toInt())
            .put("method", plain.substringBefore(':'))
            .put("password", plain.substringAfter(':'))
    }

    private fun vmess(link: String): JSONObject {
        val json = JSONObject(ServerParser.decodeBase64(link.substringAfter("://")))
        val host = json.optString("add")
        val sni = json.optString("sni").ifBlank { host }
        val o = JSONObject()
            .put("type", "vmess")
            .put("server", host)
            .put("server_port", json.optString("port").toInt())
            .put("uuid", json.getString("id"))
            .put("security", "auto")
            .put("alter_id", json.optString("aid", "0").toIntOrNull() ?: 0)
        if (json.optString("tls") == "tls") {
            o.put("tls", JSONObject().put("enabled", true).put("server_name", sni))
        }
        val net = json.optString("net")
        when (net) {
            "ws" -> o.put(
                "transport",
                JSONObject()
                    .put("type", "ws")
                    .put("path", json.optString("path", "/"))
                    .put("headers", JSONObject().put("Host", json.optString("host", host)))
            )
            "grpc" -> o.put(
                "transport",
                JSONObject().put("type", "grpc").put("service_name", json.optString("path"))
            )
        }
        return o
    }

    private fun tls(serverName: String, p: Map<String, String>, reality: Boolean): JSONObject {
        val t = JSONObject()
            .put("enabled", true)
            .put("server_name", serverName)
            .put("utls", JSONObject().put("enabled", true).put("fingerprint", p["fp"] ?: "chrome"))
        if (reality) {
            t.put(
                "reality",
                JSONObject()
                    .put("enabled", true)
                    .put("public_key", p["pbk"] ?: "")
                    .put("short_id", p["sid"] ?: "")
            )
        }
        if (p["insecure"] == "1" || p["allowInsecure"] == "1") t.put("insecure", true)
        return t
    }

    private fun transport(o: JSONObject, p: Map<String, String>, fallbackHost: String) {
        when (p["type"]) {
            "ws" -> o.put(
                "transport",
                JSONObject()
                    .put("type", "ws")
                    .put("path", p["path"] ?: "/")
                    .put("headers", JSONObject().put("Host", p["host"] ?: fallbackHost))
            )
            "grpc" -> o.put(
                "transport",
                JSONObject().put("type", "grpc").put("service_name", p["serviceName"] ?: "")
            )
        }
    }
}
