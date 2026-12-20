package com.sonix21.suinode.data

import com.sun.net.httpserver.HttpServer
import com.sonix21.suinode.core.*
import com.sonix21.suinode.ui.screens.inbounds.IN_TYPES
import com.sonix21.suinode.ui.screens.inbounds.createDefaultInbound
import com.sonix21.suinode.ui.screens.outbounds.OUT_TYPES
import com.sonix21.suinode.ui.screens.outbounds.createDefaultOutbound
import com.sonix21.suinode.ui.screens.services.createDefaultService
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList

/** Wire fixtures match apiService.go, model.Client, and InboundService.Get/GetAll. */
class ApiV2ContractTest {
    private lateinit var server: HttpServer
    private lateinit var session: PanelSession
    private data class Request(val method: String, val path: String, val query: String?, val token: String?, val body: String)
    private val requests = CopyOnWriteArrayList<Request>()
    private var reply: (Request) -> String = { envelope(snapshot()) }

    private fun envelope(obj: JSONObject) = jo("success" to true, "msg" to "", "obj" to obj).toString()
    private fun snapshot() = jo(
        "config" to jo("dns" to jo("servers" to JSONArray()), "route" to jo("rules" to JSONArray())),
        "clients" to jarr(listOf(jo("id" to 7, "name" to "alice", "enable" to true, "inbounds" to jarr(listOf(3)), "up" to 1024, "down" to 4096))),
        "inbounds" to jarr(listOf(jo("id" to 3, "type" to "vless", "tag" to "vless-edge", "listen_port" to 443, "users" to jarr(listOf("alice"))))),
        "outbounds" to jarr(listOf(jo("id" to 1, "type" to "direct", "tag" to "direct"))),
        "endpoints" to JSONArray(), "services" to JSONArray(), "tls" to JSONArray(),
        "onlines" to jo("user" to jarr(listOf("alice")), "inbound" to jarr(listOf("vless-edge")), "outbound" to JSONArray()),
        "subURI" to "https://panel.test/sub/", "enableTraffic" to true, "os" to "linux")

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val request = Request(exchange.requestMethod, exchange.requestURI.path, exchange.requestURI.rawQuery,
                exchange.requestHeaders.getFirst("Token"), exchange.requestBody.bufferedReader().readText())
            requests.add(request)
            val bytes = reply(request).toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        session = PanelSession(Panel("test", "Test", "http://127.0.0.1:${server.address.port}/app/", token = "contract-test-token"))
        StatusStore.reset()
    }

    @After fun stop() { session.client.logout(); server.stop(0); StatusStore.reset() }

    @Test fun inboundToggleFetchesFullRecordAndSavesBooleanWithoutLosingSettings() = runBlocking {
        session.load().getOrThrow()
        val full = jo("id" to 3, "tag" to "edge", "type" to "hysteria2", "enable" to true,
            "tls_id" to 2, "listen_port" to 443, "future" to jo("keep" to true),
            "obfs" to jo("type" to "gecko", "password" to "fixture", "min_packet_size" to 600, "max_packet_size" to 1300),
            "addrs" to jarr(listOf(jo("server" to "edge.example", "tls" to jo("enabled" to false)))),
            "out_json" to jo("dial" to "keep"))
        for (enable in listOf(false, true)) {
            reply = { envelope(jo("inbounds" to jarr(listOf(full)))) }
            val record = session.fetchRecord("inbounds", 3)
            assertEquals("/app/apiv2/inbounds", requests.last().path)
            assertEquals("id=3", requests.last().query)
            record.put("enable", enable)
            reply = { envelope(jo("inbounds" to jarr(listOf(record)))) }
            session.save("inbounds", "edit", record).getOrThrow()
            val encoded = requests.last().body.split('&').first { it.startsWith("data=") }.substringAfter('=')
            val sent = JSONObject(URLDecoder.decode(encoded, "UTF-8"))
            assertEquals(JsonCanonical.text(record), JsonCanonical.text(sent))
            assertEquals(enable, sent.get("enable"))
            assertEquals(enable, session.data.value.inbounds.single().get("enable"))
        }
    }

    @Test fun clientLastOnlineAndMultipleInboundIdsSurviveLoadFetchAndSave() = runBlocking {
        val record = snapshot().getJSONArray("clients").getJSONObject(0)
            .put("onlineAt", 1795000000L).put("inbounds", jarr(listOf(3, 4, 5)))
        reply = { envelope(snapshot().put("clients", jarr(listOf(record)))) }
        session.load().getOrThrow()
        assertEquals(1795000000L, session.data.value.clients.single().getLong("onlineAt"))
        reply = { envelope(jo("clients" to jarr(listOf(record)))) }
        val full = session.fetchRecord("clients", 7)
        assertEquals(Fmt.dateTime(1795000000L), Panel168.lastOnline(full))
        full.put("desc", "updated")
        session.save("clients", "edit", full).getOrThrow()
        val encoded = requests.last().body.split('&').first { it.startsWith("data=") }.substringAfter('=')
        val sent = JSONObject(URLDecoder.decode(encoded, "UTF-8"))
        assertEquals(listOf(3L, 4L, 5L), sent.getJSONArray("inbounds").longList())
    }

    @Test fun echGeneratorPassesExplicitPublicNameViaTokenApiV2() = runBlocking {
        reply = { jo("success" to true, "obj" to jarr(emptyList<String>())).toString() }
        session.client.get("keypairs", mapOf("k" to "ech", "o" to "public.example"))
        assertEquals("/app/apiv2/keypairs", requests.single().path)
        assertEquals("k=ech&o=public.example", requests.single().query)
        assertEquals("contract-test-token", requests.single().token)
    }

    @Test fun snellClientAddressesAndWireguardZeroPortKeepTheirWireTypes() = runBlocking {
        session.load().getOrThrow()
        val snell = createDefaultInbound("snell").put("id", 3).put("tag", "snell-edge")
            .put("out_json", jo("bind_interface" to "eth0", "future" to true))
            .put("addrs", jarr(listOf(jo("server" to "one.example", "server_port" to 443),
                jo("server" to "two.example", "server_port" to 8443, "remark" to "Second"))))
        val wireguard = jo("id" to 4, "type" to "wireguard", "tag" to "wg", "listen_port" to 0)
        for ((collection, record) in listOf("inbounds" to snell, "endpoints" to wireguard)) {
            reply = { envelope(jo(collection to jarr(listOf(record)))) }
            session.save(collection, "edit", record).getOrThrow()
            val encoded = requests.last().body.split('&').first { it.startsWith("data=") }.substringAfter('=')
            val sent = JSONObject(URLDecoder.decode(encoded, "UTF-8"))
            assertEquals(JsonCanonical.text(record), JsonCanonical.text(sent))
        }
        assertEquals(0, session.data.value.endpoints.single().getInt("listen_port"))
        assertEquals(2, session.data.value.inbounds.single().getJSONArray("addrs").length())
    }

    @Test fun proxyAndEchLinksFromPanelRemainOpaque() = runBlocking {
        val uris = listOf("http://alice:pass@edge.example:80#HTTP", "https://alice:pass@edge.example:443#HTTPS",
            "socks5://alice:pass@edge.example:1080", "socks://YWxpY2U6cGFzcw@edge.example:1080",
            "hysteria2://pass@edge.example:443?obfs=gecko&obfs-password=secret",
            "vless://id@edge.example:443?ech=config&encryption=keep")
        val full = jo("id" to 7, "name" to "alice", "links" to jarr(uris.map { jo("uri" to it) }))
        reply = { envelope(jo("clients" to jarr(listOf(full)))) }
        val links = session.fetchRecord("clients", 7).getJSONArray("links")
        assertEquals(uris, (0 until links.length()).map { links.getJSONObject(it).getString("uri") })
    }

    @Test fun forkDetectionWorksWithoutClientsAndNeverEnablesOfficialListenerActions() = runBlocking {
        reply = { envelope(snapshot().put("clients", JSONArray()).put("revision", "17")) }
        session.load().getOrThrow()
        assertEquals(true, session.client.fork.value)
        reply = { envelope(jo("id" to "trial-1", "expiresAt" to 1999999999)) }
        assertTrue(session.client.get("listenerTrial").success)
        assertTrue(session.client.postForm("confirmListener", mapOf("id" to "trial-1")).success)
        assertEquals("id=trial-1", requests.last().body)
        reply = { envelope(snapshot()) }
        session.load().getOrThrow()
        assertEquals(false, session.client.fork.value)
        val count = requests.size
        assertTrue(runCatching { session.client.get("listenerTrial") }.isFailure)
        assertTrue(runCatching { session.client.postForm("confirmListener",emptyMap()) }.isFailure)
        assertEquals(count, requests.size)
    }

    @Test fun deviceAndPlanCallsRequireForkAndForgetUsesNumericJson() = runBlocking {
        assertTrue(runCatching { session.client.get("plans") }.isFailure)
        assertTrue(runCatching { session.client.get("devices") }.isFailure)
        assertTrue(runCatching { session.client.postForm("forgetDevice", mapOf("client" to "7","device" to "3")) }.isFailure)
        assertTrue(requests.isEmpty())
        reply = { envelope(snapshot().put("revision","fork")) }
        session.load().getOrThrow()
        reply = { jo("success" to true, "obj" to jarr(listOf(jo("ID" to 3)))).toString() }
        assertEquals(3,session.client.get("devices",mapOf("id" to "7")).objArr()!!.getJSONObject(0).getInt("ID"))
        assertEquals("id=7",requests.last().query)
        assertTrue(session.client.get("plans").success)
        assertTrue(session.client.postForm("forgetDevice",mapOf("client" to "7","device" to "3")).success)
        val posted = requests.last()
        assertTrue(posted.path.endsWith("/apiv2/forgetDevice"))
        assertEquals("POST",posted.method)
        assertEquals(7,JSONObject(posted.body).get("Client"))
        assertEquals(3,JSONObject(posted.body).get("Device"))
        assertTrue(session.client.postForm("delChanges",emptyMap()).success)
        assertTrue(requests.last().path.endsWith("/apiv2/delChanges"))
    }

    @Test fun retentionAndProxySettingsRemainStrings() {
        val settings = jo("changesLog" to "false","changesAge" to "0","trustedProxies" to "127.0.0.1/32")
        val wire = Panel161.settingsPayload(settings)
        assertEquals("false",wire.get("changesLog"))
        assertEquals("0",wire.get("changesAge"))
        assertEquals("127.0.0.1/32",wire.get("trustedProxies"))
    }

    @Test fun forkSubscriptionDetailsAndSettingsAreOptIn() = runBlocking {
        val row = jo("id" to 7, "name" to "alice", "subscriptionURL" to "https://example.test/sub/t/test-token")
        reply = { envelope(jo("clients" to jarr(listOf(row)))) }
        assertEquals(row.getString("subscriptionURL"), session.fetchRecord("clients",7,true).getString("subscriptionURL"))
        assertEquals("id=7&subscription=1", requests.single().query)
        reply = { envelope(jo("subDashboardTheme" to "coastal","_webListenerTrial" to "private")) }
        val settings = session.client.get("settings").objObj()!!
        assertEquals("coastal",settings.getString("subDashboardTheme"))
        assertFalse(settings.has("_webListenerTrial"))
        assertFalse(Panel161.settingsPayload(settings).has("subDashboardTheme"))
    }

    @Test fun rotationRecoveryRequiresChangedTokenUrlAndNeverStoresUrl() {
        val before = jo("id" to 7, "subscriptionMode" to "token", "subscriptionURL" to "https://secret/t/old")
        val evidence = SaveEvidence.build("clients","rotateLink",7,jarr(listOf(before)))
        assertFalse(evidence.toString().contains("https://secret"))
        assertFalse(SaveEvidence.matches(evidence,jarr(listOf(before))))
        assertFalse(SaveEvidence.matches(evidence,jarr(listOf(before.put("subscriptionURL","https://other/new-base/t/old")))))
        assertFalse(SaveEvidence.matches(evidence,jarr(listOf(before.put("subscriptionURL","https://other/legacy-name")))))
        assertTrue(SaveEvidence.matches(evidence,jarr(listOf(before.put("subscriptionURL","https://secret/t/new")))))
    }

    @Test fun coreDefaultPaddingIsAbsentAndGeneratedPatternsRoundTrip() {
        assertFalse(createDefaultInbound("anytls").has("padding_scheme"))
        assertEquals("Default", com.sonix21.suinode.ui.screens.inbounds.paddingMode(emptyList()))
        repeat(50) {
            assertEquals("Random", com.sonix21.suinode.ui.screens.inbounds.paddingMode(com.sonix21.suinode.ui.screens.inbounds.randomPadding()))
        }
        assertEquals("Custom", com.sonix21.suinode.ui.screens.inbounds.paddingMode(listOf("stop=1","0=67-88")))
    }

    @Test fun resetDuringStatusRequestCannotRepopulateOldPanelData() = runBlocking {
        reply = {
            StatusStore.reset()
            envelope(jo("cpu" to 99, "sys" to jo("hostName" to "old-panel")))
        }
        assertFalse(StatusStore.poll(session))
        assertNull(StatusStore.status.value)
        assertTrue(StatusStore.history.value.isEmpty())
    }

    @Test fun realmAndCoreDebugRoundTripKeepWireTypesAndUnknownFields() = runBlocking {
        session.load().getOrThrow()
        val inbound = createDefaultInbound("hysteria2").put("tag", "realm-in").put("listen_port", 443)
        Panel167.realm(inbound, true, false)
        inbound.getJSONObject("realm").put("server_url", "https://realm.example").put("realm_id", "office")
            .put("stun_servers", jarr(listOf("stun.example:19302"))).put("port_mapping", jo("enabled" to true, "timeout" to "10s"))
        val outbound = createDefaultOutbound("hysteria2").put("tag", "realm-out")
        Panel167.realm(outbound, true, true)
        outbound.put("realm", inbound.getJSONObject("realm").deepCopy())
        val service = ServiceConfig.create("hysteria-realm").put("tag", "rendezvous")
            .put("users", jarr(listOf(jo("name" to "alice", "token" to "fixture-token", "max_realms" to 0))))
        val config = session.data.value.config.deepCopy().put("experimental", jo("debug" to jo("gc_percent" to -1, "memory_limit" to "200mb", "future" to true)))
        for ((collection, record) in listOf("inbounds" to inbound, "outbounds" to outbound, "services" to service, "config" to config)) {
            reply = { envelope(jo(collection to if (collection == "config") record else jarr(listOf(record)))) }
            session.save(collection, if (collection == "config") "set" else "new", record).getOrThrow()
            val fields = requests.last().body.split('&').associate {
                val parts = it.split('=', limit = 2)
                URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts[1], "UTF-8")
            }
            assertEquals(collection, fields["object"])
            assertEquals(JsonCanonical.text(record), JsonCanonical.text(JSONObject(requireNotNull(fields["data"]))))
            assertEquals("/app/apiv2/save", requests.last().path)
        }
        assertEquals(-1, session.data.value.config.getJSONObject("experimental").getJSONObject("debug").getInt("gc_percent"))
        assertEquals(0, session.data.value.services.single().getJSONArray("users").getJSONObject(0).getInt("max_realms"))
    }

    @Test fun remarkPrefixIsStringValuedAndUpdaterIsNotApiV2() = runBlocking {
        reply = { envelope(jo("subRemarkPrefix" to "false")) }
        val settings = requireNotNull(session.client.get("settings").objObj())
        assertEquals("false", settings.getString("subRemarkPrefix"))
        session.client.postForm("save", mapOf("object" to "settings", "action" to "set", "data" to settings.toString()))
        assertTrue(URLDecoder.decode(requests.last().body, "UTF-8").contains("\"subRemarkPrefix\":\"false\""))
        assertTrue(runCatching { session.client.postEmpty("update") }.isFailure)
        assertEquals(2, requests.size)
    }

    @Test fun clientCertificateGeneratorUsesApiV2AndPreservesCommonNameQuery() = runBlocking {
        reply = { jo("success" to true, "obj" to jarr(listOf("fixture"))).toString() }
        session.client.get("keypairs", mapOf("k" to "tls-client", "o" to "alice & bob"))
        assertEquals("/app/apiv2/keypairs", requests.single().path)
        assertEquals("k=tls-client&o=alice & bob", URLDecoder.decode(requests.single().query, "UTF-8"))
        assertEquals("contract-test-token", requests.single().token)
    }

    @Test fun subscriptionHeadersRoundTripAsOneStringAndCanBeCleared() = runBlocking {
        val headers = "# public response\r\nannounce: سلام\r\nannounce-url: https://example.test:8443/?a=1&b=2\n// comment\nX-Test: a:b"
        reply = { envelope(jo("subCustomHeaders" to headers, "subClashUdp" to "true")) }
        val settings = requireNotNull(session.client.get("settings").objObj())
        assertEquals(headers, settings.getString("subCustomHeaders"))
        for (value in listOf(headers, "")) {
            settings.put("subCustomHeaders", value)
            session.client.postForm("save", mapOf("object" to "settings", "action" to "set", "data" to settings.toString()))
            val fields = requests.last().body.split('&').associate {
                val parts = it.split('=', limit = 2)
                URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts[1], "UTF-8")
            }
            val sent = JSONObject(requireNotNull(fields["data"]))
            assertEquals(value, sent.getString("subCustomHeaders"))
            assertEquals("true", sent.getString("subClashUdp"))
        }
        assertEquals(listOf("/app/apiv2/settings", "/app/apiv2/save", "/app/apiv2/save"), requests.map { it.path })
    }

    @Test fun olderPanelSettingsDoNotInventCustomHeadersOrGzipOptions() = runBlocking {
        reply = { envelope(jo("subEncode" to "false")) }
        val settings = requireNotNull(session.client.get("settings").objObj())
        assertFalse(settings.has("subCustomHeaders"))
        assertEquals(setOf("subEncode"), Panel161.settingsPayload(settings).keys().asSequence().toSet())
        assertFalse(Panel161.writableSettings.any { it.contains("gzip", ignoreCase = true) })
    }

    @Test fun customLatencyTargetUsesEncodedApiV2LinkAndHonorsReadOnly() = runBlocking {
        reply = { envelope(jo("OK" to true, "Delay" to 42)) }
        val link = "https://probe.example:8443/check?a=1&token=a%2Bb=2"
        assertEquals(42L, LatencyResult.parse(session.client.checkOutbound("wg & edge", link).objObj()).delayMs)
        val query = requests.single().query!!.split('&').associate {
            val parts = it.split('=', limit = 2)
            URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts[1], "UTF-8")
        }
        assertEquals(mapOf("tag" to "wg & edge", "link" to link), query)
        assertEquals("/app/apiv2/checkOutbound", requests.single().path)
        assertEquals("GET", requests.single().method)
        session.client.checkOutbound("direct", " ")
        assertEquals("tag=direct", requests.last().query)
        assertTrue(runCatching { session.client.checkOutbound("direct", "file:///private") }.isFailure)
        val readOnly = SuiClient(session.panel.copy(readOnly = true))
        try { assertTrue(runCatching { readOnly.checkOutbound("direct", link) }.isFailure) }
        finally { readOnly.logout() }
        assertEquals(2, requests.size)
    }

    @Test fun latencyFailureAndInvalidDelayDoNotAppearAsZeroMilliseconds() = runBlocking {
        reply = { envelope(jo("OK" to false, "Delay" to 0, "Error" to "outbound not found")) }
        assertEquals("outbound not found", LatencyResult.parse(session.client.checkOutbound("missing").objObj()).error)
        reply = { envelope(jo("OK" to true)) }
        val invalid = LatencyResult.parse(session.client.checkOutbound("direct").objObj())
        assertNull(invalid.delayMs)
        assertNotNull(invalid.error)
    }

    @Test fun periodicResetSnapshotReplacesDisabledClientAndOldTraffic() = runBlocking {
        val before = snapshot().apply { getJSONArray("clients").getJSONObject(0).put("enable", false) }
        reply = { envelope(before) }
        session.load().getOrThrow()
        assertFalse(session.data.value.clients.single().getBoolean("enable"))
        val after = snapshot().apply { getJSONArray("clients").getJSONObject(0).put("up", 0).put("down", 0) }
        reply = { envelope(after) }
        session.load().getOrThrow()
        val client = session.data.value.clients.single()
        assertTrue(client.getBoolean("enable"))
        assertEquals(0L, client.getLong("up"))
        assertEquals(0L, client.getLong("down"))
        assertTrue(requests.all { it.method == "GET" && it.path == "/app/apiv2/load" })
    }

    @Test fun externalLinksReachPanelConverterWithoutLocalBase64Rewriting() = runBlocking {
        reply = { envelope(jo("type" to "shadowsocks", "tag" to "fixture")) }
        // Opaque examples exercise transport, not the panel's decoder implementation.
        for (link in listOf("ss://YWVzLTEyOC1nY206cGFzcw@edge.example:443#legacy",
            "ss://abc_def-123+/==@edge.example:443/?plugin=a%3Bb&x=y#test")) {
            session.client.postForm("linkConvert", mapOf("link" to link))
            assertEquals("link=$link", URLDecoder.decode(requests.last().body, "UTF-8"))
            assertEquals("/app/apiv2/linkConvert", requests.last().path)
        }
    }

    @Test fun resetAllTrafficInvalidatesOldAlertsWithoutAnExtraCoreRestart() = runBlocking {
        val before = ClientAlertFreshness.version(session.panel.id)
        reply = { jo("success" to true).toString() }
        assertTrue(session.client.postEmpty("resetTraffic").success)
        assertEquals(before + 1, ClientAlertFreshness.version(session.panel.id))
        assertEquals(listOf("/app/apiv2/resetTraffic"), requests.map { it.path })
        assertEquals("POST", requests.single().method)
        assertEquals("contract-test-token", requests.single().token)
        reply = { jo("success" to false, "msg" to "reset rejected").toString() }
        assertFalse(session.client.postEmpty("resetTraffic").success)
        assertEquals(before + 1, ClientAlertFreshness.version(session.panel.id))
        val readOnly = SuiClient(session.panel.copy(readOnly = true))
        try { assertTrue(runCatching { readOnly.postEmpty("resetTraffic") }.isFailure) }
        finally { readOnly.logout() }
        assertEquals(2, requests.size)
    }

    @Test fun panel164ConfigRoundTripKeepsFullHttpDialAndDnsSourceConditions() = runBlocking {
        session.load().getOrThrow()
        val config = session.data.value.config.deepCopy()
        val http = jo("tag" to "download", "detour" to "direct", "bind_interface" to "eth0",
            "inet4_bind_address" to "192.0.2.1", "inet6_bind_address" to "2001:db8::1",
            "routing_mark" to 12, "reuse_addr" to true, "bind_address_no_port" to true,
            "domain_resolver" to "dns-1", "future" to "keep")
        config.put("http_clients", jarr(listOf(http)))
        val rule = jo("action" to "route", "server" to "dns-1")
        Panel164.sourceIpMode(rule, "source_ip_cidr")
        rule.put("source_ip_cidr", jarr(listOf("10.0.0.0/8", "fd00::/8")))
        config.getJSONObject("dns").put("rules", jarr(listOf(rule)))
        reply = { envelope(jo("config" to config)) }
        session.save("config", "set", config).getOrThrow()
        val fields = requests.last().body.split('&').associate {
            val parts = it.split('=', limit = 2)
            URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts[1], "UTF-8")
        }
        val sent = JSONObject(requireNotNull(fields["data"]))
        assertEquals("config", fields["object"])
        assertEquals(JsonCanonical.text(config), JsonCanonical.text(sent))
        assertEquals(JsonCanonical.text(config), JsonCanonical.text(session.data.value.config))
    }

    @Test fun invalidGlobalResetIsReportedWithoutARestartOrBookkeepingWrite() = runBlocking {
        reply = { jo("success" to false, "msg" to "invalid cron spec <monthly>").toString() }
        val result = session.client.postForm("save", mapOf("object" to "settings", "action" to "set",
            "data" to jo("globalReset" to "monthly", "globalResetLast" to "123").toString()))
        assertFalse(result.success)
        assertTrue(result.msg.contains("invalid cron spec"))
        assertEquals(1, requests.size)
        assertFalse(URLDecoder.decode(requests.single().body, "UTF-8").contains("globalResetLast"))
    }

    @Test fun sessionsUseApiV2ArrayAndEncodedFilters() = runBlocking {
        reply = { jo("success" to true, "obj" to jarr(listOf(
            jo("id" to "older", "createdAt" to 10, "up" to 1, "down" to 2),
            jo("id" to "newer", "createdAt" to 20, "up" to 3, "down" to 4, "domain" to "example.test")
        ))).toString() }
        val rows = session.client.sessions("user", "alice & bob")
        assertEquals(listOf("newer", "older"), rows.map { it.getString("id") })
        assertEquals("/app/apiv2/sessions", requests.single().path)
        assertEquals("GET", requests.single().method)
        assertEquals("resource=user&tag=alice & bob", URLDecoder.decode(requests.single().query, "UTF-8"))
        assertEquals("contract-test-token", requests.single().token)
    }

    @Test fun sessionDisconnectIsExplicitUserFormAndReadOnlyBlocksIt() = runBlocking {
        reply = { jo("success" to true).toString() }
        assertTrue(session.client.closeUserSessions("alice & bob").success)
        assertEquals("/app/apiv2/closeSessions", requests.single().path)
        assertEquals("POST", requests.single().method)
        assertEquals("u=alice & bob", URLDecoder.decode(requests.single().body, "UTF-8"))
        assertTrue(runCatching { session.client.closeUserSessions(" ") }.isFailure)
        val readOnly = SuiClient(session.panel.copy(readOnly = true))
        try { assertTrue(runCatching { readOnly.closeUserSessions("alice") }.isFailure) }
        finally { readOnly.logout() }
        assertEquals(1, requests.size)
    }

    @Test fun unsupportedSessionsAndMalformedSessionDataAreNotShownAsEmpty() = runBlocking {
        reply = { jo("success" to false, "msg" to "unknown action: sessions").toString() }
        assertTrue(runCatching { session.client.sessions("user") }.isFailure)
        reply = { envelope(jo("unexpected" to true)) }
        assertTrue(runCatching { session.client.sessions("endpoint", "wg") }.isFailure)
        reply = { jo("success" to true, "obj" to JSONObject.NULL).toString() }
        assertTrue(session.client.sessions("user").isEmpty())
    }

    @Test fun certificateProbeUsesDomainAndPortFormOnApiV2() = runBlocking {
        reply = { envelope(jo("leafHash" to "fixture-hash")) }
        val result = session.client.postForm("getCertPing", mapOf("domain" to "example.test", "port" to "443"))
        assertEquals("fixture-hash", result.objObj()?.getString("leafHash"))
        assertEquals("/app/apiv2/getCertPing", requests.single().path)
        assertEquals("domain=example.test&port=443", requests.single().body)
        assertEquals("POST", requests.single().method)
    }

    @Test fun settingsRoundTripIgnores161BookkeepingAndPreservesSubscriptionStrings() = runBlocking {
        val stored = jo("webPort" to "2095", "subURI" to "https://vpn.example/sub/",
            "subJsonExt" to "{\"custom\":{\"keep\":true}}", "subClashExt" to "tun:\n  enable: true\n",
            "subEncode" to "false", "migratedSingBox114" to "true", "migratedEndpointTls" to "true",
            "someLaterBookkeepingRow" to "1", "maintenance" to "false", "secret" to "private")
        reply = { request ->
            if (request.method == "GET") envelope(stored)
            else {
                val form = request.body.split('&').associate { entry ->
                    val pair = entry.split('=', limit = 2)
                    URLDecoder.decode(pair[0], "UTF-8") to URLDecoder.decode(pair[1], "UTF-8")
                }
                val sent = JSONObject(requireNotNull(form["data"]))
                // Reproduce the 1.6.1 server's refusal of migration bookkeeping.
                if (sent.has("migratedSingBox114") || sent.has("someLaterBookkeepingRow"))
                    jo("success" to false, "msg" to "unknown setting: migratedSingBox114").toString()
                else envelope(jo("settings" to stored))
            }
        }
        val fetched = requireNotNull(session.client.get("settings").objObj())
        assertEquals(setOf("webPort", "subURI", "subJsonExt", "subClashExt", "subEncode"), fetched.keys().asSequence().toSet())
        // Also protect a raw caller or old cached draft that did not use the filtered GET.
        val response = session.client.postForm("save", mapOf("object" to "settings", "action" to "set", "data" to stored.toString()))
        assertTrue(response.success)
        val returned = requireNotNull(response.objObj()).getJSONObject("settings")
        assertEquals(fetched.toString(), returned.toString())
        assertEquals(stored.getString("subJsonExt"), returned.getString("subJsonExt"))
        assertEquals(stored.getString("subClashExt"), returned.getString("subClashExt"))
        assertEquals("false", returned.getString("subEncode"))
        assertTrue(stored.has("migratedSingBox114"))
        assertTrue(requests.all { it.path.startsWith("/app/apiv2/") })
        assertEquals(1, requests.count { it.method == "POST" })
    }

    @Test fun maintenanceUsesApiV2FormAndLoadsIntentionalStopState() = runBlocking {
        reply = { envelope(snapshot().put("maintenance", true)) }
        session.load().getOrThrow()
        assertTrue(session.data.value.maintenance)
        requests.clear()
        assertTrue(session.client.postForm("maintenance", mapOf("enable" to "false")).success)
        assertEquals("POST", requests.single().method)
        assertEquals("/app/apiv2/maintenance", requests.single().path)
        assertEquals("enable=false", requests.single().body)
        assertEquals("contract-test-token", requests.single().token)
    }

    @Test fun monitoringFetchesFullRecordsInBoundedGetOnlyBatches() = runBlocking {
        reply = { r ->
            val ids = r.query?.substringAfter("id=")?.let { URLDecoder.decode(it, "UTF-8").split(',').map(String::toLong) }
            envelope(jo("clients" to jarr((ids ?: (1L..205L).toList()).map { id ->
                jo("id" to id, "name" to "fixture-$id").apply {
                    if (ids != null) put("delayStart", true).put("resetDays", 30)
                }
            })))
        }
        val clients = session.client.fullClients()
        assertEquals(205, clients.length())
        assertTrue((0 until clients.length()).all { clients.getJSONObject(it).getBoolean("delayStart") })
        assertEquals(4, requests.size)
        assertTrue(requests.all { it.method == "GET" && it.path.endsWith("/apiv2/clients") })
    }

    @Test fun incompleteFullClientBatchFailsInsteadOfPretendingItIsComplete() = runBlocking {
        reply = { r -> envelope(jo("clients" to if (r.query == null) jarr(listOf(jo("id" to 1))) else JSONArray())) }
        assertTrue(runCatching { session.client.fullClients() }.isFailure)
    }

    @Test fun nullClientCollectionMeansEmptyPanel() = runBlocking {
        reply = { envelope(jo("clients" to JSONObject.NULL)) }
        assertEquals(0, session.client.fullClients().length())
        assertEquals(1, requests.size)
    }

    @Test fun fullLoadPopulatesCollectionsAndUsesTokenOnly() = runBlocking {
        assertTrue(session.load().isSuccess)
        assertTrue(session.data.value.loaded)
        assertEquals("alice", session.data.value.clients.single().getString("name"))
        assertEquals("vless-edge", session.data.value.inbounds.single().getString("tag"))
        assertEquals(listOf("alice"), session.data.value.onlines.user)
        assertEquals("/app/apiv2/load", requests.single().path)
        assertEquals("contract-test-token", requests.single().token)
        assertNull(requests.single().query)
    }

    @Test fun nullCollectionsClearPreviousDataAndNoLocalClockCursorIsSent() = runBlocking {
        session.load().getOrThrow()
        reply = { envelope(snapshot().put("clients", JSONObject.NULL).put("inbounds", JSONObject.NULL)) }
        session.load().getOrThrow()
        assertTrue(session.data.value.clients.isEmpty())
        assertTrue(session.data.value.inbounds.isEmpty())
        assertTrue(requests.all { it.query == null })
    }

    @Test fun invalidTokenIsAnErrorEvenWithHttp200AndKeepsLastGoodData() = runBlocking {
        session.load().getOrThrow()
        reply = { """{"success":false,"msg":"invalid token","obj":null}""" }
        assertTrue(session.load().isFailure)
        assertEquals("alice", session.data.value.clients.single().getString("name"))
        assertEquals(ApiTokenError.MESSAGE, session.syncError.value)
    }

    @Test fun missingCollectionsAreFetchedBeforeMarkingLoaded() = runBlocking {
        reply = { r ->
            if (r.path.endsWith("/load")) envelope(jo("onlines" to JSONObject()))
            else {
                val key = r.path.substringAfterLast('/')
                envelope(jo(key to snapshot().get(key)))
            }
        }
        assertTrue(session.load().isSuccess)
        assertTrue(requests.any { it.path.endsWith("/clients") })
        assertTrue(requests.any { it.path.endsWith("/inbounds") })
        assertEquals(1, session.data.value.clients.size)
    }

    @Test fun saveRequiresInitialGetAndSerializesStringPayloadAsJson() = runBlocking {
        assertTrue(session.save("outbounds", "del", "edge \"one\"").isFailure)
        assertTrue(requests.isEmpty())
        session.load().getOrThrow()
        reply = { envelope(jo("outbounds" to JSONArray())) }
        session.save("outbounds", "del", "edge \"one\"").getOrThrow()
        val sent = requests.last()
        val fields = sent.body.split("&").associate {
            val parts = it.split("=", limit = 2)
            URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts[1], "UTF-8")
        }
        assertEquals("POST", sent.method)
        assertEquals("/app/apiv2/save", sent.path)
        assertEquals(JSONObject.quote("edge \"one\""), fields["data"])
        assertEquals("del", fields["action"])
        assertTrue(session.data.value.outbounds.isEmpty())
    }

    @Test fun detailGetRetainsFieldsMissingFromClientSummary() = runBlocking {
        session.load().getOrThrow()
        val full = snapshot().getJSONArray("clients").getJSONObject(0)
            .put("config", jo("vless" to jo("uuid" to "keep-this-uuid")))
            .put("links", jarr(listOf(jo("type" to "external", "uri" to "vless://keep"))))
            .put("autoReset", true).put("resetDays", 30).put("futureField", "preserve")
        reply = { envelope(jo("clients" to jarr(listOf(full)))) }
        val fetched = session.fetchRecord("clients", 7)
        assertEquals("id=7", requests.last().query)
        assertEquals("keep-this-uuid", fetched.getJSONObject("config").getJSONObject("vless").getString("uuid"))
        assertTrue(fetched.getBoolean("autoReset"))
        assertEquals("preserve", fetched.getString("futureField"))
    }

    @Test fun collectionEditorsReadWrappedArraysAndSelectTheRequestedId() = runBlocking {
        for (collection in listOf("tls", "outbounds", "endpoints", "services")) {
            reply = { envelope(jo(collection to jarr(listOf(
                jo("id" to 1, "name" to "other"),
                jo("id" to 9, "name" to "selected", "future" to jo("keep" to true))
            )))) }
            val record = session.fetchRecord(collection, 9)
            assertEquals("selected", record.getString("name"))
            assertTrue(record.getJSONObject("future").getBoolean("keep"))
            assertEquals("/app/apiv2/$collection", requests.last().path)
            assertNull(requests.last().query)
        }
    }

    @Test fun missingOrMalformedEditorRecordsFailInsteadOfReturningBlank() = runBlocking {
        reply = { envelope(jo("tls" to JSONArray())) }
        assertTrue(runCatching { session.fetchRecord("tls", 9) }.isFailure)
        reply = { """{"success":false,"msg":"not authorized","obj":{"tls":[{"id":9}]}}""" }
        assertEquals("not authorized", runCatching { session.fetchRecord("tls", 9) }.exceptionOrNull()?.message)
    }

    @Test fun webSessionEndpointsAreRejectedBeforeAnyNetworkRequest() = runBlocking {
        assertTrue(runCatching { session.client.postForm("changePass", emptyMap()) }.isFailure)
        assertTrue(runCatching { session.client.get("tokens") }.isFailure)
        assertTrue(runCatching { session.client.get("legacy:load") }.isFailure)
        assertTrue(requests.isEmpty())
    }

    @Test fun databaseDownloadRejectsJsonErrorEnvelope() = runBlocking {
        reply = { """{"success":false,"msg":"invalid token","obj":null}""" }
        assertEquals(ApiTokenError.MESSAGE, runCatching { session.client.download("getdb") }.exceptionOrNull()?.message)
    }

    @Test fun databaseStreamValidatesBeforeOpeningDestination() = runBlocking {
        reply = { """{"success":false,"msg":"invalid token","obj":null}""" }
        var opened = false
        val result = runCatching { session.client.downloadDatabase { opened = true; java.io.ByteArrayOutputStream() } }
        assertTrue(result.isFailure)
        assertFalse(opened)
    }

    @Test fun databaseStreamsAllBytesToDestination() = runBlocking {
        val payload = "SQLite format 3\u0000" + "x".repeat(100000)
        reply = { payload }
        val output = java.io.ByteArrayOutputStream()
        val count = session.client.downloadDatabase { output }
        assertEquals(payload.toByteArray().size.toLong(), count)
        assertArrayEquals(payload.toByteArray(), output.toByteArray())
        assertEquals("/app/apiv2/getdb", requests.single().path)
    }

    @Test fun statusRetainsSystemInfoAndRequestsDatabaseCounts() = runBlocking {
        var first = true
        reply = {
            val obj = jo("cpu" to 23.5, "mem" to jo("current" to 1024, "total" to 4096), "db" to jo("clients" to 1))
            if (first) { obj.put("sys", jo("hostName" to "test-server", "coreVersion" to "1.14.4")); first = false }
            envelope(obj)
        }
        assertTrue(StatusStore.poll(session))
        assertTrue(StatusStore.poll(session))
        assertEquals("test-server", StatusStore.status.value!!.getJSONObject("sys").getString("hostName"))
        assertEquals("1.14.4", StatusStore.status.value!!.getJSONObject("sys").getString("coreVersion"))
        assertEquals(23.5f, StatusStore.history.value["h-cpu"]!!.last(), 0.01f)
        assertTrue(URLDecoder.decode(requests.last().query, "UTF-8").contains("db"))
    }

    @Test fun rejectedSaveDoesNotReplaceGoodCollections() = runBlocking {
        session.load().getOrThrow()
        reply = { """{"success":false,"msg":"invalid inbound","obj":{"inbounds":null}}""" }
        assertTrue(session.save("inbounds", "edit", jo("id" to 3)).isFailure)
        assertEquals("vless-edge", session.data.value.inbounds.single().getString("tag"))
        assertEquals("invalid inbound", session.lastError)
    }

    @Test fun malformedEnvelopeAndConfigProduceActionableErrors() = runBlocking {
        reply = { """{"status":"ok"}""" }
        assertFalse(session.client.get("load").success)
        assertTrue(session.client.get("load").msg.isNotBlank())
        reply = { envelope(snapshot().put("config", "not-a-config")) }
        assertTrue(session.load().isFailure)
        assertFalse(session.data.value.loaded)
    }

    @Test fun inboundGetEditPostKeepsUnknownFieldsAndNestedTransport() = runBlocking {
        session.load().getOrThrow()
        val full = jo("id" to 3, "type" to "vless", "tag" to "edge", "future_option" to "keep",
            "transport" to jo("type" to "ws", "path" to "/old", "headers" to jo("X-Custom" to "keep")))
        reply = { envelope(jo("inbounds" to jarr(listOf(full)))) }
        val fetched = session.fetchRecord("inbounds", 3)
        assertEquals("id=3", requests.last().query)
        fetched.getJSONObject("transport").put("path", "/new")
        session.save("inbounds", "edit", fetched).getOrThrow()
        val encoded = requests.last().body.split('&').first { it.startsWith("data=") }.substringAfter('=')
        val sent = JSONObject(URLDecoder.decode(encoded, "UTF-8"))
        assertEquals("keep", sent.getString("future_option"))
        assertEquals("/new", sent.getJSONObject("transport").getString("path"))
        assertEquals("keep", sent.getJSONObject("transport").getJSONObject("headers").getString("X-Custom"))
    }

    @Test fun everyProtocolDefaultContainsItsDiscriminator() {
        IN_TYPES.forEach { assertEquals(it, createDefaultInbound(it).getString("type")) }
        OUT_TYPES.forEach { assertEquals(it, createDefaultOutbound(it).getString("type")) }
        listOf("derp", "resolved", "ssm-api", "api", "oom-killer").forEach { assertEquals(it, createDefaultService(it).getString("type")) }
        assertEquals("۱۲۳", Digits.toFa("۱۲۳"))
        assertEquals("۱۲۳", Digits.toFa("123"))
    }
}
