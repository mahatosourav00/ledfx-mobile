package org.ledfxmobile.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.ledfxmobile.app.net.NearbyNetwork
import org.ledfxmobile.app.net.WifiScan

private const val SHOWN = 6

/** "Find nearby networks" button and its list. Asks for location access the first time. */
@Composable
fun WifiPicker(enabled: Boolean, onPick: (NearbyNetwork) -> Unit) {
    val context = LocalContext.current
    var round by remember { mutableIntStateOf(0) } // 0 = not asked to scan yet
    var scanning by remember { mutableStateOf(false) }
    var networks by remember { mutableStateOf<List<NearbyNetwork>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var fix by remember { mutableStateOf<Intent?>(null) } // settings page that solves [problem]
    var showAll by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }

    fun fail(text: String, settings: Intent?) {
        problem = text
        fix = settings
        scanning = false
        open = false
    }

    fun start() {
        if (!WifiScan.isLocationOn(context)) {
            fail(
                "Turn on the phone's Location. Android needs it to list Wi-Fi names.",
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
            )
            return
        }
        problem = null
        fix = null
        open = true
        round++
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (WifiScan.hasPermission(context)) start()
        else fail(
            "Allow precise location to list nearby Wi-Fi, or type the name below.",
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
        )
    }

    var stop by remember { mutableStateOf<(() -> Unit)?>(null) }
    DisposableEffect(Unit) { onDispose { stop?.invoke() } }
    LaunchedEffect(round) {
        if (round == 0) return@LaunchedEffect
        scanning = true
        networks = WifiScan.results(context)
        stop?.invoke()
        stop = WifiScan.scan(context) {
            networks = WifiScan.results(context)
            scanning = false
        }
        delay(10_000) // some phones never report back
        scanning = false
    }

    Column {
        OutlinedButton(
            enabled = enabled && !scanning,
            onClick = {
                if (WifiScan.hasPermission(context)) start()
                else permission.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Wifi, null)
            Text(if (scanning) "  Looking…" else if (round == 0) "  Find nearby Wi-Fi" else "  Scan again")
        }
        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
        problem?.let { text ->
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            fix?.let { intent -> TextButton(onClick = { context.startActivity(intent) }) { Text("Open settings") } }
        }
        if (open) {
            // Lights with the factory name come first; show all of those, plus the strongest others.
            val wled = networks.count { it.looksLikeWled }
            val visible = if (showAll) networks else networks.take(maxOf(SHOWN, wled))
            visible.forEach { n ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = enabled) { open = false; onPick(n) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (n.looksLikeWled) Icons.Rounded.Lightbulb else Icons.Rounded.Wifi, null,
                        tint = if (n.looksLikeWled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(n.ssid, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            when {
                                n.level >= -55 -> "Strong signal"
                                n.level >= -70 -> "Good signal"
                                else -> "Weak signal"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (n.secured) Icon(Icons.Rounded.Lock, "Has a password", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!scanning && networks.isEmpty()) {
                Text("No networks found. Check that the light is on and nearby.", style = MaterialTheme.typography.bodySmall)
            }
            if (!showAll && networks.size > visible.size) {
                TextButton(onClick = { showAll = true }) { Text("Show all ${networks.size}") }
            }
        }
    }
}
