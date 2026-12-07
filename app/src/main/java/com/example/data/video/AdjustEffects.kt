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

private const val VERTEX_SRC = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
}
"""

/**
 * Adjust: brightness, contrast, saturation, hue, blur + zoom, pan, rotate, mirror, opacity.
 * Ek hi shader. adjustAt(t) lambda isliye hai ki D3b me keyframes time ke saath badal sakein.
 */
@OptIn(UnstableApi::class)
class AdjustEffect(private val adjustAt: (Float) -> EditAdjust) : GlEffect {
    constructor(adj: EditAdjust) : this({ _ -> adj })

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        AdjustShaderProgram(useHdr, adjustAt)
}

@OptIn(UnstableApi::class)
private class AdjustShaderProgram(
    useHdr: Boolean,
    private val adjustAt: (Float) -> EditAdjust
) : BaseGlShaderProgram(useHdr, 1) {

    private val program: GlProgram = try {
        GlProgram(VERTEX_SRC, FRAGMENT)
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
        val a = adjustAt(presentationTimeUs / 1_000_000f)
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatUniform("uBright", a.b)
            program.setFloatUniform("uContrast", a.c)
            program.setFloatUniform("uSat", a.s)
            program.setFloatUniform("uHue", a.h * PI.toFloat() / 180f)
            program.setFloatUniform("uBlur", a.bl)
            program.setFloatUniform("uZoom", a.z)
            program.setFloatUniform("uPanX", a.px * 0.5f)
            program.setFloatUniform("uPanY", a.py * 0.5f)
            program.setFloatUniform("uRot", a.rot * PI.toFloat() / 180f)
            program.setFloatUniform("uMir", if (a.mir) -1f else 1f)
            program.setFloatUniform("uOp", a.op)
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
        const val FRAGMENT = """
precision highp float;
uniform sampler2D uTexSampler;
varying vec2 vTexSamplingCoord;
uniform float uBright;
uniform float uContrast;
uniform float uSat;
uniform float uHue;
uniform float uBlur;
uniform float uZoom;
uniform float uPanX;
uniform float uPanY;
uniform float uRot;
uniform float uMir;
uniform float uOp;
uniform float uAspect;

vec4 samp(vec2 uv) {
  if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
    return vec4(0.0, 0.0, 0.0, 1.0);
  }
  return texture2D(uTexSampler, uv);
}

vec3 hueRotate(vec3 c, float a) {
  float cs = cos(a);
  float sn = sin(a);
  mat3 m = mat3(
    0.213 + cs * 0.787 - sn * 0.213, 0.213 - cs * 0.213 + sn * 0.143, 0.213 - cs * 0.213 - sn * 0.787,
    0.715 - cs * 0.715 - sn * 0.715, 0.715 + cs * 0.285 + sn * 0.140, 0.715 - cs * 0.715 + sn * 0.715,
    0.072 - cs * 0.072 + sn * 0.928, 0.072 - cs * 0.072 - sn * 0.283, 0.072 + cs * 0.928 + sn * 0.072
  );
  return clamp(m * c, 0.0, 1.0);
}

void main() {
  // Geometry (web: translate -> rotate -> scale/mirror), source ko ulta map karte hain
  vec2 p = vTexSamplingCoord - vec2(0.5);
  p -= vec2(uPanX, -uPanY);
  p.x *= uAspect;
  float c = cos(uRot);
  float s = sin(uRot);
  p = vec2(c * p.x - s * p.y, s * p.x + c * p.y);
  p.x /= uAspect;
  p.x *= uMir;
  p /= max(uZoom, 0.01);
  vec2 uv = p + vec2(0.5);

  vec4 col;
  if (uBlur > 0.01) {
    float rx = uBlur / 720.0;
    vec2 r = vec2(rx, rx * uAspect);
    col = samp(uv) * 0.1442;
    for (int i = 0; i < 8; i++) {
      float ang = float(i) * 0.785398;
      vec2 d = vec2(cos(ang), sin(ang));
      col += samp(uv + d * r) * 0.0875;
      col += samp(uv + d * r * 2.0) * 0.0195;
    }
  } else {
    col = samp(uv);
  }

  vec3 rgb = col.rgb * uBright;
  rgb = (rgb - 0.5) * uContrast + 0.5;
  float l = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
  rgb = mix(vec3(l), rgb, uSat);
  rgb = clamp(rgb, 0.0, 1.0);
  if (abs(uHue) > 0.001) rgb = hueRotate(rgb, uHue);
  rgb *= uOp;
  gl_FragColor = vec4(rgb, 1.0);
}
"""
    }
}

/**
 * Video par green/blue screen key (YCbCr distance). Key hua hissa settings.bg colour se bhar jata hai
 * (video frame opaque hota hai, isliye transparent nahi chhod sakte). Green edge par thoda spill hataya jata hai.
 */
@OptIn(UnstableApi::class)
class ChromaKeyEffect(private val settings: ChromaSettings) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        ChromaShaderProgram(useHdr, settings)
}

@OptIn(UnstableApi::class)
private class ChromaShaderProgram(
    useHdr: Boolean,
    private val st: ChromaSettings
) : BaseGlShaderProgram(useHdr, 1) {

    private val program: GlProgram = try {
        GlProgram(VERTEX_SRC, FRAGMENT)
    } catch (e: GlException) {
        throw VideoFrameProcessingException(e)
    }

    init {
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val bg = st.bg
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            // key colour ka (Cb, Cr): green = (0,1,0), blue = (0,0,1)
            val kr = 0f
            val kg = if (st.blue) 0f else 1f
            val kb = if (st.blue) 1f else 0f
            val keyCb = 0.5f + (-0.168736f * kr - 0.331264f * kg + 0.5f * kb)
            val keyCr = 0.5f + (0.5f * kr - 0.418688f * kg - 0.081312f * kb)
            program.setFloatsUniform("uKeyCbCr", floatArrayOf(keyCb, keyCr))
            program.setFloatUniform("uSim", st.similarity)
            program.setFloatUniform("uSmooth", st.smooth.coerceAtLeast(0.001f))
            program.setFloatUniform("uBlue", if (st.blue) 1f else 0f)
            program.setFloatsUniform(
                "uBg",
                floatArrayOf(
                    ((bg shr 16) and 0xFF) / 255f,
                    ((bg shr 8) and 0xFF) / 255f,
                    (bg and 0xFF) / 255f
                )
            )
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
        const val FRAGMENT = """
precision highp float;
uniform sampler2D uTexSampler;
varying vec2 vTexSamplingCoord;
uniform vec2 uKeyCbCr;
uniform float uSim;
uniform float uSmooth;
uniform float uBlue;
uniform vec3 uBg;

void main() {
  vec3 c = texture2D(uTexSampler, vTexSamplingCoord).rgb;
  float cb = 0.5 + (-0.168736 * c.r - 0.331264 * c.g + 0.5 * c.b);
  float cr = 0.5 + (0.5 * c.r - 0.418688 * c.g - 0.081312 * c.b);
  float d = distance(vec2(cb, cr), uKeyCbCr);
  float mask = smoothstep(uSim, uSim + uSmooth, d);
  // spill hatao: bacha hua green/blue kinaron se kam karo
  vec3 sp = c;
  if (uBlue > 0.5) {
    sp.b = min(sp.b, max(c.r, c.g));
  } else {
    sp.g = min(sp.g, max(c.r, c.b));
  }
  gl_FragColor = vec4(mix(uBg, sp, mask), 1.0);
}
"""
    }
}
