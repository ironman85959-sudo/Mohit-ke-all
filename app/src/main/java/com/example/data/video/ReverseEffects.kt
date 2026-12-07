package com.example.data.video

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.floor

private const val REV_FPS = 15f

/**
 * Reverse video: forward-edit file ke frames ulte kram me nikalta hai (15 fps) aur poore frame ke
 * opaque overlay ki tarah dikhata hai. Isliye forward file all-intra encode hoti hai (tez seek).
 */
@OptIn(UnstableApi::class)
internal class ReverseFrameOverlay(
    file: File,
    private val totalSec: Float,
    private val w: Int,
    private val h: Int
) : BitmapOverlay() {
    private val retriever = MediaMetadataRetriever().apply { setDataSource(file.absolutePath) }
    private var slot = Int.MIN_VALUE
    private var current: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val t = presentationTimeUs / 1_000_000f
        val s = floor(t * REV_FPS).toInt()
        if (s != slot) {
            slot = s
            val srcT = (totalSec - (s + 0.5f) / REV_FPS).coerceIn(0f, maxOf(totalSec - 0.05f, 0f))
            val raw = retriever.getFrameAtTime(
                (srcT * 1_000_000f).toLong(),
                MediaMetadataRetriever.OPTION_CLOSEST
            )
            if (raw != null) {
                current = if (raw.width == w && raw.height == h) raw
                else Bitmap.createScaledBitmap(raw, w, h, true)
            }
        }
        return current
    }

    override fun release() {
        runCatching { retriever.release() }
        super.release()
    }
}

/** Poori audio jama karke end par ulti (reverse) nikalta hai. 16-bit PCM chahiye. */
@OptIn(UnstableApi::class)
internal class ReverseAudioProcessor : BaseAudioProcessor() {
    private val store = ByteArrayOutputStream()
    private var frameSize = 4

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        frameSize = inputAudioFormat.channelCount * 2
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val n = inputBuffer.remaining()
        if (n == 0) return
        val bytes = ByteArray(n)
        inputBuffer.get(bytes)
        store.write(bytes)
    }

    override fun onQueueEndOfStream() {
        val data = store.toByteArray()
        store.reset()
        val frames = data.size / frameSize
        val out = ByteArray(frames * frameSize)
        for (i in 0 until frames) {
            System.arraycopy(data, (frames - 1 - i) * frameSize, out, i * frameSize, frameSize)
        }
        val buf = replaceOutputBuffer(out.size)
        buf.put(out)
        buf.flip()
    }
}
