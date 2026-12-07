package com.example.data.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface

/** Video ka ek tukda (source time, seconds). Split karne par parts banate hain. */
data class EditPart(
    val a: Float,
    val b: Float,
    val rate: Float = 1f,
    val deleted: Boolean = false
)

/** Freeze frame: source time t par video d seconds ke liye ruk jati hai. */
data class EditFreeze(val t: Float, val d: Float = 2f)

/** Export ke liye final timeline ka ek tukda. */
sealed class Segment {
    data class Clip(val a: Float, val b: Float, val rate: Float) : Segment()
    data class Freeze(val t: Float, val d: Float) : Segment()
}

enum class LayerKind { TEXT, IMAGE }

/**
 * Text ya watermark layer. x/y = centre (0..1 frame ka fraction), size = frame width ka fraction,
 * start/end = OUTPUT time (cuts + speed ke baad ka reel time) seconds me.
 */
data class EditLayer(
    val id: Long,
    val kind: LayerKind,
    val text: String = "",
    val fontKey: String = "Bold",
    val color: Int = Color.WHITE,
    val stroke: Boolean = false,
    val bitmap: Bitmap? = null,
    val keyed: Bitmap? = null,      // green screen hata hua version
    val keyOn: Boolean = false,
    val keyAuto: Boolean = false,   // kone green mile to auto-detect
    val start: Float = 0f,
    val end: Float = 5f,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val size: Float = 0.5f,
    val rot: Float = 0f,
    val opacity: Float = 1f,
    // D3b
    val animIn: String = "None",
    val animOut: String = "None",
    val loop: String = "None",
    val animDur: Float = 0.6f,
    val blend: String = "normal",
    val mask: String = "None",
    val filter: String = "Normal",
    val kf: List<LKey> = emptyList()
)

object ReelEditMath {
    const val MAX_REEL_SEC = 60f
    const val MIN_PART_SEC = 0.25f
    val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f)

    /** Trim range ke andar aane wale parts (deleted bhi shamil). */
    fun effectiveParts(parts: List<EditPart>, trimStart: Float, trimEnd: Float): List<EditPart> =
        parts.mapNotNull { p ->
            val a = maxOf(p.a, trimStart)
            val b = minOf(p.b, trimEnd)
            if (b - a < 0.05f) null else p.copy(a = a, b = b)
        }

    /** Parts + freezes se export timeline (deleted aur trim se bahar ke hisse nikal ke). */
    fun buildSegments(
        parts: List<EditPart>,
        trimStart: Float,
        trimEnd: Float,
        freezes: List<EditFreeze>
    ): List<Segment> {
        val out = mutableListOf<Segment>()
        val fs = freezes.sortedBy { it.t }
        for (p in effectiveParts(parts, trimStart, trimEnd)) {
            if (p.deleted) continue
            var cursor = p.a
            for (f in fs) {
                if (f.t < p.a || f.t >= p.b) continue
                if (f.t - cursor > 0.1f) {
                    out.add(Segment.Clip(cursor, f.t, p.rate))
                    cursor = f.t
                }
                out.add(Segment.Freeze(f.t, f.d))
            }
            if (p.b - cursor > 0.1f) out.add(Segment.Clip(cursor, p.b, p.rate))
        }
        return out
    }

    fun segmentsLength(segs: List<Segment>): Float {
        var total = 0.0
        for (sg in segs) {
            total += when (sg) {
                is Segment.Clip -> ((sg.b - sg.a) / sg.rate).toDouble()
                is Segment.Freeze -> sg.d.toDouble()
            }
        }
        return total.toFloat()
    }

    fun outputLength(
        parts: List<EditPart>,
        trimStart: Float,
        trimEnd: Float,
        freezes: List<EditFreeze> = emptyList()
    ): Float = segmentsLength(buildSegments(parts, trimStart, trimEnd, freezes))

    /** Source time ko output (reel) time me badalta hai. Deleted/trimmed hisse par null. */
    fun toOutputTime(
        parts: List<EditPart>,
        trimStart: Float,
        trimEnd: Float,
        srcT: Float,
        freezes: List<EditFreeze> = emptyList()
    ): Float? {
        var acc = 0f
        for (sg in buildSegments(parts, trimStart, trimEnd, freezes)) {
            when (sg) {
                is Segment.Clip -> {
                    if (srcT >= sg.a && srcT < sg.b) return acc + (srcT - sg.a) / sg.rate
                    acc += (sg.b - sg.a) / sg.rate
                }
                is Segment.Freeze -> acc += sg.d
            }
        }
        return null
    }
}

/** Output (reel) time ko wapas source time me badalta hai (keyframe par seek ke liye). */
fun ReelEditMath.toSourceTime(segs: List<Segment>, outT: Float): Float? {
    var acc = 0f
    for (sg in segs) {
        when (sg) {
            is Segment.Clip -> {
                val len = (sg.b - sg.a) / sg.rate
                if (outT < acc + len) return sg.a + (outT - acc) * sg.rate
                acc += len
            }
            is Segment.Freeze -> {
                if (outT < acc + sg.d) return sg.t
                acc += sg.d
            }
        }
    }
    return null
}

/** Layers ko poore frame jitne transparent bitmap me draw karta hai (preview aur export dono yahi use karte hain). */
object LayerRenderer {
    val FONT_KEYS = listOf("Bold", "Classic", "Clean", "Script")

    private fun typeface(key: String): Typeface = when (key) {
        "Classic" -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
        "Clean" -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        "Script" -> Typeface.create("cursive", Typeface.BOLD)
        else -> Typeface.create("sans-serif-black", Typeface.NORMAL)
    }

