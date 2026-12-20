package com.sonix21.suinode.core

import org.junit.Assert.*
import org.junit.Test

class Panel212Test {
    @Test fun cloneIsDisabledAndOnlyInheritedPortsMove() {
        val original = jo("id" to 4, "type" to "vless", "enable" to true, "listen_port" to 443,
            "addrs" to jarr(listOf(jo("server_port" to 443),jo("server_port" to 8443))))
        val copy = Panel212.cloneInbound(original, "copy", 1443)
        assertFalse(copy.getBoolean("enable"))
        assertTrue(original.getBoolean("enable"))
        assertEquals(listOf(1443,8443),copy.getJSONArray("addrs").objList().map { it.getInt("server_port") })
        assertEquals(443,original.getJSONArray("addrs").getJSONObject(0).getInt("server_port"))
    }

    @Test fun planPreservesCredentialsAndInitializesBilling() {
        val original = jo("config" to jo("user" to "a"),"resetMonthDay" to 3)
        val plan = jo("Days" to 30, "GiB" to 5, "InboundIDs" to "1, 3", "Policy" to
            jo("FirstUse" to true, "ResetDays" to 31, "IPLimit" to 2, "DeviceStrict" to true, "UploadMbps" to 25))
        val row = Panel212.applyPlan(original,plan,1000)
        assertEquals(0L,row.getLong("expiry"))
        assertEquals(1000L + 31*86400,row.getLong("nextReset"))
        assertEquals(5L shl 30,row.getLong("volume"))
        assertEquals(2,row.getInt("ipLimit"))
        assertEquals(25,row.getInt("uploadMbps"))
        assertEquals(0,row.getInt("resetMonthDay"))
        assertTrue(row.getBoolean("deviceStrict"))
        assertEquals("a",row.getJSONObject("config").getString("user"))
        assertEquals(listOf(1L,3L),row.getJSONArray("inbounds").longList())
    }

    @Test fun importsOnlyKnownEndpointsAndDropsForeignIds() {
        val input = jo("endpoints" to jarr(listOf(jo("type" to "tailscale","id" to 7),jo("type" to "openconnect","id" to 8))))
        val decoded = EndpointProfiles.parse(input.toString())
        assertEquals(2,decoded.size)
        assertTrue(decoded.none { it.has("id") })
        assertTrue(runCatching { EndpointProfiles.parse(jo("type" to "warp").toString()) }.isFailure)
    }

    @Test fun wireguardImportHandlesIpv6AndKeepsHooksOutOfPayload() {
        val key = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { (it+1).toByte() })
        val config = """[Interface]
            PrivateKey = $key
            Address = 10.1.1.1, fe80::42
            PostUp = ignored
            [Peer]
            PublicKey = $key
            Endpoint = [2001:db8::1]:51820
            AllowedIPs = 0.0.0.0/0, ::/0
        """.trimIndent()
        val row = EndpointProfiles.parse(config).single()
        assertFalse(row.toString().contains("ignored"))
        assertEquals(0,row.getInt("listen_port"))
        assertEquals(44,row.getJSONObject("ext").getString("public_key").length)
        assertEquals("fe80::42/128",row.getJSONArray("address").getString(1))
        assertEquals("2001:db8::1",row.getJSONArray("peers").getJSONObject(0).getString("address"))
    }

    @Test fun openVpnExportDoesNotExposeServerPrivateKeyAndImportsAsClient() {
        val server = EndpointConfig.create("openvpn-server").put("ext",jo("server" to "example.org","redirect_gateway" to true))
        server.getJSONObject("tls").put("key",jarr(listOf("private-server-key"))).put("certificate",jarr(listOf("ca")))
            .put("control_wrap",jo("type" to "tls_auth","direction" to "server","key" to jarr(listOf("wrap"))))
        val text = OpenVpnExport.profile(server,jo("username" to "a","password" to "b"),"fallback")
        assertFalse(text.contains("private-server-key"))
        val row = EndpointProfiles.parse(text).single()
        assertEquals("example.org",row.getString("server"))
        assertEquals("b",row.getString("password"))
        assertEquals("client",row.getJSONObject("tls").getJSONObject("control_wrap").getString("direction"))
        assertEquals("ca",row.getJSONObject("tls").getJSONArray("certificate").getString(0))
    }

    @Test fun staticKeyModeDropsTlsUsers() {
        val row = EndpointConfig.create("openvpn-server").put("users",jarr(listOf(jo("username" to "test"))))
        EndpointConfig.setMode(row,"static_key")
        assertFalse(row.has("users"))
        assertFalse(EndpointConfig.payload(row).has("tls"))
    }
}
