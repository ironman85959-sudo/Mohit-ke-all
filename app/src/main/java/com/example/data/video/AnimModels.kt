package com.example.data.video

import android.graphics.ColorMatrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Web EZ/easeK ka port. Keyframe ke baad wale segment par lagta hai. */
object Ease {
    val NAMES = listOf(
        "Linear", "Ease in", "Ease out", "Ease in-out", "Smooth",
        "Overshoot", "Anticipate", "Snap", "Hold", "Bounce", "Elastic"
    )

    private fun bez(x1: Float, y1: Float, x2: Float, y2: Float, u: Float): Float {
        var lo = 0f
        var hi = 1f
        var t = u
        repeat(22) {
            t = (lo + hi) / 2f
            val x = 3 * (1 - t) * (1 - t) * t * x1 + 3 * (1 - t) * t * t * x2 + t * t * t
            if (x < u) lo = t else hi = t
        }
        return 3 * (1 - t) * (1 - t) * t * y1 + 3 * (1 - t) * t * t * y2 + t * t * t
    }

    fun apply(name: String?, u0: Float): Float {
        var u = u0.coerceIn(0f, 1f)
        return when (name) {
            null, "Smooth" -> u * u * (3f - 2f * u)
            "Linear" -> u
            "Ease in" -> bez(0.42f, 0f, 1f, 1f, u)
            "Ease out" -> bez(0f, 0f, 0.58f, 1f, u)
            "Ease in-out" -> bez(0.42f, 0f, 0.58f, 1f, u)
            "Overshoot" -> bez(0.34f, 1.56f, 0.64f, 1f, u)
            "Anticipate" -> bez(0.36f, -0.56f, 0.64f, 1f, u)
            "Snap" -> bez(0.9f, 0f, 0.1f, 1f, u)
            "Hold" -> if (u < 1f) 0f else 1f
            "Bounce" -> {
                val n = 7.5625f
                val d = 2.75f
                if (u < 1 / d) n * u * u
                else if (u < 2 / d) { u -= 1.5f / d; n * u * u + 0.75f }
                else if (u < 2.5f / d) { u -= 2.25f / d; n * u * u + 0.9375f }
                else { u -= 2.625f / d; n * u * u + 0.984375f }
            }
            "Elastic" -> if (u == 0f || u == 1f) u
            else 2f.pow(-10f * u) * sin((u * 10f - 0.75f) * 2f * PI.toFloat() / 3f) + 1f
            else -> u * u * (3f - 2f * u)
        }
    }
}

/** Video keyframe (output time, seconds). Sirf z/px/py/rot/op badalte hain. */
data class VKey(
    val t: Float,
    val z: Float = 1f,
    val px: Float = 0f,
    val py: Float = 0f,
    val rot: Float = 0f,
    val op: Float = 1f,
    val ease: String = "Smooth"
)

/** Layer keyframe (output time). x/y = centre fraction, s = width fraction, r = degrees, op = opacity. */
data class LKey(
    val t: Float,
    val x: Float,
    val y: Float,
    val s: Float,
    val r: Float,
    val op: Float,
    val ease: String = "Smooth"
)

object Keyframes {
    private fun lerp(a: Float, b: Float, u: Float) = a + (b - a) * u

    private fun <T> locate(keys: List<T>, tt: Float, tOf: (T) -> Float): Triple<T, T, Float>? {
        val n = keys.size
        if (n < 2) return null
        if (tt <= tOf(keys[0]) || tt >= tOf(keys[n - 1])) return null
        var i = 1
        while (tOf(keys[i]) < tt) i++
        val p = keys[i - 1]
        val q = keys[i]
        return Triple(p, q, (tt - tOf(p)) / max(0.001f, tOf(q) - tOf(p)))
    }

    /** keys khali ho to base wapas. Warna z/px/py/rot/op keyframe se, baaki base se. */
    fun interpV(keys: List<VKey>, tt: Float, base: EditAdjust): EditAdjust {
        if (keys.isEmpty()) return base
        if (keys.size == 1 || tt <= keys.first().t) return keys.first().let { base.withV(it) }
        if (tt >= keys.last().t) return base.withV(keys.last())
        val (p, q, u0) = locate(keys, tt) { it.t }!!
        val u = Ease.apply(p.ease, u0)
        return base.copy(
            z = lerp(p.z, q.z, u), px = lerp(p.px, q.px, u), py = lerp(p.py, q.py, u),
            rot = lerp(p.rot, q.rot, u), op = lerp(p.op, q.op, u)
        )
    }

