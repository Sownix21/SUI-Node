package com.sonix21.suinode.ui.screens.endpoints

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.sonix21.suinode.core.*
import com.sonix21.suinode.ui.glass.*
import com.sonix21.suinode.ui.shared.QrImage
import com.sonix21.suinode.ui.screens.useSession
import com.sonix21.suinode.data.Urls
import kotlinx.coroutines.*
import org.json.JSONObject

@Composable
internal fun ImportProfile(apply: (JSONObject) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var raw by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    fun parse(read: () -> String) {
        if (busy) return
        busy = true
        rows = emptyList()
        scope.launch {
            try {
                rows = withContext(Dispatchers.IO) { EndpointProfiles.parse(read()) }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { ToastBus.show("Invalid or unsupported profile. Use .conf, .ovpn or endpoint JSON (up to 512 KiB).") }
            finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) parse {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                val data = ByteArray(524289)
                var n = 0
                while (n < data.size) {
                    val read = input.read(data,n,data.size-n)
                    if (read <= 0) break
                    n += read
                }
                require(n < data.size)
                String(data,0,n,Charsets.UTF_8)
            }
        }
    }
    GhostButton(if (open) "Close import" else "Import endpoint", enabled = !busy) {
        open = !open; rows = emptyList(); raw = ""
    }
    if (!open) return
    Text("Open a WireGuard, OpenVPN or JSON profile. Select one draft to review before saving. WARP must be registered separately.")
    GhostButton("Choose file", enabled = !busy) { picker.launch(arrayOf("*/*")) }
    GlassTextField("Paste profile", raw, { raw = it; rows = emptyList() }, singleLine = false, minLines = 3, maxLines = 6, enabled = !busy)
    GhostButton("Parse profile", enabled = !busy && raw.isNotBlank()) { val source = raw; parse { source } }
    if (rows.isNotEmpty()) Text("Review server paths, credentials and CA trust. Only the first remote is used. Client DNS, scripts, routes and unsupported directives are not imported.", color = LocalGlass.current.warn)
    rows.forEachIndexed { index, profile ->
        GhostButton("Review ${index+1} · " + profile.optString("tag").ifBlank { profile.optString("type") }) {
            apply(profile); raw = ""; rows = emptyList(); open = false
        }
    }
}

@Composable
internal fun ServerProfiles(j: J) {
    val ext = j.ensureObj("ext")
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val host = Urls.host(useSession().panel.url).orEmpty()
    val users = j.arr("users")?.objList().orEmpty()
    var selected by remember(j.o) { mutableIntStateOf(-1) }
    var pending by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-openvpn-profile")) { uri ->
        val profile = pending
        pending = null
        if (uri != null && profile != null) scope.launch {
            try {
                withContext(Dispatchers.IO) { requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use { it.write(profile.toByteArray()) } }
                ToastBus.show("Profile exported")
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { ToastBus.show("Profile export failed") }
        }
    }
    SectionHeader("OpenVPN client profiles")
    GlassTextField("Public server", ext.str("server"), { ext.setStr("server",it) }, hint = host)
    GlassTextField("Client DNS (comma-separated)", ext.str("dns"), { ext.setStr("dns",it) })
    SwitchRow("Redirect gateway", ext.bool("redirect_gateway"), { ext["redirect_gateway"] = it })
    users.forEachIndexed { i, user ->
        GlassCard {
            GlassTextField("Username", user.optString("username"), { user.put("username",it) })
            GlassTextField("Password", user.optString("password"), { user.put("password",it) }, obscure = true)
            GhostButton("Remove user") { j.arr("users")?.remove(i); selected = -1; JsonEditSignal.bump() }
            GhostButton(if (selected == i) "Hide profile" else "Show QR and export") { selected = if (selected == i) -1 else i }
            if (selected == i) {
                val text = runCatching { OpenVpnExport.profile(j.o,user,host) }.getOrNull()
                if (text == null) Text("Check the username, password, server and port.")
                else {
                    Text("This profile includes the password. Save any edits to the panel before using it.", color = LocalGlass.current.warn)
                    text.lineSequence().filter { it.startsWith("# ") }.forEach { Text(it.drop(2), color = LocalGlass.current.warn) }
                    if (text.toByteArray().size <= 2953) QrImage(text) else Text("Too large for QR. Export the file instead.")
                    GhostButton("Copy profile") { clipboard.setText(AnnotatedString(text)); ToastBus.show("Copied") }
                    GhostButton("Save .ovpn") { pending = text; save.launch("client-${i+1}.ovpn") }
                }
            }
        }
    }
    GhostButton("Add OpenVPN user") {
        j.ensureArr("users").put(jo("username" to "user-" + Rand.seq(6), "password" to Rand.seq(24)))
        JsonEditSignal.bump()
    }
}
