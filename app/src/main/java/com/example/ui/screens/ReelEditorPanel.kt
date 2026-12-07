package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.video.ChromaSettings
import com.example.data.video.EditAdjust
import com.example.data.video.EditEvent
import com.example.data.video.EditFreeze
import com.example.data.video.EditTemplate
import com.example.data.video.EditTemplates
import com.example.data.video.GreenKey
import com.example.data.video.EditLayer
import com.example.data.video.EditPart
import com.example.data.video.LayerKind
import com.example.data.video.LayerRenderer
import com.example.data.video.ReelEditMath
import com.example.data.video.Segment
import com.example.data.video.TransitionMath
import com.example.ui.theme.FiltromAmber

/** Studio ka poora edit state: parts (split/delete/speed), trim range, layers. */
class ReelEditState {
    var durationSec by mutableFloatStateOf(0f)
    var playhead by mutableFloatStateOf(0f)
    var scrubbing by mutableStateOf(false)
    var trimStart by mutableFloatStateOf(0f)
    var trimEnd by mutableFloatStateOf(0f)
    var selectedPart by mutableIntStateOf(0)
    var selectedLayer by mutableIntStateOf(-1)
    val parts = mutableStateListOf<EditPart>()
    val layers = mutableStateListOf<EditLayer>()
    val freezes = mutableStateListOf<EditFreeze>()
    var freezeDur by mutableFloatStateOf(2f)
    var reverse by mutableStateOf(false)
    var transition by mutableStateOf("None")
    var adjust by mutableStateOf(EditAdjust())
    var chroma by mutableStateOf(ChromaSettings())
    /** Template ke effects (Shake, Glitch...). Render D3c me aayega, abhi sirf yaad rakhte hain. */
    val events = mutableStateListOf<EditEvent>()
    var templateName by mutableStateOf("")
    private var nextId = 1L

    fun reset(duration: Float) {
        durationSec = duration
        playhead = 0f
        trimStart = 0f
        trimEnd = minOf(duration, ReelEditMath.MAX_REEL_SEC)
        parts.clear()
        if (duration > 0f) parts.add(EditPart(0f, duration))
        selectedPart = 0
        layers.clear()
        selectedLayer = -1
        freezes.clear()
        reverse = false
        transition = "None"
        adjust = EditAdjust()
        chroma = ChromaSettings()
        events.clear()
        templateName = ""
    }

    /** Template: transition + adjust + effects set karta hai. Filter ka naam studio khud set karta hai. */
    fun applyTemplate(t: EditTemplate) {
        transition = t.transition
        adjust = t.adjust
        events.clear()
        events.addAll(EditTemplates.buildEvents(t, outputLength()))
        templateName = if (t.label.contains("Reset")) "" else t.label
    }

    fun effectiveParts(): List<EditPart> = ReelEditMath.effectiveParts(parts, trimStart, trimEnd)

    fun keptParts(): List<EditPart> = effectiveParts().filter { !it.deleted }

    fun outputLength(): Float = ReelEditMath.outputLength(parts, trimStart, trimEnd, freezes.toList())

    fun segments(): List<Segment> =
        ReelEditMath.buildSegments(parts.toList(), trimStart, trimEnd, freezes.toList())

    /** Playhead par freeze frame jodta hai. Error message ya null. */
    fun addFreeze(): String? {
        val t = playhead
        val ok = effectiveParts().any { !it.deleted && t >= it.a && t < it.b - 0.1f }
        if (!ok) return "Freeze ke liye playhead kisi rakhe hue part ke andar rakho."
        if (freezes.size >= 5) return "Max 5 freeze frames."
        freezes.add(EditFreeze(t, freezeDur))
        return null
    }

    val isEdited: Boolean
        get() = durationSec > 0f && (
            parts.size > 1 ||
                parts.any { it.rate != 1f || it.deleted } ||
                trimStart > 0.05f ||
                trimEnd < durationSec - 0.05f ||
                layers.isNotEmpty() ||
                freezes.isNotEmpty() ||
                reverse ||
                transition != "None" ||
                !adjust.isDefault ||
                chroma.enabled
            )

    /** Playhead par part ko do tukdo me todta hai. Error message ya null. */
    fun split(): String? {
        val t = playhead
        val m = ReelEditMath.MIN_PART_SEC
        val i = parts.indexOfFirst { t > it.a + m && t < it.b - m }
        if (i < 0) return "Playhead ko kisi part ke beech me rakho (kinare par nahi)."
        val p = parts[i]
        parts[i] = p.copy(b = t)
        parts.add(i + 1, p.copy(a = t))
        selectedPart = i + 1
        return null
    }