    private fun EditAdjust.withV(k: VKey) = copy(z = k.z, px = k.px, py = k.py, rot = k.rot, op = k.op)

    fun interpL(keys: List<LKey>, tt: Float, base: EditLayer): LKey {
        val b = LKey(tt, base.x, base.y, base.size, base.rot, base.opacity)
        if (keys.isEmpty()) return b
        if (keys.size == 1 || tt <= keys.first().t) return keys.first().copy(t = tt)
        if (tt >= keys.last().t) return keys.last().copy(t = tt)
        val (p, q, u0) = locate(keys, tt) { it.t }!!
        val u = Ease.apply(p.ease, u0)
        return LKey(
            tt, lerp(p.x, q.x, u), lerp(p.y, q.y, u), lerp(p.s, q.s, u),
            lerp(p.r, q.r, u), lerp(p.op, q.op, u), p.ease
        )
    }

    /** 0.05s ke andar wali key ko badal deta hai, warna nayi jodta hai. Sorted list wapas. */
    fun setV(keys: List<VKey>, k: VKey): List<VKey> {
        val i = keys.indexOfFirst { abs(it.t - k.t) < 0.05f }
        val out = keys.toMutableList()
        if (i >= 0) out[i] = k.copy(t = keys[i].t, ease = keys[i].ease) else out.add(k)
        return out.sortedBy { it.t }
    }

    fun setL(keys: List<LKey>, k: LKey): List<LKey> {
        val i = keys.indexOfFirst { abs(it.t - k.t) < 0.05f }
        val out = keys.toMutableList()
        if (i >= 0) out[i] = k.copy(t = keys[i].t, ease = keys[i].ease) else out.add(k)
        return out.sortedBy { it.t }
    }
}

/** Layer animation parameters (web aniP / loopX). */
class LP(
    var a: Float = 1f,
    var x: Float = 0f,
    var y: Float = 0f,
    var s: Float = 1f,
    var r: Float = 0f,
    var b: Float = 0f,
    var c: Float = 1f,
    var bright: Float = 1f
) {
    /** web mix(): a, s, c, bright guna; x, y, r, b jod. */
    fun mix(q: LP, withC: Boolean = true) {
        a *= q.a; x += q.x; y += q.y; s *= q.s; r += q.r; b += q.b; bright *= q.bright
        if (withC) c *= q.c
    }
}

object LayerAnim {
    val AIN = listOf(
        "None", "Fade", "Pop", "Rise", "Fall", "Slide left", "Slide right",
        "Zoom", "Spin", "Blur", "Typewriter", "Bounce", "Swing"
    )
    val LOOPS = listOf("None", "Float", "Wiggle", "Heartbeat", "Glow pulse")
    val BLEND = listOf("normal", "multiply", "screen", "overlay", "lighten", "darken", "difference")
    val MASKS = listOf("None", "Circle", "Rounded")

    fun blendIndex(name: String) = BLEND.indexOf(name).coerceAtLeast(0)

    private fun ease(u: Float) = u * u * (3f - 2f * u)

    fun aniP(n: String, u0: Float): LP {
        val u = u0.coerceIn(0f, 1f)
        val e = ease(u)
        val i = 1f - e
        val p = LP()
        when (n) {
            "Fade" -> p.a = e
            "Pop" -> { p.a = min(1f, u * 4f); p.s = if (u < 0.7f) u / 0.7f * 1.15f else 1.15f - (u - 0.7f) / 0.3f * 0.15f }
            "Rise" -> { p.y = 0.9f * i; p.a = e }
            "Fall" -> { p.y = -0.9f * i; p.a = e }
            "Slide left" -> { p.x = -1.3f * i; p.a = min(1f, u * 3f) }
            "Slide right" -> { p.x = 1.3f * i; p.a = min(1f, u * 3f) }
            "Zoom" -> { p.s = 2.5f - 1.5f * e; p.a = e }
            "Spin" -> { p.r = -360f * i; p.s = e; p.a = min(1f, u * 3f) }
            "Blur" -> { p.b = 18f * i; p.a = e }
            "Typewriter" -> p.c = e
            "Bounce" -> { p.y = -abs(cos(u * PI.toFloat() * 2.5f)) * (1f - u) * 0.9f; p.a = min(1f, u * 5f) }
            "Swing" -> { p.r = 40f * i * cos(u * 10f); p.a = e }
        }
        return p
    }

