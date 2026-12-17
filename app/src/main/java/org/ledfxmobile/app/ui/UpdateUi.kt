package org.ledfxmobile.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.ledfxmobile.app.update.UpdateState
import org.ledfxmobile.app.update.Updater

/** Shown on the Lights tab when a newer version has been found. */
@Composable
fun UpdateBanner(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by Updater.state.collectAsStateWithLifecycle()
    val dismissed by Updater.dismissedVersion.collectAsStateWithLifecycle()
    val info = when (val s = state) {
        is UpdateState.Available -> s.info
        is UpdateState.Downloading -> s.info
        is UpdateState.Downloaded -> s.info
        else -> null
    } ?: return
    if (state is UpdateState.Available && dismissed == info.version) return

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SystemUpdate, null)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Update available", fontWeight = FontWeight.SemiBold)
                Text("Version ${info.version}", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onOpen) { Text("View") }
            if (state is UpdateState.Available) {
                IconButton(onClick = { Updater.dismiss(context, info.version) }) { Icon(Icons.Rounded.Close, "Dismiss") }
            }
        }
    }
}

/** Check / download / install flow, opened from the banner or the top-bar button. */
@Composable
fun UpdateDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state by Updater.state.collectAsStateWithLifecycle()
    val current = Updater.currentVersion(context)

    fun close() {
        if (state !is UpdateState.Downloading) Updater.reset()
        onDismiss()
    }

    when (val s = state) {
        is UpdateState.Idle -> AlertDialog(
            onDismissRequest = ::close,
            title = { Text("Software update") },
            text = { Text("You have version $current.") },
            confirmButton = { TextButton(onClick = { Updater.check(context) }) { Text("Check for updates") } },
            dismissButton = { TextButton(onClick = ::close) { Text("Close") } },
        )
        is UpdateState.Checking -> AlertDialog(
            onDismissRequest = ::close,
            title = { Text("Checking for updates") },
            text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
            confirmButton = {},
            dismissButton = { TextButton(onClick = ::close) { Text("Close") } },
        )
        is UpdateState.UpToDate -> AlertDialog(
            onDismissRequest = ::close,
            title = { Text("You're up to date") },
            text = { Text("LedFx Mobile ${s.current} is the latest version.") },
            confirmButton = { TextButton(onClick = ::close) { Text("OK") } },
        )
        is UpdateState.Available -> AlertDialog(
            onDismissRequest = ::close,
            title = { Text("Version ${s.info.version} is available") },
            text = { UpdateDetails(current, s.info.notes, s.info.apkSize) },
            confirmButton = { TextButton(onClick = { Updater.download(context, s.info) }) { Text("Download") } },
            dismissButton = { TextButton(onClick = ::close) { Text("Later") } },
        )
        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Downloading ${s.info.version}") },
            text = {
                if (s.progress >= 0f) LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { Updater.cancelDownload() }) { Text("Cancel") } },
        )
        is UpdateState.Downloaded -> AlertDialog(
            onDismissRequest = ::close,
            title = { Text("Ready to install") },
            text = {
                Text(
                    "Version ${s.info.version} was downloaded. Android will ask you to confirm the install; " +
                        "the app restarts afterwards. If Android asks, allow installs from LedFx Mobile first, " +
                        "then tap Install again."
                )
            },
            confirmButton = { TextButton(onClick = { Updater.install(context, s.file) }) { Text("Install") } },
            dismissButton = { TextButton(onClick = ::close) { Text("Later") } },
        )
        is UpdateState.Failed -> AlertDialog(
            onDismissRequest = ::close,
            title = { Text("Update problem") },
            text = { Text(s.message) },
            confirmButton = {
                TextButton(onClick = { if (s.info != null) Updater.download(context, s.info) else Updater.check(context) }) { Text("Try again") }
            },
            dismissButton = { TextButton(onClick = ::close) { Text("Close") } },
        )
    }
}

@Composable
private fun UpdateDetails(current: String, notes: String, size: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val mb = if (size > 0) " · %.1f MB".format(size / 1_048_576.0) else ""
        Text("You have $current$mb", style = MaterialTheme.typography.bodySmall)
        if (notes.isNotBlank()) {
            Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                Text(notes, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
