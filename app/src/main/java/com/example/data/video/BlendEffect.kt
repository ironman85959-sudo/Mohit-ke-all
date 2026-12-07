package com.example.data.video

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlUtil.GlException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Layer ka poore-frame bitmap, output time ke hisaab se. Window ke bahar transparent bitmap.
 * Animated layer (in/out, loop, keyframes) ke liye 30 fps par naya bitmap, baaki ke liye ek hi.
 */
class LayerBitmapSource(
    private val layer: EditLayer,
    private val w: Int,
    private val h: Int,
    private val hidden: Bitmap
) {
    private val animated = LayerRenderer.isAnimated(layer)
    private val still: Bitmap by lazy { LayerRenderer.render(layer, w, h) }
    private var lastQ = Int.MIN_VALUE
    private var last: Bitmap? = null

    fun at(t: Float): Bitmap {
        if (t < layer.start || t >= layer.end) return hidden
        if (!animated) return still
        val q = (t * 30f).toInt()
        val cur = last
        if (cur == null || q != lastQ) {
            lastQ = q
            last = LayerRenderer.renderAt(layer, w, h, t)
        }
        return last!!
    }
}

/** Normal blend wale layers: Media3 ka OverlayEffect, bitmap har frame par source se. */
@OptIn(UnstableApi::class)
class AnimLayerOverlay(private val src: LayerBitmapSource) : BitmapOverlay() {
    override fun getBitmap(presentationTimeUs: Long): Bitmap = src.at(presentationTimeUs / 1_000_000f)
}

/** multiply/screen/overlay/lighten/darken/difference: video ke upar shader me blend (OverlayEffect me ye nahi hota). */
@OptIn(UnstableApi::class)
class BlendLayerEffect(private val src: LayerBitmapSource, private val mode: Int) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        BlendShaderProgram(useHdr, src, mode)
}

@OptIn(UnstableApi::class)
private class BlendShaderProgram(
    useHdr: Boolean,
    private val src: LayerBitmapSource,
    private val mode: Int
) : BaseGlShaderProgram(useHdr, 1) {

    private val program: GlProgram = try {
        GlProgram(VERTEX, FRAGMENT)
    } catch (e: GlException) {
        throw VideoFrameProcessingException(e)
    }
    private var texId = 0
    private var lastBitmap: Bitmap? = null

    init {
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    private fun ensureTexture(bmp: Bitmap) {
        if (texId == 0) {
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            texId = ids[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }
        if (bmp !== lastBitmap) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
            lastBitmap = bmp
        }
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            ensureTexture(src.at(presentationTimeUs / 1_000_000f))
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setSamplerTexIdUniform("uOvl", texId, 1)
            program.setFloatUniform("uMode", mode.toFloat())
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            if (texId != 0) GLES20.glDeleteTextures(1, intArrayOf(texId), 0)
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
        // Bitmap ki pehli row upar hoti hai, isliye overlay ka v ulta (1 - v). Ulta dikhe to ye ek line badlo.
        const val FRAGMENT = """
precision highp float;
uniform sampler2D uTexSampler;
uniform sampler2D uOvl;
uniform float uMode;
varying vec2 vTexSamplingCoord;

void main() {
  vec2 uv = vTexSamplingCoord;
  vec3 cb = texture2D(uTexSampler, uv).rgb;
  vec4 o = texture2D(uOvl, vec2(uv.x, 1.0 - uv.y));
  float a = o.a;
  vec3 cs = a > 0.001 ? o.rgb / a : vec3(0.0);
  vec3 m = cs;
  if (uMode < 1.5) {
    m = cb * cs;
  } else if (uMode < 2.5) {
    m = 1.0 - (1.0 - cb) * (1.0 - cs);
  } else if (uMode < 3.5) {
    vec3 lo = 2.0 * cb * cs;
    vec3 hi = 1.0 - 2.0 * (1.0 - cb) * (1.0 - cs);
    m = mix(lo, hi, step(vec3(0.5), cb));
  } else if (uMode < 4.5) {
    m = max(cb, cs);
  } else if (uMode < 5.5) {
    m = min(cb, cs);
  } else {
    m = abs(cb - cs);
  }
  gl_FragColor = vec4(mix(cb, m, a), 1.0);
}
"""
    }
}
