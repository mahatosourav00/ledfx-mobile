package org.ledfxmobile.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.ledfxmobile.app.audio.AudioSourceType
import org.ledfxmobile.app.engine.LightEngine

private const val QUIET_AFTER_MS = 10_000L

/** While running: what the lights listen to, a way to change it, and why nothing is happening. */
@Composable
fun ListeningStatus(onChange: () -> Unit) {
    val source by LightEngine.audioSource.collectAsStateWithLifecycle()
    val problem by LightEngine.audioProblem.collectAsStateWithLifecycle()
    val phone = source == AudioSourceType.PHONE_AUDIO

    // True once nothing has been heard for a while; any sound clears it.
    var quiet by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        quiet = false
        var lastSound = System.currentTimeMillis()
        while (true) {
            delay(500)
            val now = System.currentTimeMillis()
            if (!LightEngine.audio.value.silent) lastSound = now
            quiet = now - lastSound >= QUIET_AFTER_MS
        }
    }

    val warning = problem ?: if (quiet) {
        if (phone) "No sound detected. Is music playing? Some apps block capture, so try the microphone."
        else "No sound detected. Is music playing near the phone?"
    } else null

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (warning != null) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (phone) Icons.Rounded.MusicNote else Icons.Rounded.Mic, null)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    "Listening to: " + if (phone) "Phone audio" else "Microphone",
                    style = MaterialTheme.typography.bodyMedium,
                )
                warning?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            TextButton(onClick = onChange) { Text("Change") }
        }
    }
}
