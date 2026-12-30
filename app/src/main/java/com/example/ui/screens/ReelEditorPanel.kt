package com.example.ui.screens

import com.example.util.L
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.video.Ease
import com.example.data.video.GreenKey
import com.example.data.video.Keyframes
import com.example.data.video.LKey
import com.example.data.video.LayerAnim
import com.example.data.video.CssFilter
import com.example.data.video.VKey
import com.example.data.video.toSourceTime
import kotlin.math.abs
import com.example.data.video.EditLayer
import com.example.data.video.EditPart
import com.example.data.video.LayerKind
import com.example.data.video.LayerRenderer
import com.example.data.video.ReelEditMath
import com.example.data.video.Segment
import com.example.data.video.TimelineFx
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
    /** D3c: time-span par filter (f) / effect (x) / transition (t). at/dur = output (reel) time. */
    val events = mutableStateListOf<EditEvent>()
    var evKind by mutableStateOf(TimelineFx.KIND_FILTER)
    var evName by mutableStateOf(TimelineFx.FILTERS.first())
    var evDur by mutableFloatStateOf(1.5f)
    var selEvent by mutableIntStateOf(-1)
    var templateName by mutableStateOf("")
    // D3b: keyframes (time = output/reel time)
    val vkf = mutableStateListOf<VKey>()
    var selVKey by mutableIntStateOf(0)
    var selLKey by mutableIntStateOf(0)
    var moveVideo by mutableStateOf(false)
    var nextId = 1L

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
        selEvent = -1
        templateName = ""
        vkf.clear()
        selVKey = 0
        selLKey = 0
        moveVideo = false
    }

    /** Playhead (source time) ko reel time me. Deleted/trim se bahar ho to null. */
    fun currentOutTime(): Float? =
        ReelEditMath.toOutputTime(parts.toList(), trimStart, trimEnd, playhead, freezes.toList())

    // ---- video keyframes ----
    fun vSel(): Int = if (vkf.isEmpty()) -1 else selVKey.coerceIn(0, vkf.lastIndex)

    private fun putVKey(k: VKey) {
        val list = Keyframes.setV(vkf.toList(), k)
        vkf.clear()
        vkf.addAll(list)
        selVKey = list.indexOfFirst { abs(it.t - k.t) < 0.05f }.coerceAtLeast(0)
    }

    fun addVKey(): String? {
        val t = currentOutTime() ?: return com.example.util.L("Keep the playhead inside a part you are keeping.", "Playhead kisi rakhe hue part ke andar rakho.")
        val cur = Keyframes.interpV(vkf.toList(), t, adjust)
        putVKey(VKey(t, cur.z, cur.px, cur.py, cur.rot, cur.op))
        return null
    }

    fun updateVKey(i: Int, change: (VKey) -> VKey) {
        val k = vkf.getOrNull(i) ?: return
        vkf[i] = change(k)
    }

    /** Slider se: key chuni hui ho to key badalti hai, warna adjust. */
    fun setGeo(z: Float? = null, px: Float? = null, py: Float? = null, rot: Float? = null, op: Float? = null) {
        val i = vSel()
        if (i >= 0) {
            val k = vkf[i]
            vkf[i] = k.copy(z = z ?: k.z, px = px ?: k.px, py = py ?: k.py, rot = rot ?: k.rot, op = op ?: k.op)
        } else {
            val a = adjust
            adjust = a.copy(z = z ?: a.z, px = px ?: a.px, py = py ?: a.py, rot = rot ?: a.rot, op = op ?: a.op)
        }
    }

    /** Preview par video drag/pinch/rotate. dx, dy = frame ka fraction. */
    fun gestureVideo(dx: Float, dy: Float, zoom: Float, rotDeg: Float) {
        val t = currentOutTime()
        val cur = if (vkf.isEmpty() || t == null) adjust else Keyframes.interpV(vkf.toList(), t, adjust)
        val z = (cur.z * zoom).coerceIn(1f, 3f)
        val px = (cur.px + dx * 2f).coerceIn(-1f, 1f)
        val py = (cur.py + dy * 2f).coerceIn(-1f, 1f)
        val r = (cur.rot + rotDeg).coerceIn(-180f, 180f)
        if (vkf.isEmpty()) {
            adjust = adjust.copy(z = z, px = px, py = py, rot = r)
        } else if (t != null) {
            putVKey(VKey(t, z, px, py, r, cur.op))
        }
    }

    // ---- layer keyframes ----
    fun lSel(l: EditLayer): Int = if (l.kf.isEmpty()) -1 else selLKey.coerceIn(0, l.kf.lastIndex)

    private fun putLKey(i: Int, k: LKey) {
        val l = layers.getOrNull(i) ?: return
        val list = Keyframes.setL(l.kf, k)
        layers[i] = l.copy(kf = list)
        selLKey = list.indexOfFirst { abs(it.t - k.t) < 0.05f }.coerceAtLeast(0)
    }

    fun addLKey(i: Int): String? {
        val l = layers.getOrNull(i) ?: return null
        val t = currentOutTime() ?: return com.example.util.L("Keep the playhead inside a part you are keeping.", "Playhead kisi rakhe hue part ke andar rakho.")
        putLKey(i, Keyframes.interpL(l.kf, t, l))
        return null
    }

    fun setLayerGeo(i: Int, x: Float? = null, y: Float? = null, s: Float? = null, r: Float? = null, op: Float? = null) {
        val l = layers.getOrNull(i) ?: return
        val si = lSel(l)
        if (si >= 0) {
            val k = l.kf[si]
            val nk = k.copy(x = x ?: k.x, y = y ?: k.y, s = s ?: k.s, r = r ?: k.r, op = op ?: k.op)
            layers[i] = l.copy(kf = l.kf.toMutableList().also { it[si] = nk })
        } else {
            layers[i] = l.copy(
                x = x ?: l.x, y = y ?: l.y, size = s ?: l.size, rot = r ?: l.rot, opacity = op ?: l.opacity
            )
        }
    }

    /** Preview par layer drag/pinch/rotate. Keyframes hon to playhead par key ban/badal jati hai (web ovTouch). */
    fun gestureLayer(dx: Float, dy: Float, zoom: Float, rotDeg: Float) {
        val i = selectedLayer
        val l = layers.getOrNull(i) ?: return
        if (l.kf.isEmpty()) {
            layers[i] = l.copy(
                x = (l.x + dx).coerceIn(0f, 1f), y = (l.y + dy).coerceIn(0f, 1f),
                size = (l.size * zoom).coerceIn(0.05f, 1.5f), rot = l.rot + rotDeg
            )
            return
        }
        val t = currentOutTime() ?: return
        val c = Keyframes.interpL(l.kf, t, l)
        putLKey(
            i,
            LKey(
                t, (c.x + dx).coerceIn(0f, 1f), (c.y + dy).coerceIn(0f, 1f),
                (c.s * zoom).coerceIn(0.05f, 1.5f), c.r + rotDeg, c.op
            )
        )
    }

    // ---- D3c: effects timeline ----
    fun chooseEvKind(k: String) {
        evKind = k
        evName = TimelineFx.namesFor(k).first()
        selEvent = -1
    }

    fun addEvent(): String? {
        val len = outputLength()
        if (len <= 0f) return L("Choose a video first.", "Pehle video chuno.")
        val t = currentOutTime() ?: return com.example.util.L("Keep the playhead inside a part you are keeping.", "Playhead kisi rakhe hue part ke andar rakho.")
        val d = if (evKind == TimelineFx.KIND_TRANS) 0.8f else evDur
        events.add(EditEvent(evKind, evName, minOf(t, maxOf(0f, len - 0.1f)), d))
        selEvent = events.lastIndex
        return null
    }

    /** Har kept part ke shuru par chuna hua filter/effect/transition (web eas). */
    fun addEventAtEverySplit(): String? {
        val kept = keptParts()
        if (kept.size < 2) return L("Split the video first (), then try this.", "Pehle video ko split karo (), phir ye try karo.")
        var n = 0
        for ((idx, p) in kept.withIndex()) {
            if (evKind == TimelineFx.KIND_TRANS && idx == 0) continue
            val at = ReelEditMath.toOutputTime(parts.toList(), trimStart, trimEnd, p.a, freezes.toList()) ?: continue
            val partLen = (p.b - p.a) / p.rate
            val d = if (evKind == TimelineFx.KIND_TRANS) 0.8f else minOf(evDur, partLen)
            events.add(EditEvent(evKind, evName, at, d))
            n++
        }
        return if (n == 0) L("No room found.", "Koi jagah nahi mili.") else null
    }

    fun shiftEvents(dt: Float) {
        val len = outputLength()
        for (i in events.indices) {
            val e = events[i]
            events[i] = e.copy(at = (e.at + dt).coerceIn(0f, maxOf(0f, len - 0.2f)))
        }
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
        if (!ok) return L("Put the playhead inside a kept part to freeze.", "Freeze ke liye playhead kisi rakhe hue part ke andar rakho.")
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
                chroma.enabled ||
                events.isNotEmpty() ||
                vkf.isNotEmpty()
            )

    /** Playhead par part ko do tukdo me todta hai. Error message ya null. */
    fun split(): String? {
        val t = playhead
        val m = ReelEditMath.MIN_PART_SEC
        val i = parts.indexOfFirst { t > it.a + m && t < it.b - m }
        if (i < 0) return L("Put the playhead inside a part (not on its edge).", "Playhead ko kisi part ke beech me rakho (kinare par nahi).")
        val p = parts[i]
        parts[i] = p.copy(b = t)
        parts.add(i + 1, p.copy(a = t))
        selectedPart = i + 1
        return null
    }

    fun toggleDelete(): String? {
        val i = selectedPart
        val p = parts.getOrNull(i) ?: return null
        if (!p.deleted && parts.count { !it.deleted } < 2) return L("You must keep at least one part.", "Kam se kam ek part rakhna hoga.")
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
    onTogglePlay: () -> Unit,
    toast: (String) -> Unit
) {
    val dur = state.durationSec
    if (dur <= 0f) {
        Text(
            L("Record or pick a video to unlock editing tools (trim, split, speed, text, watermark).", "Video record/pick karo, phir edit tools (trim, split, speed, text, watermark) khulenge."),
            color = Color.LightGray,
            style = MaterialTheme.typography.labelSmall
        )
        return
    }
    val outLen = state.outputLength()
    val selPart = state.parts.getOrNull(state.selectedPart)

    var tab by remember { mutableStateOf("Cut") }
    // preview par layer chuni ya nayi layer judi to Layers tab kholo
    LaunchedEffect(state.selectedLayer) { if (state.selectedLayer >= 0) tab = "Layers" }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Edit · reel ${"%.1f".format(outLen)}s / 60s",
            color = if (outLen > ReelEditMath.MAX_REEL_SEC + 0.5f) Color(0xFFFF6B6B) else Color.White,
            style = MaterialTheme.typography.labelLarge
        )

        // Tools ek-ek tab me (playhead aur timeline har tab me dikhte hain)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            listOf(
                "Cut" to "Cut", "Effects" to "Effects", "Adjust" to "Color · Motion",
                "Screen" to "Green screen", "Layers" to "Layers"
            ).forEach { (key, label) ->
                FilterChip(selected = tab == key, onClick = { tab = key }, label = { Text(label) })
            }
        }

        // Playhead
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Playhead ${"%.1f".format(state.playhead)}s", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Box(Modifier.width(12.dp))
            OutlinedButton(onClick = onTogglePlay) { Text("⏯ Play/Pause") }
        }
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

        if (tab == "Cut") {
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
        }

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

        if (tab == "Cut") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { state.split()?.let(toast) }) { Text("Split") }
                OutlinedButton(onClick = { state.toggleDelete()?.let(toast) }) {
                    Text(if (selPart?.deleted == true) "↩ Restore" else "Delete part")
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
            Text("Freeze · Reverse", color = Color.White, style = MaterialTheme.typography.labelLarge)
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
                OutlinedButton(onClick = { state.addFreeze()?.let(toast) }) { Text("Freeze here") }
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
                            label = { Text("${"%.1f".format(f.t)}s · ${f.d.toInt()}s ✕") }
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
                    L("Reverse exports twice, so it takes a bit longer.", "Reverse me export 2 baar chalta hai, thoda zyada time lagega."),
                    color = Color.LightGray,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        if (tab == "Effects") {
            Text(L("Transition (at the start and end of the reel)", "Transition (reel ke shuru aur end me)"), color = Color.White, style = MaterialTheme.typography.labelSmall)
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
            // D3c: Effects timeline
            Text("Effects timeline (kisi time-span par filter / effect / transition)", color = Color.White, style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                listOf(
                    TimelineFx.KIND_FILTER to "Filter",
                    TimelineFx.KIND_EFFECT to "Effect",
                    TimelineFx.KIND_TRANS to "Transition"
                ).forEach { (k, label) ->
                    FilterChip(selected = state.evKind == k, onClick = { state.chooseEvKind(k) }, label = { Text(label) })
                }
            }
            val selEv = state.events.getOrNull(state.selEvent)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                TimelineFx.namesFor(state.evKind).forEach { n ->
                    FilterChip(
                        selected = (if (selEv != null && selEv.kind == state.evKind) selEv.name else state.evName) == n,
                        onClick = {
                            state.evName = n
                            // koi span chuna ho aur usi kind ka ho to uska naam badal do (web jaisa)
                            val si = state.selEvent
                            val cur = state.events.getOrNull(si)
                            if (cur != null && cur.kind == state.evKind) state.events[si] = cur.copy(name = n)
                        },
                        label = { Text(n) }
                    )
                }
            }
            if (state.evKind != TimelineFx.KIND_TRANS) {
                LabeledSlider("Length", state.evDur, 0.3f..5f) { v -> state.evDur = v }
            } else {
                Text(L("A transition lasts 0.8s.", "Transition 0.8s ka hota hai."), color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                OutlinedButton(onClick = { state.addEvent()?.let(toast) }) { Text("+ Playhead par") }
                OutlinedButton(onClick = { state.addEventAtEverySplit()?.let(toast) }) { Text("+ Har split par") }
            }
            if (state.events.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    state.events.forEachIndexed { i, e ->
                        FilterChip(
                            selected = i == state.selEvent,
                            onClick = {
                                state.selEvent = if (i == state.selEvent) -1 else i
                                if (state.selEvent >= 0) {
                                    state.evKind = e.kind
                                    state.evName = e.name
                                    ReelEditMath.toSourceTime(state.segments(), e.at)?.let { src ->
                                        state.playhead = src
                                        onSeek(src)
                                    }
                                }
                            },
                            label = { Text("${TimelineFx.kindIcon(e.kind)} ${e.name} ${"%.1f".format(e.at)}s") }
                        )
                    }
                }
                if (selEv != null) {
                    val hi = maxOf(outLen, 0.5f)
                    LabeledSlider("Start", selEv.at, 0f..hi) { v ->
                        state.events.getOrNull(state.selEvent)?.let { state.events[state.selEvent] = it.copy(at = v) }
                    }
                    LabeledSlider("Length", selEv.dur, 0.2f..maxOf(5f, hi)) { v ->
                        state.events.getOrNull(state.selEvent)?.let { state.events[state.selEvent] = it.copy(dur = v) }
                    }
                    TextButton(onClick = {
                        state.events.removeAt(state.selEvent)
                        state.selEvent = -1
                    }) { Text(L("Remove this span", "Ye span hatao")) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    OutlinedButton(onClick = { state.shiftEvents(-0.5f) }) { Text("◀ -0.5s") }
                    OutlinedButton(onClick = { state.shiftEvents(0.5f) }) { Text("+0.5s ▶") }
                    OutlinedButton(onClick = { state.events.clear(); state.selEvent = -1 }) { Text(L("✕ Remove all", "✕ Sab hatao")) }
                }
            }
            Text(
                L("The effects timeline shows only after export (not in preview).", "Effects timeline ka asar sirf export ke baad dikhega (preview me nahi)."),
                color = Color.LightGray,
                style = MaterialTheme.typography.labelSmall
            )
        }

        if (tab == "Adjust") {
            // Adjust
            Text("Adjust", color = Color.White, style = MaterialTheme.typography.labelLarge)
            val ad = state.adjust
            LabeledSlider("Bright", ad.b, 0.4f..1.8f) { v -> state.adjust = state.adjust.copy(b = v) }
            LabeledSlider("Contrast", ad.c, 0.4f..1.8f) { v -> state.adjust = state.adjust.copy(c = v) }
            LabeledSlider("Saturate", ad.s, 0f..2.5f) { v -> state.adjust = state.adjust.copy(s = v) }
            LabeledSlider("Hue", ad.h, -180f..180f) { v -> state.adjust = state.adjust.copy(h = v) }
            LabeledSlider("Blur", ad.bl, 0f..8f) { v -> state.adjust = state.adjust.copy(bl = v) }
            val vk = state.vkf.getOrNull(state.vSel())
            if (vk != null) {
                Text(
                    L("Zoom / Pan / Rotate / Opacity now edit keyframe ◆ ", "Zoom / Pan / Rotate / Opacity ab keyframe ◆ ") + "%.1f".format(vk.t) + L("s.", "s ko badal rahe hain."),
                    color = FiltromAmber,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            LabeledSlider("Zoom", vk?.z ?: ad.z, 1f..3f) { v -> state.setGeo(z = v) }
            LabeledSlider("Pan X", vk?.px ?: ad.px, -1f..1f) { v -> state.setGeo(px = v) }
            LabeledSlider("Pan Y", vk?.py ?: ad.py, -1f..1f) { v -> state.setGeo(py = v) }
            LabeledSlider("Rotate", vk?.rot ?: ad.rot, -180f..180f) { v -> state.setGeo(rot = v) }
            LabeledSlider("Opacity", vk?.op ?: ad.op, 0f..1f) { v -> state.setGeo(op = v) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mirror (flip)", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Box(Modifier.width(8.dp))
                Switch(checked = ad.mir, onCheckedChange = { v -> state.adjust = state.adjust.copy(mir = v) })
                Box(Modifier.width(12.dp))
                TextButton(onClick = { state.adjust = EditAdjust() }) { Text("Reset adjust") }
            }
            Text(
                L("Adjustments show only after export (not in preview).", "Adjust ka asar sirf export ke baad dikhega (preview me nahi)."),
                color = Color.LightGray,
                style = MaterialTheme.typography.labelSmall
            )

            // Video keyframes
            Text("Video keyframes (zoom / pan / rotate / opacity)", color = Color.White, style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                OutlinedButton(onClick = { state.addVKey()?.let(toast) }) { Text("◆ Add at playhead") }
                if (state.vkf.isNotEmpty()) {
                    OutlinedButton(onClick = { state.vkf.clear() }) { Text("✕ Clear") }
                }
                FilterChip(
                    selected = state.moveVideo,
                    onClick = { state.moveVideo = !state.moveVideo; if (state.moveVideo) state.selectedLayer = -1 },
                    label = { Text("Video drag/pinch") }
                )
            }
            if (state.vkf.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    state.vkf.forEachIndexed { i, k ->
                        FilterChip(
                            selected = i == state.vSel(),
                            onClick = {
                                state.selVKey = i
                                ReelEditMath.toSourceTime(state.segments(), k.t)?.let { src ->
                                    state.playhead = src
                                    onSeek(src)
                                }
                            },
                            label = { Text("◆ ${"%.1f".format(k.t)}s") }
                        )
                    }
                }
                val si = state.vSel()
                val sk = state.vkf.getOrNull(si)
                if (sk != null) {
                    Text(L("Easing after this key", "Is key ke baad ka easing"), color = Color.White, style = MaterialTheme.typography.labelSmall)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        Ease.NAMES.forEach { e ->
                            FilterChip(
                                selected = sk.ease == e,
                                onClick = { state.updateVKey(si) { it.copy(ease = e) } },
                                label = { Text(e) }
                            )
                        }
                    }
                    TextButton(onClick = { state.vkf.removeAt(si) }) { Text(L("Remove this keyframe", "Ye keyframe hatao")) }
                }
            }
            Text(
                L("In preview, video zoom/pan is shown only by the amber guide frame; the real effect appears in the export.", "Preview me video ka zoom/pan sirf amber guide-frame se dikhta hai; asli asar export me aata hai."),
                color = Color.LightGray,
                style = MaterialTheme.typography.labelSmall
            )
        }

        if (tab == "Screen") {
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
                Text(L("Fill the removed area with this color", "Hata hua hissa is rang se bharega"), color = Color.White, style = MaterialTheme.typography.labelSmall)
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
        }

        if (tab == "Layers") {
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
                            onClick = {
                                state.selectedLayer = if (i == state.selectedLayer) -1 else i
                                if (state.selectedLayer >= 0) state.moveVideo = false
                            },
                            label = {
                                Text(if (l.kind == LayerKind.TEXT) "Aa ${l.text.take(10)}" else "Logo ${i + 1}")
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
                // ---- D3b: animation, blend, mask, filter, keyframes ----
                Text("Animation · In", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    LayerAnim.AIN.forEach { n ->
                        FilterChip(
                            selected = layer.animIn == n,
                            onClick = { state.updateLayer(li) { it.copy(animIn = n) } },
                            label = { Text(n) }
                        )
                    }
                }
                Text("Out", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    LayerAnim.AIN.forEach { n ->
                        FilterChip(
                            selected = layer.animOut == n,
                            onClick = { state.updateLayer(li) { it.copy(animOut = n) } },
                            label = { Text(n) }
                        )
                    }
                }
                LabeledSlider("In/Out len", layer.animDur, 0.2f..1.5f) { v -> state.updateLayer(li) { it.copy(animDur = v) } }
                Text("Loop", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    LayerAnim.LOOPS.forEach { n ->
                        FilterChip(
                            selected = layer.loop == n,
                            onClick = { state.updateLayer(li) { it.copy(loop = n) } },
                            label = { Text(n) }
                        )
                    }
                }
                Text(L("Blend (shows only in export)", "Blend (sirf export me dikhta hai)"), color = Color.White, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    LayerAnim.BLEND.forEach { n ->
                        FilterChip(
                            selected = layer.blend == n,
                            onClick = { state.updateLayer(li) { it.copy(blend = n) } },
                            label = { Text(n) }
                        )
                    }
                }
                Text("Mask", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    LayerAnim.MASKS.forEach { n ->
                        FilterChip(
                            selected = layer.mask == n,
                            onClick = { state.updateLayer(li) { it.copy(mask = n) } },
                            label = { Text(n) }
                        )
                    }
                }
                Text("Layer filter", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    CssFilter.NAMES.forEach { n ->
                        FilterChip(
                            selected = layer.filter == n,
                            onClick = { state.updateLayer(li) { it.copy(filter = n) } },
                            label = { Text(n) }
                        )
                    }
                }
                Text("Layer keyframes (position / size / rotate / opacity)", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    OutlinedButton(onClick = { state.addLKey(li)?.let(toast) }) { Text("◆ Add at playhead") }
                    if (layer.kf.isNotEmpty()) {
                        OutlinedButton(onClick = { state.updateLayer(li) { it.copy(kf = emptyList()) } }) { Text("✕ Clear") }
                    }
                }
                if (layer.kf.isNotEmpty()) {
                    val lsi = state.lSel(layer)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        layer.kf.forEachIndexed { i, k ->
                            FilterChip(
                                selected = i == lsi,
                                onClick = {
                                    state.selLKey = i
                                    ReelEditMath.toSourceTime(state.segments(), k.t)?.let { src ->
                                        state.playhead = src
                                        onSeek(src)
                                    }
                                },
                                label = { Text("◆ ${"%.1f".format(k.t)}s") }
                            )
                        }
                    }
                    val lk = layer.kf.getOrNull(lsi)
                    if (lk != null) {
                        Text(
                            L("X/Y/Size/Rotate/Opacity sliders and preview drag now edit key ◆ ", "X/Y/Size/Rotate/Opacity sliders aur preview drag ab key ◆ ") + "%.1f".format(lk.t) + L("s.", "s ko badal rahe hain."),
                            color = FiltromAmber,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            Ease.NAMES.forEach { e ->
                                FilterChip(
                                    selected = lk.ease == e,
                                    onClick = {
                                        state.updateLayer(li) { l ->
                                            l.copy(kf = l.kf.toMutableList().also { it[lsi] = lk.copy(ease = e) })
                                        }
                                    },
                                    label = { Text(e) }
                                )
                            }
                        }
                        TextButton(onClick = {
                            state.updateLayer(li) { l -> l.copy(kf = l.kf.toMutableList().also { it.removeAt(lsi) }) }
                        }) { Text(L("Remove this keyframe", "Ye keyframe hatao")) }
                    }
                }
                val lg = layer.kf.getOrNull(state.lSel(layer))
                LabeledSlider("X", lg?.x ?: layer.x, 0f..1f) { v -> state.setLayerGeo(li, x = v) }
                LabeledSlider("Y", lg?.y ?: layer.y, 0f..1f) { v -> state.setLayerGeo(li, y = v) }
                LabeledSlider("Size", lg?.s ?: layer.size, 0.1f..1f) { v -> state.setLayerGeo(li, s = v) }
                LabeledSlider("Rotate", lg?.r ?: layer.rot, -180f..180f) { v -> state.setLayerGeo(li, r = v) }
                LabeledSlider("Opacity", lg?.op ?: layer.opacity, 0.1f..1f) { v -> state.setLayerGeo(li, op = v) }
                TextButton(onClick = {
                    state.layers.removeAt(li)
                    state.selectedLayer = -1
                }) { Text(L("Remove layer", "Layer hatao")) }
            }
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
