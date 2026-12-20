package com.sonix21.suinode.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import org.bouncycastle.math.ec.rfc7748.X25519

/** Parse into an editable draft. Never run client hooks or resolve files referenced by a profile. */
object EndpointProfiles {
    fun publicKey(value: String): String {
        val secret = Base64.getDecoder().decode(value.trim())
        try {
            require(secret.size == X25519.SCALAR_SIZE) { "Expected a 32-byte WireGuard key" }
            val key = ByteArray(X25519.POINT_SIZE)
            X25519.generatePublicKey(secret, 0, key, 0)
            return Base64.getEncoder().encodeToString(key)
        } finally { secret.fill(0) }
    }

    private fun prefix(s: String) = if ('/' in s) s else s + if (':' in s) "/128" else "/32"
    private fun String?.csv() = orEmpty().split(',').map(String::trim).filter(String::isNotEmpty)
    fun parse(source: String): List<JSONObject> {
        require(source.length in 1..524288)
        val raw = source.trim().removePrefix("\uFEFF").trim()
        val rows = when {
            Regex("(?im)^\\s*\\[interface]\\s*$").containsMatchIn(raw) -> listOf(wireguard(raw))
            raw.startsWith("[") -> JSONArray(raw).objList()
            raw.startsWith("{") -> JSONObject(raw).let { it.optJSONArray("endpoints")?.objList() ?: listOf(it) }
            else -> listOf(openVpn(raw))
        }
        require(rows.size in 1..100)
        rows.forEach { row ->
            val kind = row.getString("type")
            require(kind in EndpointConfig.types && kind != "warp")
            row.remove("id")
            if (kind == "wireguard") {
                val ext = row.optJSONObject("ext") ?: jo("keys" to JSONArray()).also { row.put("ext", it) }
                ext.put("public_key", publicKey(row.getString("private_key")))
            }
        }
        return rows
    }

    private fun wireguard(raw: String): JSONObject {
        val iface = mutableMapOf<String,String>()
        val peers = mutableListOf<MutableMap<String,String>>()
        var section: MutableMap<String,String>? = null
        raw.lineSequence().map { it.substringBefore('#').trim() }.forEach { line ->
            when (line.lowercase()) {
                "[interface]" -> section = iface
                "[peer]" -> section = mutableMapOf<String,String>().also { peers.add(it) }
                else -> if ('=' in line) {
                    val k = line.substringBefore('=').trim().lowercase()
                    val value = line.substringAfter('=').trim()
                    section?.let { it[k] = if (k in setOf("address","allowedips") && it.containsKey(k)) it[k] + "," + value else value }
                } else if (line.startsWith("[")) section = null
            }
        }
        require(peers.isNotEmpty())
        return jo("type" to "wireguard", "address" to jarr(iface["address"].csv().map(::prefix)),
            "private_key" to iface.getValue("privatekey"), "listen_port" to (iface["listenport"]?.toInt() ?: 0),
            "mtu" to iface["mtu"]?.toInt(), "peers" to jarr(peers.map { p ->
                val host = p["endpoint"].orEmpty()
                val port = if (host.isBlank()) 0 else host.substringAfterLast(':').toInt().also { require(it in 1..65535) }
                jo("address" to host.substringBeforeLast(':').removeSurrounding("[","]"), "port" to port,
                    "public_key" to p.getValue("publickey"), "pre_shared_key" to p["presharedkey"],
                    "persistent_keepalive_interval" to p["persistentkeepalive"]?.toInt()?.takeIf { it > 0 },
                    "allowed_ips" to jarr(p["allowedips"].csv().ifEmpty { listOf("0.0.0.0/0","::/0") }))
            }))
    }

