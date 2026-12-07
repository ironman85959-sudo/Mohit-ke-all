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
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Web ke trans() ka Kotlin port: reel ke shuru aur end par chalne wala transition. */
object TransitionMath {
    val NAMES = listOf(
        "None", "Fade", "Zoom", "Slide", "Slide up", "Flash", "Blur", "Spin",
        "Zoom out", "Pop", "Drop", "Rotate", "Slide left", "Shake", "Glitch",
        "Whip", "Bounce", "Swirl", "Dip white", "Slide down", "Zoom blur", "Spin zoom",
        "Shutter", "Dolly", "Roll", "Jump", "Elastic", "Fade black"
    )

    class TP(
        var a: Float = 1f, // alpha (fade to black)
        var x: Float = 0f, // x shift (frame width ka fraction)
        var y: Float = 0f, // y shift (frame height ka fraction, neeche +)
        var s: Float = 1f, // scale
        var b: Float = 0f, // blur
        var w: Float = 0f, // white flash
        var r: Float = 0f  // rotation, degrees
    )

    private fun ease(u: Float) = u * u * (3f - 2f * u)
    private fun clamp01(v: Float) = v.coerceIn(0f, 1f)

    fun params(kind: String, t: Float, total: Float): TP {
        val d = max(0.2f, min(0.7f, total / 3f))
        val pi = ease(clamp01(t / d))
        val po = ease(clamp01((total - t) / d))
        val q = min(pi, po)
        val e = 1f - q
        val sd = if (pi < po) (1f - pi) else -(1f - po)
        val p = TP()
        when (kind) {
            "Fade" -> p.a = q
            "Zoom" -> { p.s = 1f + e * 0.6f; p.a = q }
            "Slide" -> p.x = sd
            "Slide up" -> p.y = sd
            "Flash" -> p.w = e * 0.9f
            "Blur" -> { p.b = e * 14f; p.a = 0.4f + 0.6f * q }
            "Spin" -> { p.r = sd * 25f; p.s = 1f + e * 0.35f; p.a = q }
            "Zoom out" -> { p.s = 1f - e * 0.35f; p.a = q }
            "Pop" -> { p.s = 0.55f + 0.45f * q + 0.12f * sin(q * PI.toFloat()); p.a = q }
            "Drop" -> { p.y = -sd * 0.8f; p.a = q }
            "Rotate" -> { p.r = sd * 90f; p.s = 1f + e * 0.2f; p.a = q }
            "Slide left" -> p.x = -sd
            "Shake" -> { p.x = sin(t * 50f) * 0.03f * e; p.a = 0.6f + 0.4f * q }
            "Glitch" -> {
                p.x = ((floor(t * 30f).toInt() % 5) - 2) * 0.02f * e
                p.w = e * 0.35f
                p.a = 0.5f + 0.5f * q
            }
            "Whip" -> { p.x = sd * 1.1f; p.b = e * 10f; p.a = 0.5f + 0.5f * q }
            "Bounce" -> { p.y = sd * 0.5f * Math.abs(Math.cos((e * 6f).toDouble()).toFloat()); p.a = q }
            "Swirl" -> { p.r = sd * 180f; p.s = 0.4f + 0.6f * q; p.a = q }
            "Dip white" -> { p.w = e; p.a = 0.3f + 0.7f * q }
            "Slide down" -> p.y = -sd
            "Zoom blur" -> { p.s = 1f + e * 0.8f; p.b = e * 16f; p.a = q }
            "Spin zoom" -> { p.r = sd * 360f; p.s = 0.3f + 0.7f * q; p.a = q }
            "Shutter" -> { p.w = e * (floor(t * 20f).toInt() % 2); p.a = 0.4f + 0.6f * q }
            "Dolly" -> { p.s = 1f + e * 1.5f; p.a = q }
            "Roll" -> { p.r = sd * 45f; p.x = sd * 0.5f; p.a = q }
            "Jump" -> { p.y = sd * 0.1f; p.a = 0.2f + 0.8f * q }
            "Elastic" -> { p.s = 1f + sin(e * 12f) * 0.12f * e; p.a = 0.5f + 0.5f * q }
            "Fade black" -> p.a = q * q
        }
        return p
    }
}

@OptIn(UnstableApi::class)
class TransitionEffect(private val kind: String, private val totalSec: Float) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        TransitionShaderProgram(useHdr, kind, totalSec)
}

@OptIn(UnstableApi::class)
private class TransitionShaderProgram(
    useHdr: Boolean,
    private val kind: String,
    private val totalSec: Float
) : BaseGlShaderProgram(useHdr, 1) {

    private val program: GlProgram = try {
        GlProgram(VERTEX, FRAGMENT)
    } catch (e: GlException) {
        throw VideoFrameProcessingException(e)
    }
    private var aspect = 0.5625f

    init {
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        aspect = inputWidth.toFloat() / inputHeight.coerceAtLeast(1)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val tp = TransitionMath.params(kind, presentationTimeUs / 1_000_000f, totalSec)
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatUniform("uAlpha", tp.a)
            program.setFloatUniform("uOffX", tp.x)
            program.setFloatUniform("uOffY", tp.y)
            program.setFloatUniform("uScale", tp.s)
            program.setFloatUniform("uRot", tp.r * PI.toFloat() / 180f)
            program.setFloatUniform("uBlur", tp.b)
            program.setFloatUniform("uWhite", tp.w)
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
uniform float uAlpha;
uniform float uOffX;
uniform float uOffY;
uniform float uScale;
uniform float uRot;
uniform float uBlur;
uniform float uWhite;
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
  vec3 rgb = col.rgb * uAlpha;
  rgb = mix(rgb, vec3(1.0), uWhite);
  gl_FragColor = vec4(rgb, 1.0);
}
"""
    }
}
