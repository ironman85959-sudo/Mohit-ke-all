package com.example.ui.screens

import android.graphics.Bitmap
import com.example.data.video.ChromaSettings
import com.example.data.video.EditAdjust
import com.example.data.video.EditEvent
import com.example.data.video.EditFreeze
import com.example.data.video.EditLayer
import com.example.data.video.EditPart
import com.example.data.video.GreenKey
import com.example.data.video.LKey
import com.example.data.video.LayerKind
import com.example.data.video.VKey
import org.json.JSONArray
import org.json.JSONObject

/** Studio ke edit state ke bahar ki cheezein jo draft me bhi save hoti hain. */
data class StudioExtras(
    val soundOffset: Float = 0f,
    val keepAudio: Boolean = true,
    val thumbSec: Float = 0f,
    /** Hath ki drawing, preview size ke hisaab se 0..1 normalized. */
    val strokes: List<List<Pair<Float, Float>>> = emptyList()
)

/** ReelEditState <-> JSON. Layer ki image alag PNG file me jaati hai (ReelDraftStore). */
object ReelEditSerializer {

    private fun f(o: JSONObject, k: String, d: Float) = o.optDouble(k, d.toDouble()).toFloat()

    fun toJson(s: ReelEditState, ex: StudioExtras): String {
        val o = JSONObject()
        o.put("v", 1)
        o.put("dur", s.durationSec.toDouble())
        o.put("trimStart", s.trimStart.toDouble())
        o.put("trimEnd", s.trimEnd.toDouble())
        o.put("parts", JSONArray().also { a ->
            s.parts.forEach {
                a.put(JSONObject().put("a", it.a.toDouble()).put("b", it.b.toDouble())
                    .put("r", it.rate.toDouble()).put("d", it.deleted))
            }
        })
        o.put("freezes", JSONArray().also { a ->
            s.freezes.forEach { a.put(JSONObject().put("t", it.t.toDouble()).put("d", it.d.toDouble())) }
        })
        o.put("freezeDur", s.freezeDur.toDouble())
        o.put("reverse", s.reverse)
        o.put("transition", s.transition)
        val ad = s.adjust
        o.put("adjust", JSONObject()
            .put("b", ad.b.toDouble()).put("c", ad.c.toDouble()).put("s", ad.s.toDouble())
            .put("h", ad.h.toDouble()).put("bl", ad.bl.toDouble()).put("z", ad.z.toDouble())
            .put("px", ad.px.toDouble()).put("py", ad.py.toDouble()).put("rot", ad.rot.toDouble())
            .put("op", ad.op.toDouble()).put("mir", ad.mir))
        val ck = s.chroma
        o.put("chroma", JSONObject()
            .put("on", ck.enabled).put("blue", ck.blue)
            .put("sim", ck.similarity.toDouble()).put("smooth", ck.smooth.toDouble()).put("bg", ck.bg))
        o.put("events", JSONArray().also { a ->
            s.events.forEach {
                a.put(JSONObject().put("k", it.kind).put("n", it.name)
                    .put("a", it.at.toDouble()).put("d", it.dur.toDouble()))
            }
        })
        o.put("template", s.templateName)
        o.put("vkf", JSONArray().also { a ->
            s.vkf.forEach {
                a.put(JSONObject().put("t", it.t.toDouble()).put("z", it.z.toDouble())
                    .put("px", it.px.toDouble()).put("py", it.py.toDouble())
                    .put("rot", it.rot.toDouble()).put("op", it.op.toDouble()).put("e", it.ease))
            }
        })
        o.put("layers", JSONArray().also { a ->
            s.layers.forEach { l ->
                a.put(JSONObject()
                    .put("id", l.id).put("kind", l.kind.name).put("text", l.text)
                    .put("font", l.fontKey).put("color", l.color).put("stroke", l.stroke)
                    .put("keyOn", l.keyOn).put("keyAuto", l.keyAuto)
                    .put("start", l.start.toDouble()).put("end", l.end.toDouble())
                    .put("x", l.x.toDouble()).put("y", l.y.toDouble())
                    .put("size", l.size.toDouble()).put("rot", l.rot.toDouble())
                    .put("op", l.opacity.toDouble())
                    .put("ain", l.animIn).put("aout", l.animOut).put("loop", l.loop)
                    .put("adur", l.animDur.toDouble())
                    .put("blend", l.blend).put("mask", l.mask).put("filter", l.filter)
                    .put("hasImg", l.bitmap != null)
                    .put("kf", JSONArray().also { ka ->
                        l.kf.forEach {
                            ka.put(JSONObject().put("t", it.t.toDouble()).put("x", it.x.toDouble())
                                .put("y", it.y.toDouble()).put("s", it.s.toDouble())
                                .put("r", it.r.toDouble()).put("op", it.op.toDouble()).put("e", it.ease))
                        }
                    }))
            }
        })
        o.put("soundOffset", ex.soundOffset.toDouble())
        o.put("keepAudio", ex.keepAudio)
        o.put("thumbSec", ex.thumbSec.toDouble())
        o.put("strokes", JSONArray().also { a ->
            ex.strokes.forEach { st ->
                val pts = JSONArray()
                st.forEach { pts.put(JSONArray().put(it.first.toDouble()).put(it.second.toDouble())) }
                a.put(pts)
            }
        })
        return o.toString()
    }

