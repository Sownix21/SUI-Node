package com.sonix21.suinode.core

import org.json.JSONObject

object OpenVpnExport {
    fun profile(ep: JSONObject, user: JSONObject, fallback: String): String {
        require(ep.optString("type") == "openvpn-server" && ep.optString("mode") != "static_key")
        val ext = ep.optJSONObject("ext") ?: JSONObject()
        val tls = ep.optJSONObject("tls") ?: JSONObject()
        val host = ext.optString("server").trim().ifBlank { fallback }
        require(host.isNotBlank() && host.none(Char::isWhitespace) && ep.optInt("listen_port") in 1..65535)
        val lines = mutableListOf("client", "dev tun", if (ep.optString("network") == "tcp") "proto tcp-client" else "proto udp",
            "remote $host " + ep.getInt("listen_port"), "resolv-retry infinite", "nobind", "persist-key", "persist-tun")
        ep.optJSONArray("data_ciphers")?.strList()?.takeIf { it.isNotEmpty() }?.let { lines += "data-ciphers " + it.joinToString(":") }
        for ((key, option) in mapOf("data_ciphers_fallback" to "data-ciphers-fallback", "auth" to "auth", "mtu" to "tun-mtu"))
            ep.optStringOrNull(key)?.takeIf { it.isNotBlank() }?.let { lines += "$option $it" }
        if (ext.optBoolean("redirect_gateway")) {
            val dual = ep.optJSONArray("address")?.strList()?.any { ':' in it } == true
            lines += if (dual) "redirect-gateway def1 ipv6" else "redirect-gateway def1"
        }
        ext.optString("dns").split(',').map(String::trim).filter(String::isNotBlank).forEach { lines += "dhcp-option DNS $it" }
        lines += listOf("auth-user-pass","verb 3")
        if (tls.optString("verify_client_certificate","require") == "require")
            lines += "# Add a client certificate and private key signed by the client CA."
        val credentials = listOf(user.getString("username"),user.getString("password"))
        require(credentials.all { it.isNotBlank() && !it.trim().startsWith("<") })
        lines += "<auth-user-pass>"; lines += credentials; lines += "</auth-user-pass>"
        val ca = tls.optJSONArray("certificate")?.strList().orEmpty().filter(String::isNotBlank)
        if (ca.isEmpty()) lines += "# Add the server CA in a <ca> block."
        else { lines += "<ca>"; lines += ca; lines += "</ca>" }
        tls.optJSONObject("control_wrap")?.let { wrap ->
            val type = wrap.getString("type").replace('_','-')
            require(type in setOf("tls-auth","tls-crypt","tls-crypt-v2"))
            val key = wrap.optJSONArray("key")?.strList().orEmpty().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }
            if (type == "tls-crypt-v2" || key.isEmpty()) lines += "# Add the client-specific <$type> block."
            else {
                if (type == "tls-auth") when (wrap.optString("direction")) {
                    "server" -> lines += "key-direction 1"
                    "client" -> lines += "key-direction 0"
                }
                lines += "<$type>"; lines += key; lines += "</$type>"
            }
        }
        require(lines.none { '\n' in it || '\r' in it || '\u0000' in it })
        return lines.joinToString("\n", postfix = "\n")
    }
}
