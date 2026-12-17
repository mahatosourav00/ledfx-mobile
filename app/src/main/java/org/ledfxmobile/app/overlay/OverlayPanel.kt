package org.ledfxmobile.app.overlay

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.ledfxmobile.app.service.EngineService
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.ledfxmobile.app.audio.AudioSourceType
import org.ledfxmobile.app.effects.EffectCategory
import org.ledfxmobile.app.effects.Effects
import org.ledfxmobile.app.effects.Palettes
import org.ledfxmobile.app.effects.Preset
import org.ledfxmobile.app.engine.LightEngine
import org.ledfxmobile.app.ui.rgbColor
import kotlin.math.roundToInt

private const val AUTO_COLLAPSE_MS = 6000L

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun OverlayContent(
    mode: OverlayMode,
    dockLeft: Boolean,
    panelWidthDp: Int,
    panelMaxHeightDp: Int,
    onBubbleTouch: (MotionEvent) -> Boolean,
    onCollapse: () -> Unit,
    onOpenApp: () -> Unit,
) {
    when (mode) {
        OverlayMode.DOCKED -> EdgeArrow(dockLeft, onBubbleTouch)
        OverlayMode.BUBBLE -> Bubble(onBubbleTouch)
        OverlayMode.PANEL -> ControlPanel(panelWidthDp, panelMaxHeightDp, onCollapse, onOpenApp)
    }
}