    /** Image wale layers ke bitmaps (layer id -> bitmap), draft ke saath PNG me jaate hain. */
    fun layerBitmaps(s: ReelEditState): Map<Long, Bitmap> =
        s.layers.filter { it.kind == LayerKind.IMAGE && it.bitmap != null }.associate { it.id to it.bitmap!! }

    /**
     * Saved state wapas bharo. s.reset(duration) pehle ho chuka hona chahiye.
     * loadBitmap(layerId) layer ki image file padhta hai. Kharab JSON par null.
     */
    fun restore(s: ReelEditState, json: String, loadBitmap: (Long) -> Bitmap?): StudioExtras? {
        return try {
            val o = JSONObject(json)
            val dur = s.durationSec
            s.trimStart = f(o, "trimStart", 0f).coerceIn(0f, dur)
            s.trimEnd = f(o, "trimEnd", dur).coerceIn(s.trimStart, dur)
            s.parts.clear()
            val pa = o.optJSONArray("parts")
            if (pa != null) {
                for (i in 0 until pa.length()) {
                    val p = pa.getJSONObject(i)
                    s.parts.add(EditPart(f(p, "a", 0f), f(p, "b", dur), f(p, "r", 1f), p.optBoolean("d")))
                }
            }
            if (s.parts.isEmpty() && dur > 0f) s.parts.add(EditPart(0f, dur))
            s.selectedPart = 0
            s.freezes.clear()
            o.optJSONArray("freezes")?.let { a ->
                for (i in 0 until a.length()) {
                    val q = a.getJSONObject(i)
                    s.freezes.add(EditFreeze(f(q, "t", 0f), f(q, "d", 2f)))
                }
            }
            s.freezeDur = f(o, "freezeDur", 2f)
            s.reverse = o.optBoolean("reverse")
            s.transition = o.optString("transition", "None")
            o.optJSONObject("adjust")?.let { a ->
                s.adjust = EditAdjust(
                    b = f(a, "b", 1f), c = f(a, "c", 1f), s = f(a, "s", 1f), h = f(a, "h", 0f),
                    bl = f(a, "bl", 0f), z = f(a, "z", 1f), px = f(a, "px", 0f), py = f(a, "py", 0f),
                    rot = f(a, "rot", 0f), op = f(a, "op", 1f), mir = a.optBoolean("mir")
                )
            }
            o.optJSONObject("chroma")?.let { c ->
                s.chroma = ChromaSettings(
                    enabled = c.optBoolean("on"), blue = c.optBoolean("blue"),
                    similarity = f(c, "sim", 0.25f), smooth = f(c, "smooth", 0.1f),
                    bg = c.optInt("bg", android.graphics.Color.BLACK)
                )
            }
            s.events.clear()
            o.optJSONArray("events")?.let { a ->
                for (i in 0 until a.length()) {
                    val e = a.getJSONObject(i)
                    s.events.add(EditEvent(e.optString("k", "x"), e.optString("n"), f(e, "a", 0f), f(e, "d", 1f)))
                }
            }
            s.selEvent = -1
            s.templateName = o.optString("template")
            s.vkf.clear()
            o.optJSONArray("vkf")?.let { a ->
                for (i in 0 until a.length()) {
                    val k = a.getJSONObject(i)
                    s.vkf.add(
                        VKey(
                            f(k, "t", 0f), f(k, "z", 1f), f(k, "px", 0f), f(k, "py", 0f),
                            f(k, "rot", 0f), f(k, "op", 1f), k.optString("e", "Smooth")
                        )
                    )
                }
            }
            s.selVKey = 0
            s.selLKey = 0
            s.moveVideo = false
            s.layers.clear()
            var maxId = 0L
            o.optJSONArray("layers")?.let { a ->
                for (i in 0 until a.length()) {
                    val l = a.getJSONObject(i)
                    val id = l.optLong("id", i + 1L)
                    maxId = maxOf(maxId, id)
                    val kind = runCatching { LayerKind.valueOf(l.optString("kind")) }.getOrDefault(LayerKind.TEXT)
                    val bmp = if (kind == LayerKind.IMAGE) loadBitmap(id) else null
                    if (kind == LayerKind.IMAGE && bmp == null) continue
                    val keyOn = l.optBoolean("keyOn")
                    val keyed = if (kind == LayerKind.IMAGE && bmp != null) {
                        runCatching { GreenKey.process(bmp).keyed }.getOrNull()
                    } else null
                    val kfs = mutableListOf<LKey>()
                    l.optJSONArray("kf")?.let { ka ->
                        for (j in 0 until ka.length()) {
                            val k = ka.getJSONObject(j)
                            kfs.add(
                                LKey(
                                    f(k, "t", 0f), f(k, "x", 0.5f), f(k, "y", 0.5f), f(k, "s", 0.5f),
                                    f(k, "r", 0f), f(k, "op", 1f), k.optString("e", "Smooth")
                                )
                            )
                        }
                    }
                    s.layers.add(
                        EditLayer(
                            id = id, kind = kind, text = l.optString("text"),
                            fontKey = l.optString("font", "Bold"),
                            color = l.optInt("color", android.graphics.Color.WHITE),
                            stroke = l.optBoolean("stroke"),
                            bitmap = bmp, keyed = keyed, keyOn = keyOn, keyAuto = l.optBoolean("keyAuto"),
                            start = f(l, "start", 0f), end = f(l, "end", 5f),
                            x = f(l, "x", 0.5f), y = f(l, "y", 0.5f), size = f(l, "size", 0.5f),
                            rot = f(l, "rot", 0f), opacity = f(l, "op", 1f),
                            animIn = l.optString("ain", "None"), animOut = l.optString("aout", "None"),
                            loop = l.optString("loop", "None"), animDur = f(l, "adur", 0.6f),
                            blend = l.optString("blend", "normal"), mask = l.optString("mask", "None"),
                            filter = l.optString("filter", "Normal"), kf = kfs
                        )
                    )
                }
            }
            s.selectedLayer = -1
            s.nextId = maxOf(s.nextId, maxId + 1L)

            val strokes = mutableListOf<List<Pair<Float, Float>>>()
            o.optJSONArray("strokes")?.let { a ->
                for (i in 0 until a.length()) {
                    val pts = a.getJSONArray(i)
                    strokes.add((0 until pts.length()).map { j ->
                        val pt = pts.getJSONArray(j)
                        pt.getDouble(0).toFloat() to pt.getDouble(1).toFloat()
                    })
                }
            }
            StudioExtras(
                soundOffset = f(o, "soundOffset", 0f),
                keepAudio = o.optBoolean("keepAudio", true),
                thumbSec = f(o, "thumbSec", 0f),
                strokes = strokes
            )
        } catch (_: Exception) {
            null
        }
    }
}
