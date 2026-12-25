package org.ledfxmobile.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.ledfxmobile.app.engine.LightEngine
import org.ledfxmobile.app.model.DeviceConfig
import org.ledfxmobile.app.model.DeviceKind
import org.ledfxmobile.app.net.WledApi
import org.ledfxmobile.app.net.WledDirect
import org.ledfxmobile.app.net.WledInfo

/** Connection state of a light reached through its own Wi-Fi, with a button to change it. */
@Composable
fun DirectLinkStatus(device: DeviceConfig, link: WledDirect.Link, modifier: Modifier = Modifier) {
    val status = if (link.ssid == device.apSsid) link.status else WledDirect.Status.OFF
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when (status) {
                WledDirect.Status.OFF -> "Not connected"
                WledDirect.Status.CONNECTING -> "Connecting…"
                WledDirect.Status.CONNECTED -> "Connected directly. Other apps keep their internet."
                WledDirect.Status.FAILED -> link.problem ?: "Couldn't connect"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (status == WledDirect.Status.FAILED) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        when (status) {
            WledDirect.Status.OFF, WledDirect.Status.FAILED ->
                TextButton(onClick = { WledDirect.ensure(device) }) { Text("Connect") }
            WledDirect.Status.CONNECTING ->
                TextButton(onClick = { WledDirect.disconnect() }) { Text("Cancel") }
            WledDirect.Status.CONNECTED ->
                TextButton(onClick = { WledDirect.disconnect() }) { Text("Disconnect") }
        }
    }
}

/** "Add device" section for lights without a router. Filled in with WLED's factory settings. */
@Composable
fun AddDirectSection(onAdded: () -> Unit) {
    val scope = rememberCoroutineScope()
    var ssid by remember { mutableStateOf(WledDirect.DEFAULT_SSID) }
    var password by remember { mutableStateOf(WledDirect.DEFAULT_PASSWORD) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Closing the sheet halfway shouldn't leave the phone on a light that was never added.
    DisposableEffect(Unit) { onDispose { WledDirect.releaseIfUnused(LightEngine.devices.value) } }

    Column {
        Text("No router? Connect directly", style = MaterialTheme.typography.titleSmall)
        Text(
            "Only this app joins the light's Wi-Fi, so your other apps stay on mobile data. " +
                "If the phone is on another Wi-Fi, that may disconnect.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        WifiPicker(enabled = !busy) { n ->
            ssid = n.ssid
            if (!n.secured) password = "" else if (password.isEmpty()) password = WledDirect.DEFAULT_PASSWORD
            error = null
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = ssid,
            onValueChange = { ssid = it; error = null },
            label = { Text("Light's Wi-Fi name") },
            singleLine = true,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; error = null },
            label = { Text("Password") },
            supportingText = { Text("New WLED lights use ${WledDirect.DEFAULT_PASSWORD}") },
            singleLine = true,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Button(
            enabled = !busy,
            onClick = {
                error = WledDirect.checkDetails(ssid, password)
                if (error == null) {
                    busy = true
                    scope.launch {
                        val result = addDirect(ssid, password)
                        busy = false
                        if (result == null) onAdded() else error = result
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) { Text(if (busy) "Connecting…" else "Connect directly") }
    }
}

/** Connects, checks that WLED answers, and saves the light. Returns what went wrong, or null. */
private suspend fun addDirect(ssid: String, password: String): String? {
    WledDirect.connect(ssid, password)
    val link = WledDirect.awaitResult(ssid)
    val network = link.network ?: return link.problem ?: "The connection was cancelled"
    var info: WledInfo? = null
    for (attempt in 1..3) {
        info = WledApi.fetchInfo(WledDirect.AP_HOST, network)
        if (info != null) break
        delay(500)
    }
    if (info == null) {
        WledDirect.releaseIfUnused(LightEngine.devices.value)
        return "Connected to $ssid, but WLED didn't answer"
    }
    val existing = LightEngine.devices.value.firstOrNull { it.apSsid == ssid }
    if (existing != null) {
        LightEngine.updateDevice(existing.id) { it.copy(apPassword = password, ledCount = info.ledCount) }
    } else {
        LightEngine.addDevice(
            DeviceConfig(
                name = info.name, kind = DeviceKind.WLED, host = WledDirect.AP_HOST,
                ledCount = info.ledCount, apSsid = ssid, apPassword = password,
            )
        )
    }
    return null
}