    fun loopX(n: String, t: Float): LP {
        val p = LP()
        when (n) {
            "Float" -> p.y = 0.05f * sin(t * 3f)
            "Wiggle" -> p.r = 6f * sin(t * 8f)
            "Heartbeat" -> p.s = 1f + 0.09f * max(0f, sin(t * 7f)).pow(3)
            "Glow pulse" -> p.bright = 1f + 0.5f * (sin(t * 6f) + 1f) / 2f
        }
        return p
    }
}

/** Web FIL ke CSS filter strings ko ColorMatrix me badalta hai (layer filter; D3c me video ke liye bhi). */
object CssFilter {
    val FIL: Map<String, String> = linkedMapOf(
        "Normal" to "none",
        "Warm" to "sepia(.35) saturate(1.3) hue-rotate(-10deg)",
        "Cool" to "saturate(1.1) hue-rotate(15deg) brightness(1.05)",
        "Vintage" to "sepia(.6) contrast(.9) brightness(1.05)",
        "Mono" to "grayscale(1)",
        "Vivid" to "saturate(1.8) contrast(1.1)",
        "Noir" to "grayscale(1) contrast(1.3) brightness(.9)",
        "Sunset" to "sepia(.4) saturate(1.8) hue-rotate(-20deg) brightness(1.05)",
        "Neon" to "saturate(2.2) contrast(1.2) hue-rotate(20deg)",
        "Faded" to "contrast(.85) brightness(1.1) saturate(.8)",
        "Cyber" to "hue-rotate(160deg) saturate(1.8) contrast(1.15)",
        "Dream" to "brightness(1.12) saturate(1.3) contrast(.92)",
        "Cinema" to "contrast(1.25) saturate(.85) sepia(.15)",
        "Pastel" to "brightness(1.15) saturate(.75) contrast(.9)",
        "Drama" to "contrast(1.5) saturate(1.2) brightness(.92)",
        "Invert" to "invert(.9) hue-rotate(180deg)"
    )
    val NAMES = FIL.keys.toList()

    private fun rgb(vararg v: Float) = ColorMatrix(
        floatArrayOf(
            v[0], v[1], v[2], 0f, 0f,
            v[3], v[4], v[5], 0f, 0f,
            v[6], v[7], v[8], 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )

    private fun saturate(s: Float) = rgb(
        0.213f + 0.787f * s, 0.715f - 0.715f * s, 0.072f - 0.072f * s,
        0.213f - 0.213f * s, 0.715f + 0.285f * s, 0.072f - 0.072f * s,
        0.213f - 0.213f * s, 0.715f - 0.715f * s, 0.072f + 0.928f * s
    )

    private fun sepia(a: Float): ColorMatrix {
        val k = 1f - a
        return rgb(
            0.393f + 0.607f * k, 0.769f - 0.769f * k, 0.189f - 0.189f * k,
            0.349f - 0.349f * k, 0.686f + 0.314f * k, 0.168f - 0.168f * k,
            0.272f - 0.272f * k, 0.534f - 0.534f * k, 0.131f + 0.869f * k
        )
    }

    private fun hue(deg: Float): ColorMatrix {
        val a = deg * PI.toFloat() / 180f
        val c = cos(a)
        val s = sin(a)
        return rgb(
            0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f,
            0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f,
            0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f
        )
    }

    private fun scaleOffset(m: Float, off: Float) = ColorMatrix(
        floatArrayOf(
            m, 0f, 0f, 0f, off * 255f,
            0f, m, 0f, 0f, off * 255f,
            0f, 0f, m, 0f, off * 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )

    /** spec jaise "sepia(.35) saturate(1.3)". none/unknown ho to null. brightMul = extra brightness. */
    fun matrix(spec: String?, brightMul: Float = 1f): ColorMatrix? {
        val out = ColorMatrix()
        var any = false
        if (!spec.isNullOrBlank() && spec != "none") {
            Regex("([a-z-]+)\\(([-0-9.]+)(?:deg|px)?\\)").findAll(spec).forEach { m ->
                val v = m.groupValues[2].toFloatOrNull() ?: return@forEach
                val cm = when (m.groupValues[1]) {
                    "grayscale" -> saturate(1f - v)
                    "sepia" -> sepia(v)
                    "saturate" -> saturate(v)
                    "hue-rotate" -> hue(v)
                    "brightness" -> scaleOffset(v, 0f)
                    "contrast" -> scaleOffset(v, 0.5f - 0.5f * v)
                    "invert" -> scaleOffset(1f - 2f * v, v)
                    else -> null
                }
                if (cm != null) { out.postConcat(cm); any = true }
            }
        }
        if (brightMul != 1f) { out.postConcat(scaleOffset(brightMul, 0f)); any = true }
        return if (any) out else null
    }
}
