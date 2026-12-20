package com.sonix21.suinode.ui.screens.clients

import androidx.compose.runtime.*
import androidx.compose.material3.Text
import com.sonix21.suinode.core.*
import com.sonix21.suinode.ui.glass.*
import com.sonix21.suinode.ui.screens.*
import org.json.JSONObject
import java.io.IOException

@Composable
internal fun FormatControls(j: J) {
    var show by remember(j.o) { mutableStateOf(false) }
    GhostButton(if (show) "Hide subscription formats" else "Subscription formats") { show = !show }
    if (show) {
        Text("The panel’s global restrictions still apply.")
        Panel212.formats.forEachIndexed { index, name ->
            val bit = 1 shl index
            SwitchRow(name, j.int("disabledFormats") and bit == 0, { enabled ->
                val mask = j.int("disabledFormats")
                j["disabledFormats"] = if (enabled) mask and bit.inv() else mask or bit
            })
        }
    }
}

@Composable
internal fun PlanChooser(apply: (JSONObject) -> Unit) {
    val session = useSession()
    val runner = rememberRunner()
    var plans by remember(session) { mutableStateOf<List<JSONObject>>(emptyList()) }
    if (plans.isEmpty()) GhostButton("Load client plans") {
        runner.go {
            val response = session.client.get("plans")
            if (!response.success) throw IOException(response.msg)
            plans = response.objArr()?.objList().orEmpty().filter { it.optString("InboundIDs").isNotBlank() }
            if (plans.isEmpty()) ToastBus.show("No client plans available")
        }
    } else SelectField("Apply plan", null as Int?, plans.mapIndexed { i, p -> Opt(p.optString("Title"), i) },
        onChange = { i -> if (i != null) runCatching { apply(plans[i]) }.onFailure { ToastBus.show("Invalid client plan") } })
}

@Composable
internal fun DeviceManager(id: Long) {
    val session = useSession()
    val runner = rememberRunner()
    var open by remember(session, id) { mutableStateOf(false) }
    var selected by remember(session, id) { mutableStateOf<Long?>(null) }
    GhostButton(if (open) "Hide subscription devices" else "Subscription devices") { open = !open }
    if (!open) return
    val request = rememberReadRequest(session, id) {
        val result = session.client.get("devices", mapOf("id" to id.toString()))
        if (!result.success) throw IOException(result.msg)
        result.objArr()?.objList().orEmpty()
    }
    if (request.busy) Text("Loading devices…")
    if (request.error != null) GhostButton("Retry loading devices") { request.refresh() }
    if (request.value?.isEmpty() == true) Text("No registered devices")
    request.value.orEmpty().forEach { device ->
        GlassCard {
            Text(listOf("Label", "System", "App", "IP").map { device.optString(it) }.filter { it.isNotBlank() }.joinToString(" · "))
            Text("Last seen: " + Fmt.dateTime(device.optLong("Last")) + " · Fetches: " + device.optLong("Fetches"))
            if (!session.panel.readOnly && !runner.busy && !request.busy && device.optLong("ID") > 0)
                GhostButton("Forget device") { selected = device.optLong("ID") }
        }
    }
    selected?.let { device ->
        ConfirmDialog("Forget device", "Release this subscription slot? The device can register again on its next fetch.",
            confirmText = "Forget", onConfirm = { runner.go {
                try {
                    val result = session.client.postForm("forgetDevice", mapOf("client" to id.toString(), "device" to device.toString()))
                    if (!result.success) throw IOException(result.msg)
                } finally { request.refresh() }
            } }, onDismiss = { selected = null })
    }
}