/** The bubble's resting state: a thin translucent tab on the screen edge with a small arrow. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun EdgeArrow(left: Boolean, onTouch: (MotionEvent) -> Boolean) {
    val r = 12.dp
    Box(
        Modifier
            .size(width = OverlayController.TAB_DP.dp, height = 56.dp)
            .background(
                Color(0x8C0D0D12),
                if (left) RoundedCornerShape(topEnd = r, bottomEnd = r) else RoundedCornerShape(topStart = r, bottomStart = r),
            )
            .pointerInteropFilter { onTouch(it) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (left) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
            "Show LedFx controls",
            tint = Color(0xCCFFFFFF),
        )
    }
}

/** Round button with a ring in the lights' current colours, so it reads as part of the show. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Bubble(onTouch: (MotionEvent) -> Boolean) {
    val devices by LightEngine.devices.collectAsStateWithLifecycle()
    val d = devices.firstOrNull { it.enabled }
    val colors = remember(d?.settings?.paletteId, d?.settings?.customGradient) {
        val c = d?.let { Palettes.resolve(it.settings.paletteId, it.settings.customGradient).previewColors }
            ?.map { rgbColor(it) }.orEmpty()
        (if (c.size >= 2) c else listOf(Color(0xFFFF5C7A), Color(0xFF8C7BFF))) + (c.firstOrNull() ?: Color(0xFFFF5C7A))
    }
    Box(
        Modifier
            .size(OverlayController.BUBBLE_DP.dp)
            .background(Color(0xE60D0D12), CircleShape)
            .pointerInteropFilter { onTouch(it) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(OverlayController.BUBBLE_DP.dp)) {
            val w = 4.dp.toPx()
            drawArc(
                brush = Brush.sweepGradient(colors),
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w),
                style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        Icon(Icons.Rounded.GraphicEq, "Open LedFx controls", tint = Color.White)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlPanel(widthDp: Int, maxHeightDp: Int, onCollapse: () -> Unit, onOpenApp: () -> Unit) {
    val devices by LightEngine.devices.collectAsStateWithLifecycle()
    val userPresets by LightEngine.userPresets.collectAsStateWithLifecycle()
    val master by LightEngine.masterBrightness.collectAsStateWithLifecycle()
    val running by LightEngine.running.collectAsStateWithLifecycle()
    val source by LightEngine.audioSource.collectAsStateWithLifecycle()
    val sharing by LightEngine.sharing.collectAsStateWithLifecycle()
    val problem by LightEngine.audioProblem.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // null = all lights
    var target by remember { mutableStateOf<String?>(null) }
    val active = devices.filter { it.enabled }
    if (target != null && active.none { it.id == target }) target = null
    val ids = if (target == null) active.map { it.id } else listOf(target!!)
    val ref = active.firstOrNull { it.id in ids }

    var pinned by remember { mutableStateOf(false) }
    var lastTouch by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(lastTouch, pinned) {
        if (!pinned) {
            delay(AUTO_COLLAPSE_MS)
            onCollapse()
        }
    }

    Card(
        modifier = Modifier
            .width(widthDp.dp)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastTouch = System.nanoTime()
                    }
                }
            },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            Modifier
                .heightIn(max = maxHeightDp.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ---- header: live status, open app, close
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(9.dp).background(
                        if (running) Color(0xFF4CD27A) else MaterialTheme.colorScheme.outline, CircleShape
                    )
                )
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("LedFx", fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            !running -> "Lights are stopped"
                            problem != null -> problem!!
                            else -> "Listening to " +
                                (if (source == AudioSourceType.PHONE_AUDIO) "phone audio" else "the microphone")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (running && problem != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onOpenApp) { Text("Open app") }
                IconButton(onClick = onCollapse, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Close, "Close panel")
                }
            }

            if (ref == null) {
                Text(
                    "No lights yet. Open the app and tap Add device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }

            // ---- which lights
            if (active.size > 1) {
                Label("CONTROLLING")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = target == null, onClick = { target = null }, label = { Text("All lights") })
                    active.forEach { d ->
                        FilterChip(selected = target == d.id, onClick = { target = d.id }, label = { Text(d.name, maxLines = 1) })
                    }
                }
            }
            HorizontalDivider()

            // ---- effect: category tabs, then a list to tap
            val effectId = ref.settings.effectId
            val current = Effects.info(effectId)
            var category by remember { mutableStateOf(current.category) }
            LaunchedEffect(effectId) { category = Effects.info(effectId).category }
            fun setEffect(id: String) = LightEngine.updateSettingsFor(ids) { it.copy(effectId = id) }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("EFFECT", Modifier.weight(1f))
                Text(
                    current.name, style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EffectCategory.entries.forEach { c ->
                    FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.title, maxLines = 1) })
                }
            }
            Column(
                Modifier.heightIn(max = 176.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Effects.all.filter { it.category == category }.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { info ->
                            EffectButton(info.name, info.id == effectId, Modifier.weight(1f)) { setEffect(info.id) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            FilledTonalButton(
                onClick = { setEffect(Effects.random(effectId)) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Icon(Icons.Rounded.Casino, null, Modifier.size(18.dp))
                Text("  Surprise me")
            }
            HorizontalDivider()

            // ---- presets for this effect
            val presets = remember(effectId, userPresets) {
                userPresets.filter { it.effectId == effectId } + Preset.builtInFor(effectId)
            }
            Label("PRESETS FOR ${current.name.uppercase()}")
            if (presets.isEmpty()) {
                Text("None for this effect.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { p ->
                        FilterChip(
                            selected = p.isActive(ref.settings),
                            onClick = { LightEngine.updateSettingsFor(ids) { p.applyTo(it) } },
                            label = { Text(p.name, maxLines = 1) },
                            leadingIcon = p.gradient?.takeIf { it.size >= 2 }?.let { g ->
                                {
                                    Box(
                                        Modifier.size(width = 22.dp, height = 14.dp)
                                            .background(Brush.horizontalGradient(g.map { rgbColor(it) }), RoundedCornerShape(4.dp))
                                    )
                                }
                            },
                        )
                    }
                }
            }
            HorizontalDivider()

            // ---- brightness
            Label("BRIGHTNESS")
            SliderRow(if (active.size > 1 && target == null) "These lights" else ref.name, ref.settings.brightness) { v ->
                LightEngine.updateSettingsFor(ids) { it.copy(brightness = v) }
            }
            SliderRow("Master (all lights)", master) { LightEngine.setMasterBrightness(it) }

            // ---- footer
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = pinned, onClick = { pinned = !pinned },
                    label = { Text("Keep open") },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, null, Modifier.size(16.dp)) },
                )
                Text(
                    if (pinned) "Stays until you close it" else "Closes after 6 s idle",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
            HorizontalDivider()

            // ---- stop things
            if (sharing) {
                OutlinedButton(
                    onClick = { LightEngine.releaseProjection() },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                ) {
                    Icon(Icons.Rounded.ScreenShare, null, Modifier.size(18.dp))
                    Text("  Stop screen sharing")
                }
                Text(
                    "Ends Android's screen-sharing indicator. Phone audio stops until you allow it again in the app.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { EngineService.stop(context) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(Icons.Rounded.StopCircle, null, Modifier.size(18.dp))
                Text("  Stop engine")
            }
        }
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun EffectButton(name: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, onChange: (Float) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LightMode, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 6.dp),
            )
            Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        }
        Slider(value = value, onValueChange = onChange)
    }
}