    private fun basePaint(fontKey: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = typeface(fontKey)
        textSize = 150f
        textAlign = Paint.Align.CENTER
    }

    /** Web jaisa: text jitna lamba, utni default width (0.25..0.95). */
    fun defaultTextSize(text: String, fontKey: String): Float {
        val w = basePaint(fontKey).measureText(text.ifBlank { " " }) + 120f
        return (w / 1100f).coerceIn(0.25f, 0.95f)
    }

    /** Animation/loop/keyframe ke bina, layer ki base halat (selected layer ka preview). */
    fun render(layer: EditLayer, w: Int, h: Int): Bitmap = draw(layer, w, h, null)

    /** t = output (reel) time. In/out animation, loop aur keyframes lagakar draw karta hai. */
    fun renderAt(layer: EditLayer, w: Int, h: Int, t: Float): Bitmap = draw(layer, w, h, t)

    fun isAnimated(l: EditLayer) =
        l.animIn != "None" || l.animOut != "None" || l.loop != "None" || l.kf.isNotEmpty()

    private fun blurBitmap(src: Bitmap, px: Float): Bitmap {
        val f = (px / 3f).coerceAtLeast(1f)
        val sw = (src.width / f).toInt().coerceAtLeast(2)
        val sh = (src.height / f).toInt().coerceAtLeast(2)
        val small = Bitmap.createScaledBitmap(src, sw, sh, true)
        return Bitmap.createScaledBitmap(small, src.width, src.height, true)
    }

    private fun draw(layer: EditLayer, w: Int, h: Int, t: Float?): Bitmap {
        var out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)

        val k = if (t != null && layer.kf.isNotEmpty()) {
            Keyframes.interpL(layer.kf, t, layer)
        } else {
            LKey(0f, layer.x, layer.y, layer.size, layer.rot, layer.opacity)
        }

        val p = LP()
        if (t != null) {
            val rel = t - layer.start
            val len = layer.end - layer.start
            val d = minOf(layer.animDur, len / 2f)
            if (d > 0f) {
                if (layer.animIn != "None" && rel < d) p.mix(LayerAnim.aniP(layer.animIn, rel / d))
                if (layer.animOut != "None" && len - rel < d) p.mix(LayerAnim.aniP(layer.animOut, (len - rel) / d))
            }
            if (layer.loop != "None") p.mix(LayerAnim.loopX(layer.loop, t))
        }

        // layer ka apna dabba (bw x bh) aur text ka scale
        val tp = basePaint(layer.fontKey)
        val txt = layer.text.ifBlank { " " }
        val bw: Float
        val bh: Float
        var s0 = 1f
        val bmp = (if (layer.keyOn) layer.keyed else null) ?: layer.bitmap
        if (layer.kind == LayerKind.TEXT) {
            val tw = tp.measureText(txt) + 120f
            s0 = (k.s * w) / tw
            bw = k.s * w
            bh = (tp.descent() - tp.ascent()) * s0
        } else {
            if (bmp == null || bmp.width <= 0) return out
            bw = k.s * w
            bh = bw * bmp.height / bmp.width
        }

        val alpha = (p.a * k.op).coerceIn(0f, 1f)
        val a255 = (alpha * 255).toInt()
        val cm = CssFilter.matrix(CssFilter.FIL[layer.filter], p.bright)
        val cf = cm?.let { ColorMatrixColorFilter(it) }

        c.translate(k.x * w + p.x * bw, k.y * h + p.y * bh)
        c.rotate(k.r + p.r)
        c.scale(p.s, p.s)

        when (layer.mask) {
            "Circle" -> c.clipPath(Path().apply { addOval(RectF(-bw / 2, -bh / 2, bw / 2, bh / 2), Path.Direction.CW) })
            "Rounded" -> {
                val r = minOf(bw, bh) * 0.12f
                c.clipPath(Path().apply { addRoundRect(RectF(-bw / 2, -bh / 2, bw / 2, bh / 2), r, r, Path.Direction.CW) })
            }
        }
        if (p.c < 1f) c.clipRect(-bw / 2, -bh / 2, -bw / 2 + bw * maxOf(0f, p.c), bh / 2)

        when (layer.kind) {
            LayerKind.TEXT -> {
                c.scale(s0, s0)
                val baseline = -(tp.ascent() + tp.descent()) / 2f
                if (layer.stroke) {
                    val sp = basePaint(layer.fontKey).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 14f
                        strokeJoin = Paint.Join.ROUND
                        color = Color.BLACK
                        this.alpha = a255
                        colorFilter = cf
                    }
                    c.drawText(txt, 0f, baseline, sp)
                }
                tp.color = layer.color
                tp.alpha = a255
                tp.colorFilter = cf
                if (!layer.stroke) tp.setShadowLayer(14f, 0f, 0f, 0x99000000.toInt())
                c.drawText(txt, 0f, baseline, tp)
            }
            LayerKind.IMAGE -> {
                val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
                    this.alpha = a255
                    colorFilter = cf
                }
                c.drawBitmap(bmp!!, null, RectF(-bw / 2, -bh / 2, bw / 2, bh / 2), paint)
            }
        }
        if (p.b > 0.5f) out = blurBitmap(out, p.b)
        return out
    }

    /** Hath se banayi drawing (0..1 normalized points) ko frame bitmap me badalta hai. */
    fun renderDrawing(strokes: List<List<Pair<Float, Float>>>, color: Int, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = w * 0.012f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        for (pts in strokes) {
            if (pts.size < 2) continue
            val path = Path()
            path.moveTo(pts[0].first * w, pts[0].second * h)
            for (i in 1 until pts.size) path.lineTo(pts[i].first * w, pts[i].second * h)
            c.drawPath(path, paint)
        }
        return out
    }
}
