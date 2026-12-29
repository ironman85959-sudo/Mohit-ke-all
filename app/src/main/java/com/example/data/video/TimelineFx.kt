package com.example.data.video

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlUtil.GlException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Ek frame par lagne wale sab asar (web ka P object). */
class FxParams(
    var a: Float = 1f,
    var x: Float = 0f,
    var y: Float = 0f,
    var s: Float = 1f,
    var r: Float = 0f,
    var b: Float = 0f,
    var w: Float = 0f,
    var v: Float = 0f,
    var f: String = ""
) {
    /** web mix(): a, s guna; x, y, r, b jod; w, v max; f jod. */
    fun mix(q: FxParams): FxParams = FxParams(
        a = a * q.a, x = x + q.x, y = y + q.y, s = s * q.s, r = r + q.r,
        b = b + q.b, w = max(w, q.w), v = max(v, q.v), f = f + q.f
    )
}

/** Effect ek time span par (output/reel time, seconds). Active event: t = span ke shuru se, T = span ki lambai. */
class ActiveFx(val n: String, val t: Float, val len: Float)

/** Web ke FXN / fx0 / fx / evAt ka port. Events output (reel) time me hain. */
object TimelineFx {
    val EFFECTS = listOf(
        "Shake", "Pulse", "Glitch", "Zoom drift", "Flicker", "Vignette", "Sway", "Spin",
        "Blur pulse", "Rainbow", "Bounce", "Zoom punch", "Tilt", "Jitter", "Strobe",
        "Invert flash", "B&W pulse", "Neon", "Earthquake", "Slow zoom out", "Wave",
        "Fade in", "Fade out", "Sepia", "Dream blur"
    )
    val FILTERS = CssFilter.NAMES.filter { it != "Normal" }
    val TRANSITIONS = TransitionMath.NAMES.filter { it != "None" }

    const val KIND_FILTER = "f"
    const val KIND_EFFECT = "x"
    const val KIND_TRANS = "t"

    fun kindIcon(k: String) = when (k) {
        KIND_FILTER -> "Filter"
        KIND_EFFECT -> "Effect"
        else -> "Transition"
    }

    fun namesFor(k: String) = when (k) {
        KIND_FILTER -> FILTERS
        KIND_EFFECT -> EFFECTS
        else -> TRANSITIONS
    }

    class Active(val filter: String?, val fx: List<ActiveFx>, val tr: List<ActiveFx>)

    fun evAt(t: Float, events: List<EditEvent>): Active {
        var f: String? = null
        val x = ArrayList<ActiveFx>(2)
        val tr = ArrayList<ActiveFx>(2)
        for (e in events) {
            if (t >= e.at && t < e.at + e.dur) {
                when (e.kind) {
                    KIND_FILTER -> f = e.name
                    KIND_EFFECT -> x.add(ActiveFx(e.name, t - e.at, e.dur))
                    else -> tr.add(ActiveFx(e.name, t - e.at, e.dur))
                }
            }
        }
        return Active(f, x, tr)
    }

    private fun sinf(v: Float) = sin(v.toDouble()).toFloat()
    private fun cosf(v: Float) = cos(v.toDouble()).toFloat()

    private fun fx0(list: List<ActiveFx>, t: Float): FxParams {
        val p = FxParams()
        for (e in list) {
            when (e.n) {
                "Shake" -> { p.x += sinf(t * 55f) * 0.012f; p.y += cosf(t * 61f) * 0.01f }
                "Pulse" -> p.s *= 1f + 0.06f * sinf(t * 9f)
                "Glitch" -> {
                    val q = floor(t * 14f).toInt()
                    p.x += (((q * 37) % 7) - 3) * 0.006f
                    p.f += " hue-rotate(${(q % 5) * 72}deg) saturate(1.6)"
                }
                "Zoom drift" -> p.s *= 1f + 0.15f * min(1f, e.t / e.len)
                "Flicker" -> p.a *= if (sinf(t * 40f) > 0f) 1f else 0.6f
                "Vignette" -> p.v = 1f
                "Sway" -> p.r += sinf(t * 3f) * 3f
                "Spin" -> p.r += e.t * 90f
                "Blur pulse" -> p.b += (sinf(t * 6f) + 1f) * 3f
                "Rainbow" -> p.f += " hue-rotate(${((t * 120f) % 360f).toInt()}deg)"
                "Bounce" -> p.s *= 1f + 0.1f * abs(sinf(t * 5f))
            }
        }
        return p
    }