    fun toggleDelete(): String? {
        val i = selectedPart
        val p = parts.getOrNull(i) ?: return null
        if (!p.deleted && parts.count { !it.deleted } < 2) return "Kam se kam ek part rakhna hoga."
        parts[i] = p.copy(deleted = !p.deleted)
        return null
    }

    fun setRate(rate: Float) {
        val p = parts.getOrNull(selectedPart) ?: return
        parts[selectedPart] = p.copy(rate = rate)
    }

    fun setAllRates(rate: Float) {
        for (i in parts.indices) parts[i] = parts[i].copy(rate = rate)
    }

    fun addTextLayer(): EditLayer {
        val text = "Your text"
        val l = EditLayer(
            id = nextId++,
            kind = LayerKind.TEXT,
            text = text,
            size = LayerRenderer.defaultTextSize(text, "Bold"),
            start = 0f,
            end = maxOf(outputLength(), 1f),
            y = 0.35f
        )
        layers.add(l)
        selectedLayer = layers.lastIndex
        return l
    }

    fun addImageLayer(bmp: Bitmap) {
        val key = runCatching { GreenKey.process(bmp) }.getOrNull()
        layers.add(
            EditLayer(
                id = nextId++,
                kind = LayerKind.IMAGE,
                bitmap = bmp,
                keyed = key?.keyed,
                keyOn = key?.auto == true,
                keyAuto = key?.auto == true,
                size = 0.22f,
                x = 0.82f,
                y = 0.1f,
                start = 0f,
                end = maxOf(outputLength(), 1f),
                opacity = 0.85f
            )
        )
        selectedLayer = layers.lastIndex
    }

    fun updateLayer(i: Int, change: (EditLayer) -> EditLayer) {
        val l = layers.getOrNull(i) ?: return
        layers[i] = change(l)
    }
}

