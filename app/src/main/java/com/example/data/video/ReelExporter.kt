package com.example.data.video

import android.content.Context
import android.graphics.Bitmap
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
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Asli video edit (Media3 Transformer): trim/split/delete, per-part speed, filter,
 * text + watermark + drawing overlay. Output 9:16 (web jaisa crop-to-fill) H.264/AAC mp4.
 */
@OptIn(UnstableApi::class)
class ReelExporter(private val context: Context) {

    data class Request(
        val sourceUri: Uri,
        /** Sirf rakhe jane wale parts (deleted nikal chuke, trim apply ho chuka). */
        val parts: List<EditPart>,
        val layers: List<EditLayer>,
        val drawing: Bitmap?,
        val filterName: String
    )

    companion object {
        const val OUT_W = 720
        const val OUT_H = 1280
    }

    suspend fun export(req: Request, onProgress: (Int) -> Unit): Result<File> {
        val out = File(context.cacheDir, "reel_export_${System.currentTimeMillis()}.mp4")
        return try {
            val composition = withContext(Dispatchers.Default) { buildComposition(req) }
            withContext(Dispatchers.Main) { runTransformer(composition, out, onProgress) }
            Result.success(out)
        } catch (e: CancellationException) {
            out.delete()
            throw e
        } catch (e: Throwable) {
            out.delete()
            Result.failure(e)
        }
    }

    private suspend fun runTransformer(composition: Composition, out: File, onProgress: (Int) -> Unit) {
        val handler = Handler(Looper.getMainLooper())
        suspendCancellableCoroutine<Unit> { cont ->
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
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

    private fun buildComposition(req: Request): Composition {
        require(req.parts.isNotEmpty()) { "Koi part bacha nahi, export nahi ho sakta." }

        val items = req.parts.map { p ->
            val clip = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs((p.a * 1000f).toLong())
                .setEndPositionMs((p.b * 1000f).toLong())
                .build()
            val mediaItem = MediaItem.Builder()
                .setUri(req.sourceUri)
                .setClippingConfiguration(clip)
                .build()
            val audio = mutableListOf<AudioProcessor>()
            val video = mutableListOf<Effect>()
            if (p.rate != 1f) {
                audio.add(SpeedChangingAudioProcessor(constantSpeed(p.rate)))
                video.add(SpeedChangeEffect(p.rate))
            }
            EditedMediaItem.Builder(mediaItem).setEffects(Effects(audio, video)).build()
        }
        val sequence = EditedMediaItemSequence.Builder(*items.toTypedArray()).build()

        val videoFx = mutableListOf<Effect>()
        videoFx.add(
            Presentation.createForWidthAndHeight(
                OUT_W, OUT_H, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            )
        )
        videoFx.addAll(filterEffects(req.filterName))

        val overlays = mutableListOf<TextureOverlay>()
        for (layer in req.layers) {
            overlays.add(TimedFrameOverlay(LayerRenderer.render(layer, OUT_W, OUT_H), layer.start, layer.end))
        }
        req.drawing?.let { overlays.add(TimedFrameOverlay(it, 0f, Float.MAX_VALUE)) }
        if (overlays.isNotEmpty()) videoFx.add(OverlayEffect(ImmutableList.copyOf(overlays)))

        return Composition.Builder(sequence)
            .setEffects(Effects(emptyList<AudioProcessor>(), videoFx))
            .build()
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