    /** Web fx(L, t): fx0 + baaki effects. */
    fun fx(list: List<ActiveFx>, t: Float): FxParams {
        val p = fx0(list, t)
        for (e in list) {
            val k = if (e.len > 0f) min(1f, e.t / e.len) else 0f
            when (e.n) {
                "Zoom punch" -> p.s *= 1f + 0.25f * max(0f, sinf(t * 6f)).pow(4)
                "Tilt" -> p.r += sinf(t * 2f) * 6f
                "Jitter" -> { p.x += sinf(t * 97f) * 0.008f; p.y += cosf(t * 83f) * 0.008f; p.r += sinf(t * 71f) * 0.6f }
                "Strobe" -> if (floor(t * 10f).toInt() % 2 != 0) p.f += " brightness(1.7)"
                "Invert flash" -> if (floor(t * 8f).toInt() % 4 == 0) p.f += " invert(1)"
                "B&W pulse" -> p.f += " grayscale(${"%.2f".format(java.util.Locale.US, 0.5f + 0.5f * sinf(t * 5f))})"
                "Neon" -> p.f += " saturate(2.2) contrast(1.3) brightness(1.1)"
                "Earthquake" -> { p.x += sinf(t * 70f) * 0.035f; p.y += cosf(t * 63f) * 0.03f; p.r += sinf(t * 50f) * 1.2f }
                "Slow zoom out" -> p.s *= 1.25f - 0.25f * k
                "Wave" -> { p.r += sinf(t * 4f) * 4f; p.y += sinf(t * 6f) * 0.015f }
                "Fade in" -> p.a *= k
                "Fade out" -> p.a *= 1f - k
                "Sepia" -> p.f += " sepia(.9)"
                "Dream blur" -> p.b += 3f + 2f * sinf(t * 3f)
            }
        }
        return p
    }

    private fun fromTP(tp: TransitionMath.TP) =
        FxParams(a = tp.a, x = tp.x, y = tp.y, s = tp.s, r = tp.r, b = tp.b, w = tp.w)

    /** Is frame par global transition + time-span effects + time-span transitions ka mila hua asar, aur filter ka naam. */
    fun frame(
        t: Float,
        globalTransition: String,
        total: Float,
        events: List<EditEvent>
    ): Pair<FxParams, String?> {
        val e = evAt(t, events)
        var p = fromTP(TransitionMath.params(globalTransition, t, total)).mix(fx(e.fx, t))
        for (q in e.tr) p = p.mix(fromTP(TransitionMath.params(q.n, q.t, q.len)))
        return p to e.filter
    }

    /** Events ko [0, total] me rakho (export ke liye). Zero-length wale hata do. */
    fun cleanEvents(events: List<EditEvent>, total: Float): List<EditEvent> =
        events.filter { it.dur > 0.05f && it.at < total }
}

/**
 * Ek hi shader: filter (colour matrix) + effects/transitions ka transform (move/scale/rotate/blur/fade/flash) + vignette.
 * Global filter aur time-span filter yahin lagte hain (span ka filter global ko override karta hai, web jaisa).
 */
@OptIn(UnstableApi::class)
class TimelineFxEffect(
    private val filterName: String,
    private val transition: String,
    private val events: List<EditEvent>,
    private val totalSec: Float
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        TimelineFxShaderProgram(useHdr, filterName, transition, events, totalSec)

    companion object {
        fun needed(filterName: String, transition: String, events: List<EditEvent>) =
            filterName != "Normal" || transition != "None" || events.isNotEmpty()
    }
}