private val TEXT_COLORS = listOf(
    0xFFFFFFFF, 0xFFF5A524, 0xFFFF5C8A, 0xFF4ADE80, 0xFF60A5FA, 0xFF000000
).map { it.toInt() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelEditorPanel(
    state: ReelEditState,
    onSeek: (Float) -> Unit,
    onAddWatermark: () -> Unit,
    onTemplate: (EditTemplate) -> Unit,
    toast: (String) -> Unit
) {
    val dur = state.durationSec
    if (dur <= 0f) {
        Text(
            "Video record/pick karo, phir edit tools (trim, split, speed, text, watermark) khulenge.",
            color = Color.LightGray,
            style = MaterialTheme.typography.labelSmall
        )
        return
    }
    val outLen = state.outputLength()
    val selPart = state.parts.getOrNull(state.selectedPart)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "✂ Edit · reel ${"%.1f".format(outLen)}s / 60s",
            color = if (outLen > ReelEditMath.MAX_REEL_SEC + 0.5f) Color(0xFFFF6B6B) else Color.White,
            style = MaterialTheme.typography.labelLarge
        )

        // Playhead
        Text("Playhead ${"%.1f".format(state.playhead)}s", color = Color.White, style = MaterialTheme.typography.labelSmall)
        Slider(
            value = state.playhead.coerceIn(0f, dur),
            onValueChange = {
                state.scrubbing = true
                state.playhead = it
                onSeek(it)
            },
            onValueChangeFinished = { state.scrubbing = false },
            valueRange = 0f..dur
        )

        // Trim
        Text(
            "Trim ${"%.1f".format(state.trimStart)}s – ${"%.1f".format(state.trimEnd)}s",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall
        )
        RangeSlider(
            value = state.trimStart.coerceIn(0f, dur)..state.trimEnd.coerceIn(0f, dur),
            onValueChange = { r ->
                if (r.endInclusive - r.start >= 0.5f) {
                    state.trimStart = r.start
                    state.trimEnd = r.endInclusive
                }
            },
            valueRange = 0f..dur
        )

        // Parts timeline
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(8.dp))
        ) {
            state.parts.forEachIndexed { i, p ->
                val outside = p.b <= state.trimStart || p.a >= state.trimEnd
                Box(
                    modifier = Modifier
                        .weight(maxOf(p.b - p.a, 0.01f))
                        .fillMaxHeight()
                        .padding(horizontal = 1.dp)
                        .background(
                            when {
                                p.deleted -> Color(0xFF5A1F1F)
                                i == state.selectedPart -> FiltromAmber.copy(alpha = if (outside) 0.3f else 1f)
                                else -> Color(0xFF3A4366).copy(alpha = if (outside) 0.4f else 1f)
                            }
                        )
                        .clickable {
                            state.selectedPart = i
                            state.playhead = p.a
                            onSeek(p.a)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when {
                            p.deleted -> "✕"
                            p.rate != 1f -> "${p.rate}x"
                            else -> "${i + 1}"
                        },
                        color = if (i == state.selectedPart && !p.deleted) Color.Black else Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { state.split()?.let(toast) }) { Text("✂ Split") }
            OutlinedButton(onClick = { state.toggleDelete()?.let(toast) }) {
                Text(if (selPart?.deleted == true) "↩ Restore" else "🗑 Delete part")
            }
        }

        Text(
            "Part ${state.selectedPart + 1} speed",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            ReelEditMath.SPEEDS.forEach { r ->
                FilterChip(
                    selected = selPart?.rate == r,
                    onClick = { state.setRate(r) },
                    label = { Text("${r}x") }
                )
            }
        }

        // Freeze, reverse, transition
        Text("Freeze · Reverse · Transition", color = Color.White, style = MaterialTheme.typography.labelLarge)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            listOf(1f, 2f, 3f).forEach { d ->
                FilterChip(
                    selected = state.freezeDur == d,
                    onClick = { state.freezeDur = d },
                    label = { Text("${d.toInt()}s") }
                )
            }
            OutlinedButton(onClick = { state.addFreeze()?.let(toast) }) { Text("❄ Freeze here") }
        }
        if (state.freezes.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                state.freezes.forEachIndexed { i, f ->
                    FilterChip(
                        selected = true,
                        onClick = { state.freezes.removeAt(i) },
                        label = { Text("❄ ${"%.1f".format(f.t)}s · ${f.d.toInt()}s ✕") }
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("⏪ Reverse (poora reel)", color = Color.White, style = MaterialTheme.typography.labelLarge)
            Box(Modifier.width(8.dp))
            Switch(checked = state.reverse, onCheckedChange = { state.reverse = it })
        }
        if (state.reverse) {
            Text(
                "Reverse me export 2 baar chalta hai, thoda zyada time lagega.",
                color = Color.LightGray,
                style = MaterialTheme.typography.labelSmall
            )
        }
        Text("Transition (reel ke shuru aur end me)", color = Color.White, style = MaterialTheme.typography.labelSmall)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            TransitionMath.NAMES.forEach { n ->
                FilterChip(
                    selected = state.transition == n,
                    onClick = { state.transition = n },
                    label = { Text(n) }
                )
            }
        }

        // Templates
        Text("Templates (ek tap me filter + transition + adjust)", color = Color.White, style = MaterialTheme.typography.labelLarge)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            EditTemplates.ALL.forEach { t ->
                FilterChip(
                    selected = state.templateName == t.label,
                    onClick = { onTemplate(t) },
                    label = { Text(t.label) }
                )
            }
        }
        if (state.events.isNotEmpty()) {
            Text(
                "Is template ke ${state.events.size} effects (Shake, Glitch...) save hain, export me Effects batch (D3c) ke baad judenge.",
                color = Color.LightGray,
                style = MaterialTheme.typography.labelSmall
            )
        }

        // Adjust
        Text("Adjust", color = Color.White, style = MaterialTheme.typography.labelLarge)
        val ad = state.adjust
        LabeledSlider("Bright", ad.b, 0.4f..1.8f) { v -> state.adjust = state.adjust.copy(b = v) }
        LabeledSlider("Contrast", ad.c, 0.4f..1.8f) { v -> state.adjust = state.adjust.copy(c = v) }
        LabeledSlider("Saturate", ad.s, 0f..2.5f) { v -> state.adjust = state.adjust.copy(s = v) }
        LabeledSlider("Hue", ad.h, -180f..180f) { v -> state.adjust = state.adjust.copy(h = v) }
        LabeledSlider("Blur", ad.bl, 0f..8f) { v -> state.adjust = state.adjust.copy(bl = v) }
        LabeledSlider("Zoom", ad.z, 1f..3f) { v -> state.adjust = state.adjust.copy(z = v) }
        LabeledSlider("Pan X", ad.px, -1f..1f) { v -> state.adjust = state.adjust.copy(px = v) }
        LabeledSlider("Pan Y", ad.py, -1f..1f) { v -> state.adjust = state.adjust.copy(py = v) }
        LabeledSlider("Rotate", ad.rot, -180f..180f) { v -> state.adjust = state.adjust.copy(rot = v) }
        LabeledSlider("Opacity", ad.op, 0f..1f) { v -> state.adjust = state.adjust.copy(op = v) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mirror (flip)", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Box(Modifier.width(8.dp))
            Switch(checked = ad.mir, onCheckedChange = { v -> state.adjust = state.adjust.copy(mir = v) })
            Box(Modifier.width(12.dp))
            TextButton(onClick = { state.adjust = EditAdjust() }) { Text("Reset adjust") }
        }
        Text(
            "Adjust ka asar sirf export ke baad dikhega (preview me nahi).",
            color = Color.LightGray,
            style = MaterialTheme.typography.labelSmall
        )

        // Video green screen
        Text("Video green screen", color = Color.White, style = MaterialTheme.typography.labelLarge)
        val ck = state.chroma
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Remove screen", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Box(Modifier.width(8.dp))
            Switch(checked = ck.enabled, onCheckedChange = { v -> state.chroma = ck.copy(enabled = v) })
        }
        if (ck.enabled) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(selected = !ck.blue, onClick = { state.chroma = ck.copy(blue = false) }, label = { Text("Green") })
                FilterChip(selected = ck.blue, onClick = { state.chroma = ck.copy(blue = true) }, label = { Text("Blue") })
            }
            LabeledSlider("Strength", ck.similarity, 0.05f..0.5f) { v -> state.chroma = state.chroma.copy(similarity = v) }
            LabeledSlider("Soft edge", ck.smooth, 0.01f..0.3f) { v -> state.chroma = state.chroma.copy(smooth = v) }
            Text("Hata hua hissa is rang se bharega", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TEXT_COLORS.forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(
                                width = if (ck.bg == c) 3.dp else 1.dp,
                                color = if (ck.bg == c) FiltromAmber else Color.Gray,
                                shape = CircleShape
                            )
                            .clickable { state.chroma = state.chroma.copy(bg = c) }
                    )
                }
            }
        }

        // Layers
        Text("Layers (text / watermark)", color = Color.White, style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { state.addTextLayer() }) { Text("+ Text") }
            OutlinedButton(onClick = onAddWatermark) { Text("+ Watermark") }
        }
        if (state.layers.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                state.layers.forEachIndexed { i, l ->
                    FilterChip(
                        selected = i == state.selectedLayer,
                        onClick = { state.selectedLayer = i },
                        label = {
                            Text(if (l.kind == LayerKind.TEXT) "Aa ${l.text.take(10)}" else "🖼 Logo ${i + 1}")
                        }
                    )
                }
            }
        }

        val li = state.selectedLayer
        val layer = state.layers.getOrNull(li)
        if (layer != null) {
            if (layer.kind == LayerKind.TEXT) {
                OutlinedTextField(
                    value = layer.text,
                    onValueChange = { v -> state.updateLayer(li) { it.copy(text = v.take(60)) } },
                    label = { Text("Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    LayerRenderer.FONT_KEYS.forEach { f ->
                        FilterChip(
                            selected = layer.fontKey == f,
                            onClick = { state.updateLayer(li) { it.copy(fontKey = f) } },
                            label = { Text(f) }
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TEXT_COLORS.forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(
                                    width = if (layer.color == c) 3.dp else 1.dp,
                                    color = if (layer.color == c) FiltromAmber else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable { state.updateLayer(li) { it.copy(color = c) } }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Outline", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    Box(Modifier.width(8.dp))
                    Switch(
                        checked = layer.stroke,
                        onCheckedChange = { v -> state.updateLayer(li) { it.copy(stroke = v) } }
                    )
                }
            }

            if (layer.kind == LayerKind.IMAGE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Remove green screen${if (layer.keyAuto) " (detected)" else ""}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Box(Modifier.width(8.dp))
                    Switch(
                        checked = layer.keyOn,
                        onCheckedChange = { v ->
                            state.updateLayer(li) { l ->
                                val k = l.keyed ?: l.bitmap?.let { b -> runCatching { GreenKey.process(b).keyed }.getOrNull() }
                                l.copy(keyOn = v, keyed = k)
                            }
                        }
                    )
                }
            }

            val hi = maxOf(outLen, 0.5f)
            Text(
                "Dikhega ${"%.1f".format(layer.start)}s – ${"%.1f".format(layer.end)}s (reel time)",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
            RangeSlider(
                value = layer.start.coerceIn(0f, hi)..layer.end.coerceIn(0f, hi),
                onValueChange = { r -> state.updateLayer(li) { it.copy(start = r.start, end = r.endInclusive) } },
                valueRange = 0f..hi
            )
            LabeledSlider("X", layer.x, 0f..1f) { v -> state.updateLayer(li) { it.copy(x = v) } }
            LabeledSlider("Y", layer.y, 0f..1f) { v -> state.updateLayer(li) { it.copy(y = v) } }
            LabeledSlider("Size", layer.size, 0.1f..1f) { v -> state.updateLayer(li) { it.copy(size = v) } }
            LabeledSlider("Rotate", layer.rot, -180f..180f) { v -> state.updateLayer(li) { it.copy(rot = v) } }
            LabeledSlider("Opacity", layer.opacity, 0.1f..1f) { v -> state.updateLayer(li) { it.copy(opacity = v) } }
            TextButton(onClick = {
                state.layers.removeAt(li)
                state.selectedLayer = -1
            }) { Text("🗑 Layer hatao") }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(56.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
    }
}
