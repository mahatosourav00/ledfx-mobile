package org.ledfxmobile.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import org.ledfxmobile.app.overlay.FloatingControls
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.ledfxmobile.app.audio.AudioSourceType
import org.ledfxmobile.app.effects.Palettes
import org.ledfxmobile.app.engine.LightEngine

@Composable
fun AudioScreen(padding: PaddingValues, onRequestPhoneAudio: () -> Unit) {
    val source by LightEngine.audioSource.collectAsStateWithLifecycle()
    val audio by LightEngine.audio.collectAsStateWithLifecycle()
    val problem by LightEngine.audioProblem.collectAsStateWithLifecycle()
    val reactivity by LightEngine.reactivity.collectAsStateWithLifecycle()
    val silence by LightEngine.silenceThreshold.collectAsStateWithLifecycle()
    val manual by LightEngine.manualGain.collectAsStateWithLifecycle()
    val sensitivity by LightEngine.sensitivity.collectAsStateWithLifecycle()
    var advanced by rememberSaveable { mutableStateOf(false) }
    val running by LightEngine.running.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        val p = problem
        if (running && p != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p, modifier = Modifier.weight(1f))
                    if (source == AudioSourceType.PHONE_AUDIO) {
                        Button(onClick = onRequestPhoneAudio) { Text("Allow") }
                    }
                }
            }
        }

        SectionTitle("Live")
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(16.dp)) {
                Spectrum(audio.bands, Modifier.fillMaxWidth().height(160.dp))
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.15f + 0.85f * audio.beatPulse)
                            )
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Beat", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.weight(1f))
                    Text(
                        when {
                            !running -> "Engine stopped"
                            audio.silent -> "Silence"
                            else -> "Listening"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Meter("Volume", audio.volume)
                Meter("Bass", audio.lows)
                Meter("Mids", audio.mids)
                Meter("Highs", audio.highs)
            }
        }

        SectionTitle("Reactivity")
        LabeledSlider("How punchy the lights are", reactivity) { LightEngine.setReactivity(it) }
        Text(
            "Lower is fuller and softer; higher is darker between hits and catches more beats.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Manual sensitivity")
                Text(
                    "Stops background noise being boosted. Helps with the microphone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = manual, onCheckedChange = { LightEngine.setManualGain(it) })
        }
        if (manual) {
            LabeledSlider("Sensitivity", sensitivity) { LightEngine.setSensitivity(it) }
            Text(
                "Lower it until only the music lights up; raise it if the music looks too dim.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Hide advanced" else "Advanced") }
        if (advanced) {
            LabeledSlider("Ignore sounds quieter than", silence) { LightEngine.setSilenceThreshold(it) }
            Text(
                "Raise it if the lights move with no music; lower it if they stay still during quiet music.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        FloatingControlsSetting()
    }
}

@Composable
private fun Meter(label: String, value: Float) {
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(64.dp))
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(CircleShape),
        )
    }
}

@Composable
private fun Spectrum(bands: FloatArray, modifier: Modifier) {
    val palette = Palettes.get("neon")
    Canvas(modifier) {
        val n = bands.size
        val slot = size.width / n
        val barW = slot * 0.7f
        drawRoundRect(Color(0xFF0B0B10), cornerRadius = CornerRadius(16f, 16f))
        for (i in 0 until n) {
            val v = bands[i].coerceIn(0f, 1f)
            val h = (size.height - 8f) * maxOf(0.02f, v)
            drawRoundRect(
                color = rgbColor(palette.clamped(i / (n - 1f))),
                topLeft = Offset(i * slot + (slot - barW) / 2, size.height - 4f - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2, barW / 2),
            )
        }
    }
}

/** Switch for the floating control bubble that appears over other apps (YouTube, …). */
@Composable
private fun FloatingControlsSetting() {
    val context = LocalContext.current
    val enabled by FloatingControls.enabled.collectAsStateWithLifecycle()
    var canDraw by remember { mutableStateOf(FloatingControls.canDraw(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canDraw = FloatingControls.canDraw(context) }

    SectionTitle("Floating controls")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Show controls over other apps")
            Text(
                "A small bubble to change effects and brightness while music plays in another app, " +
                    "without leaving it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = {
                FloatingControls.setEnabled(it)
                if (it && !canDraw) FloatingControls.openPermissionSettings(context)
            },
        )
    }
    if (enabled && !canDraw) {
        Text(
            "Android needs your permission to show it. Allow \"Display over other apps\" for LedFx Mobile.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(onClick = { FloatingControls.openPermissionSettings(context) }) { Text("Open settings") }
    }
}
