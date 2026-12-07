package com.example.data.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SpeedChangingAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Asli video edit (Media3 Transformer): trim/split/delete, per-part speed, freeze frame, filter,
 * reverse, transition, text + watermark + drawing overlay. Output 9:16 (web jaisa crop-to-fill)
 * H.264/AAC mp4. Reverse me 2 pass lagte hain (pehle forward edit, phir ulta).
 */
@OptIn(UnstableApi::class)
class ReelExporter(private val context: Context) {

    data class Request(
        val sourceUri: Uri,
        val segments: List<Segment>,
        val layers: List<EditLayer>,
        val drawing: Bitmap?,
        val filterName: String,
        val transition: String = "None",
        val reverse: Boolean = false,
        val adjust: EditAdjust = EditAdjust(),
        val chroma: ChromaSettings = ChromaSettings(),
        val vkf: List<VKey> = emptyList()
    )

    companion object {
        const val OUT_W = 720
        const val OUT_H = 1280
    }

    suspend fun export(req: Request, onProgress: (Int) -> Unit): Result<File> {
        val stamp = System.currentTimeMillis()
        val out = File(context.cacheDir, "reel_export_$stamp.mp4")
        val temps = mutableListOf<File>()
        return try {
            val total = ReelEditMath.segmentsLength(req.segments)
            if (!req.reverse) {
                val comp = withContext(Dispatchers.Default) { buildForward(req, true, total, temps) }
                runTransformer(comp, out, false, onProgress)
            } else {
                val fwd = File(context.cacheDir, "reel_fwd_$stamp.mp4")
                temps.add(fwd)
                val comp1 = withContext(Dispatchers.Default) { buildForward(req, false, total, temps) }
                runTransformer(comp1, fwd, true) { onProgress(it / 2) }
                val rev = withContext(Dispatchers.Default) { buildReverse(req, fwd, total) }
                try {
                    runTransformer(rev.composition, out, false) { onProgress(50 + it / 2) }
                } finally {
                    rev.cleanup()
                }
            }
            Result.success(out)
        } catch (e: CancellationException) {
            out.delete()
            throw e
        } catch (e: Throwable) {
            out.delete()
            Result.failure(e)
        } finally {
            temps.forEach { it.delete() }
        }
    }

