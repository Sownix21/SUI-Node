package com.sonix21.suinode.core

import org.json.JSONObject

object Panel212 {
    val limits = linkedMapOf("ipLimit" to "Concurrent IP limit", "connectionLimit" to "Connection limit",
        "deviceLimit" to "Subscription device limit", "uploadMbps" to "Upload limit (Mbps)", "downloadMbps" to "Download limit (Mbps)")
    // Bit positions are persisted by xS-UI service/distribution.go.
    val formats = listOf("Links", "JSON", "Clash", "Hiddify", "Happ", "GhostLane")

    fun cloneInbound(source: JSONObject, tag: String, port: Int) = source.deepCopy().apply {
        put("id", 0); put("tag", tag); put("enable", false)
        if (optString("type") !in setOf("tun", "cloudflared")) {
            val old = optInt("listen_port")
            put("listen_port", port)
            optJSONArray("addrs")?.objList()?.forEach {
                if (old > 0 && it.optInt("server_port") == old) it.put("server_port", port)
            }
        }
    }

    fun applyPlan(client: JSONObject, plan: JSONObject, now: Long): JSONObject = client.deepCopy().apply {
        val ids = plan.getString("InboundIDs").split(',').map { it.trim().toLong().also { id -> require(id > 0) } }
        val policy = plan.optJSONObject("Policy") ?: JSONObject()
        val days = plan.getLong("Days")
        val gib = plan.getLong("GiB")
        val first = policy.optBoolean("FirstUse")
        val reset = policy.optLong("ResetDays")
        require(gib in 0..(Long.MAX_VALUE shr 30) && days in 0..Int.MAX_VALUE.toLong() && reset in 0..Int.MAX_VALUE.toLong())
        put("inbounds", jarr(ids.distinct()))
        put("volume", gib shl 30)
        put("expiry", if (first) 0L else now + days * 86400)
        put("delayStart", first); put("autoReset", reset > 0)
        put("resetDays", if (first) days else reset); put("resetMonthDay", 0)
        put("nextReset", if (reset > 0) now + reset * 86400 else 0L)
        put("deviceStrict", policy.optBoolean("DeviceStrict"))
        limits.keys.forEach { key ->
            val field = if (key == "ipLimit") "IPLimit" else key.replaceFirstChar { it.uppercase() }
            put(key, policy.optLong(field))
        }
    }
}