    private fun openVpn(raw: String): JSONObject {
        val blocks = mutableMapOf<String,MutableList<String>>()
        val opts = mutableMapOf<String,List<String>>()
        var inside: String? = null
        raw.lineSequence().forEach { line ->
            val s = line.trim()
            when {
                inside != null -> if (s == "</$inside>") inside = null else blocks.getValue(requireNotNull(inside)).add(line)
                s.startsWith("<") && s.endsWith(">") -> {
                    val name = s.drop(1).dropLast(1)
                    require(!name.startsWith("/") && name !in blocks)
                    inside = name; blocks[name] = mutableListOf()
                }
                s.isNotEmpty() && !s.startsWith("#") && !s.startsWith(";") -> {
                    val parts = Regex("\"[^\"]*\"|'[^']*'|\\S+").findAll(s).map { it.value.trim('"','\'') }.toList()
                    opts.putIfAbsent(parts.first().removePrefix("--").lowercase(),parts.drop(1))
                }
            }
        }
        require(inside == null)
        fun arg(k: String) = opts[k]?.firstOrNull()
        val remote = opts.getValue("remote")
        val proto = (remote.getOrNull(2) ?: arg("proto") ?: "udp").substringBefore('-').lowercase()
        require(proto in setOf("tcp","udp","tcp4","tcp6","udp4","udp6"))
        val ep = jo("type" to "openvpn-client", "server" to remote.first(),
            "server_port" to (remote.getOrNull(1) ?: arg("rport") ?: arg("port") ?: "1194").toInt(),
            "network" to proto, "auth" to arg("auth"), "mtu" to arg("tun-mtu")?.toInt())
        fun material(row: JSONObject, directive: String, key: String) {
            val value = blocks[directive]
            if (value != null) row.put(key,jarr(value))
            else arg(directive)?.takeUnless { it == "[inline]" }?.let { row.put(key + "_path",it) }
        }
        fun direction(key: String) = when (arg("key-direction") ?: opts[key]?.getOrNull(1)) {
            "0" -> "server"; "1" -> "client"; else -> null
        }
        if ("secret" in blocks || "secret" in opts) {
            ep.put("mode","static_key").put("cipher",arg("cipher") ?: "BF-CBC")
            material(ep,"secret","static_key")
            direction("secret")?.let { ep.put("key_direction",it) }
            opts["ifconfig"]?.let { ep.put("address",jarr(listOf(prefix(it.first())))).put("peer_address",it[1]) }
        } else {
            ep.put("mode","tls")
            (arg("data-ciphers") ?: arg("ncp-ciphers"))?.let { ep.put("data_ciphers",jarr(it.split(':'))) }
            (arg("data-ciphers-fallback") ?: arg("cipher"))?.let { ep.put("data_ciphers_fallback",it) }
            val tls = jo("server_name" to arg("verify-x509-name"), "server_name_type" to opts["verify-x509-name"]?.getOrNull(1),
                "version_min" to arg("tls-version-min"), "version_max" to arg("tls-version-max"),
                "certificate_profile" to arg("tls-cert-profile"), "ns_certificate_type" to arg("ns-cert-type"))
            material(tls,"ca","certificate"); material(tls,"cert","client_certificate"); material(tls,"key","client_key")
            val eku = arg("remote-cert-eku")
            if (eku != null && arg("remote-cert-tls") == null) tls.put("remote_certificate_eku",eku)
            else tls.put("remote_certificate_tls",arg("remote-cert-tls") ?: "none")
            opts["remote-cert-ku"]?.let { tls.put("remote_certificate_ku",jarr(it)) }
            (blocks["peer-fingerprint"] ?: opts["peer-fingerprint"])?.let { tls.put("peer_fingerprint",jarr(it.map { s -> s.trim().replace(":","").lowercase() })) }
            listOf("tls-auth","tls-crypt","tls-crypt-v2").firstOrNull { it in blocks || it in opts }?.let { name ->
                val wrap = jo("type" to name.replace('-','_'))
                material(wrap,name,"key")
                if (name == "tls-auth") direction(name)?.let { wrap.put("direction",it) }
                tls.put("control_wrap",wrap)
            }
            ep.put("tls",tls)
            if ("auth-user-pass" in opts || "auth-user-pass" in blocks) {
                val creds = blocks["auth-user-pass"].orEmpty()
                ep.put("username",creds.getOrNull(0).orEmpty()).put("password",creds.getOrNull(1).orEmpty())
            }
        }
        if ("compress" in opts) ep.put("compression",arg("compress") ?: "stub")
        if ("comp-lzo" in opts) ep.put("compression_lzo",arg("comp-lzo") ?: "adaptive")
        arg("allow-compression")?.let { ep.put("allow_compression",it) }
        for (key in listOf("route-nopull","remote-random")) if (key in opts) ep.put(if (key == "route-nopull") "route_no_pull" else "remote_random",true)
        return ep
    }
}