    private suspend fun runTransformer(
        composition: Composition,
        out: File,
        allIntra: Boolean,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.Main) {
        val handler = Handler(Looper.getMainLooper())
        suspendCancellableCoroutine<Unit> { cont ->
            val builder = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
            if (allIntra) {
                // Reverse ke liye har frame keyframe: seek tez hota hai
                val settings = VideoEncoderSettings.Builder()
                    .setiFrameIntervalSeconds(0f)
                    .setBitrate(8_000_000)
                    .build()
                builder.setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(settings)
                        .build()
                )
            }
            val transformer = builder
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                .build()
            cont.invokeOnCancellation { handler.post { transformer.cancel() } }
            transformer.start(composition, out.absolutePath)

            val holder = ProgressHolder()
            lateinit var poll: Runnable
            poll = Runnable {
                if (cont.isActive) {
                    val state = transformer.getProgress(holder)
                    if (state != Transformer.PROGRESS_STATE_NOT_STARTED) onProgress(holder.progress)
                    handler.postDelayed(poll, 300)
                }
            }
            handler.postDelayed(poll, 300)
        }
    }

    private fun clipItem(src: Uri, c: Segment.Clip): EditedMediaItem {
        val clip = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs((c.a * 1000f).toLong())
            .setEndPositionMs((c.b * 1000f).toLong())
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(src)
            .setClippingConfiguration(clip)
            .build()
        val audio = mutableListOf<AudioProcessor>()
        val video = mutableListOf<Effect>()
        if (c.rate != 1f) {
            audio.add(SpeedChangingAudioProcessor(constantSpeed(c.rate)))
            video.add(SpeedChangeEffect(c.rate))
        }
        return EditedMediaItem.Builder(mediaItem).setEffects(Effects(audio, video)).build()
    }

    /** Source video ka ek frame nikal kar image item banata hai (d seconds tak ruka rehta hai). */
    private fun freezeItem(src: Uri, f: Segment.Freeze, temps: MutableList<File>): EditedMediaItem {
        val retriever = MediaMetadataRetriever()
        var grabbed: Bitmap? = null
        try {
            retriever.setDataSource(context, src)
            grabbed = retriever.getFrameAtTime(
                (f.t * 1_000_000f).toLong(),
                MediaMetadataRetriever.OPTION_CLOSEST
            )
        } finally {
            runCatching { retriever.release() }
        }
        val frame = grabbed ?: throw IllegalStateException("Freeze frame nikal nahi payi.")
        val file = File(context.cacheDir, "reel_freeze_${System.nanoTime()}.jpg")
        temps.add(file)
        FileOutputStream(file).use { frame.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        val mi = MediaItem.fromUri(Uri.fromFile(file))
        return EditedMediaItem.Builder(mi)
            .setDurationUs((f.d * 1_000_000f).toLong())
            .setFrameRate(30)
            .build()
    }

    /** Transition + text/watermark/drawing overlays. Final pass me sabse aakhir me lagte hain. */
    private fun finalEffects(req: Request, total: Float): List<Effect> {
        val fx = mutableListOf<Effect>()
        if (req.transition != "None") fx.add(TransitionEffect(req.transition, total))
        val hidden = Bitmap.createBitmap(OUT_W, OUT_H, Bitmap.Config.ARGB_8888)
        var batch = mutableListOf<TextureOverlay>()
        fun flush() {
            if (batch.isNotEmpty()) {
                fx.add(OverlayEffect(ImmutableList.copyOf(batch)))
                batch = mutableListOf()
            }
        }
        // Layers ka order bana rahe: normal layers ek OverlayEffect me, blend-mode wale alag shader effect me
        for (layer in req.layers) {
            val src = LayerBitmapSource(layer, OUT_W, OUT_H, hidden)
            val mode = LayerAnim.blendIndex(layer.blend)
            if (mode > 0) {
                flush()
                fx.add(BlendLayerEffect(src, mode))
            } else {
                batch.add(AnimLayerOverlay(src))
            }
        }
        req.drawing?.let { batch.add(TimedFrameOverlay(it, 0f, Float.MAX_VALUE)) }
        flush()
        return fx
    }

    private fun buildForward(
        req: Request,
        withFinalFx: Boolean,
        total: Float,
        temps: MutableList<File>
    ): Composition {
        require(req.segments.isNotEmpty()) { "Koi part bacha nahi, export nahi ho sakta." }
        val items = req.segments.map { seg ->
            when (seg) {
                is Segment.Clip -> clipItem(req.sourceUri, seg)
                is Segment.Freeze -> freezeItem(req.sourceUri, seg, temps)
            }
        }
        val sequence = EditedMediaItemSequence.Builder(*items.toTypedArray()).build()

        val videoFx = mutableListOf<Effect>()
        videoFx.add(
            Presentation.createForWidthAndHeight(
                OUT_W, OUT_H, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )
        )
        if (req.chroma.enabled) videoFx.add(ChromaKeyEffect(req.chroma))
        videoFx.addAll(filterEffects(req.filterName))
        if (!req.adjust.isDefault || req.vkf.isNotEmpty()) {
            val keys = req.vkf.sortedBy { it.t }
            val base = req.adjust
            val rev = req.reverse
            // Reverse me pass 1 forward chalta hai, isliye keyframe ka time ulta karte hain
            videoFx.add(AdjustEffect { t -> Keyframes.interpV(keys, if (rev) total - t else t, base) })
        }
        if (withFinalFx) videoFx.addAll(finalEffects(req, total))

        return Composition.Builder(sequence)
            .setEffects(Effects(emptyList<AudioProcessor>(), videoFx))
            .build()
    }

    private class Built(val composition: Composition, val cleanup: () -> Unit)

    /** Pass 2: forward file ko ulta karo (video frames overlay se, audio ReverseAudioProcessor se). */
    private fun buildReverse(req: Request, forward: File, total: Float): Built {
        val base = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(forward))).build()
        val sequence = EditedMediaItemSequence.Builder(base).build()
        val overlay = ReverseFrameOverlay(forward, total, OUT_W, OUT_H)
        val videoFx = mutableListOf<Effect>()
        videoFx.add(OverlayEffect(ImmutableList.of<TextureOverlay>(overlay)))
        videoFx.addAll(finalEffects(req, total))
        val audioFx = listOf<AudioProcessor>(ReverseAudioProcessor())
        val comp = Composition.Builder(sequence)
            .setEffects(Effects(audioFx, videoFx))
            .build()
        return Built(comp) { overlay.release() }
    }

    private fun constantSpeed(rate: Float) = object : SpeedProvider {
        override fun getSpeed(timeUs: Long): Float = rate
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
    }

    /** Studio ke filter chips ka asli GL version. */
    private fun filterEffects(name: String): List<Effect> = when (name) {
        "Mono" -> listOf(RgbFilter.createGrayscaleFilter())
        "Warm" -> listOf(RgbAdjustment.Builder().setRedScale(1.12f).setBlueScale(0.9f).build())
        "Cool" -> listOf(RgbAdjustment.Builder().setRedScale(0.92f).setBlueScale(1.12f).build())
        "Vintage" -> listOf(
            RgbAdjustment.Builder().setRedScale(1.08f).setBlueScale(0.88f).build(),
            HslAdjustment.Builder().adjustSaturation(-30f).build(),
            Contrast(-0.1f)
        )
        "Vivid" -> listOf(
            HslAdjustment.Builder().adjustSaturation(45f).build(),
            Contrast(0.1f)
        )
        "Neon" -> listOf(
            HslAdjustment.Builder().adjustSaturation(55f).build(),
            Contrast(0.25f)
        )
        else -> emptyList()
    }

    /** Poore frame jitna bitmap, sirf [startSec, endSec) me dikhta hai (output/composition time). */
    private class TimedFrameOverlay(
        private val bitmap: Bitmap,
        private val startSec: Float,
        private val endSec: Float
    ) : BitmapOverlay() {
        private val visible = OverlaySettings.Builder().build()
        private val hidden = OverlaySettings.Builder().setAlphaScale(0f).build()

        override fun getBitmap(presentationTimeUs: Long): Bitmap = bitmap

        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
            val t = presentationTimeUs / 1_000_000f
            return if (t >= startSec && t < endSec) visible else hidden
        }
    }
}