@OptIn(UnstableApi::class)
private class TimelineFxShaderProgram(
    useHdr: Boolean,
    private val filterName: String,
    private val transition: String,
    private val events: List<EditEvent>,
    private val totalSec: Float
) : BaseGlShaderProgram(useHdr, 1) {

    private val program: GlProgram = try {
        GlProgram(VERTEX, FRAGMENT)
    } catch (e: GlException) {
        throw VideoFrameProcessingException(e)
    }
    private var aspect = 0.5625f
    private val matCache = HashMap<String, FloatArray>()
    private val ident = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f)

    init {
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        aspect = inputWidth.toFloat() / inputHeight.coerceAtLeast(1)
        return Size(inputWidth, inputHeight)
    }

    /** CSS filter string -> 12 floats (3 rows x [r, g, b, offset]). */
    private fun rows(spec: String): FloatArray {
        matCache[spec]?.let { return it }
        val cm = CssFilter.matrix(spec)
        val out = if (cm == null) ident else {
            val m = cm.array
            floatArrayOf(
                m[0], m[1], m[2], m[4] / 255f,
                m[5], m[6], m[7], m[9] / 255f,
                m[10], m[11], m[12], m[14] / 255f
            )
        }
        if (matCache.size > 400) matCache.clear()
        matCache[spec] = out
        return out
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val t = presentationTimeUs / 1_000_000f
        val (p, evFilter) = TimelineFx.frame(t, transition, totalSec, events)
        val base = CssFilter.FIL[evFilter ?: filterName] ?: "none"
        val spec = (if (base == "none") "" else base) + p.f
        val m = rows(if (spec.isBlank()) "none" else spec)
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniform("uR0", floatArrayOf(m[0], m[1], m[2], m[3]))
            program.setFloatsUniform("uR1", floatArrayOf(m[4], m[5], m[6], m[7]))
            program.setFloatsUniform("uR2", floatArrayOf(m[8], m[9], m[10], m[11]))
            program.setFloatUniform("uAlpha", p.a.coerceIn(0f, 1f))
            program.setFloatUniform("uOffX", p.x)
            program.setFloatUniform("uOffY", p.y)
            program.setFloatUniform("uScale", p.s)
            program.setFloatUniform("uRot", p.r * PI.toFloat() / 180f)
            program.setFloatUniform("uBlur", p.b.coerceIn(0f, 30f))
            program.setFloatUniform("uWhite", p.w.coerceIn(0f, 1f))
            program.setFloatUniform("uVig", p.v)
            program.setFloatUniform("uAspect", aspect)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            program.delete()
        } catch (e: GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
}
"""
        const val FRAGMENT = """
precision highp float;
uniform sampler2D uTexSampler;
varying vec2 vTexSamplingCoord;
uniform vec4 uR0;
uniform vec4 uR1;
uniform vec4 uR2;
uniform float uAlpha;
uniform float uOffX;
uniform float uOffY;
uniform float uScale;
uniform float uRot;
uniform float uBlur;
uniform float uWhite;
uniform float uVig;
uniform float uAspect;

vec4 samp(vec2 uv) {
  if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
    return vec4(0.0, 0.0, 0.0, 1.0);
  }
  return texture2D(uTexSampler, uv);
}

void main() {
  vec2 p = vTexSamplingCoord - vec2(0.5);
  p -= vec2(uOffX, -uOffY);
  p.x *= uAspect;
  float c = cos(uRot);
  float s = sin(uRot);
  p = vec2(c * p.x - s * p.y, s * p.x + c * p.y);
  p.x /= uAspect;
  p /= max(uScale, 0.01);
  vec2 uv = p + vec2(0.5);

  vec4 col;
  if (uBlur > 0.0) {
    vec2 r = vec2(uBlur * 0.0015) * vec2(1.0, uAspect);
    col = samp(uv) * 0.28;
    col += samp(uv + vec2(r.x, 0.0)) * 0.09;
    col += samp(uv - vec2(r.x, 0.0)) * 0.09;
    col += samp(uv + vec2(0.0, r.y)) * 0.09;
    col += samp(uv - vec2(0.0, r.y)) * 0.09;
    col += samp(uv + r) * 0.09;
    col += samp(uv - r) * 0.09;
    col += samp(uv + vec2(r.x, -r.y)) * 0.09;
    col += samp(uv + vec2(-r.x, r.y)) * 0.09;
  } else {
    col = samp(uv);
  }

  vec3 rgb = vec3(
    dot(uR0.xyz, col.rgb) + uR0.w,
    dot(uR1.xyz, col.rgb) + uR1.w,
    dot(uR2.xyz, col.rgb) + uR2.w
  );
  rgb = clamp(rgb, 0.0, 1.0);
  rgb *= uAlpha;
  rgb = mix(rgb, vec3(1.0), uWhite);
  if (uVig > 0.0) {
    float d = length((vTexSamplingCoord - vec2(0.5)) * 1.5);
    rgb *= 1.0 - uVig * 0.75 * smoothstep(0.35, 0.95, d);
  }
  gl_FragColor = vec4(rgb, 1.0);
}
"""
    }
}
