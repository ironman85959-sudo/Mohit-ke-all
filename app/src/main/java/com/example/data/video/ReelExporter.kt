package com.example.data.video

import com.example.util.L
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
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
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
        val vkf: List<VKey> = emptyList(),
        // D3c: time-span filter/effect/transition (output time)
        val events: List<EditEvent> = emptyList(),
        // D3d: library sound mix
        val soundUrl: String? = null,
        val soundOffset: Float = 0f,
        val keepAudio: Boolean = true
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
            val soundSeq = req.soundUrl?.let { u ->
                val f = downloadSound(u, temps)
                soundSequence(f, safeOffset(f, req.soundOffset))
            }
            if (!req.reverse) {
                val comp = withContext(Dispatchers.Default) { buildForward(req, true, total, temps, soundSeq) }
                runTransformer(comp, out, false, onProgress)
            } else {
                val fwd = File(context.cacheDir, "reel_fwd_$stamp.mp4")
                temps.add(fwd)
                val comp1 = withContext(Dispatchers.Default) { buildForward(req, false, total, temps, null) }
                runTransformer(comp1, fwd, true) { onProgress(it / 2) }
                val rev = withContext(Dispatchers.Default) { buildReverse(req, fwd, total, soundSeq) }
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

    private fun clipItem(src: Uri, c: Segment.Clip, keepAudio: Boolean): EditedMediaItem {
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
            if (keepAudio) audio.add(SpeedChangingAudioProcessor(constantSpeed(c.rate)))
            video.add(SpeedChangeEffect(c.rate))
        }
        return EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(!keepAudio)
            .setEffects(Effects(audio, video))
            .build()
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
        val frame = grabbed ?: throw IllegalStateException(L("Could not capture the freeze frame.", "Freeze frame nikal nahi payi."))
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
        val evs = TimelineFx.cleanEvents(req.events, total)
        if (TimelineFxEffect.needed(req.filterName, req.transition, evs)) {
            fx.add(TimelineFxEffect(req.filterName, req.transition, evs, total))
        }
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
        temps: MutableList<File>,
        sound: EditedMediaItemSequence?
    ): Composition {
        require(req.segments.isNotEmpty()) { L("No part left, cannot export.", "Koi part bacha nahi, export nahi ho sakta.") }
        val items = req.segments.map { seg ->
            when (seg) {
                is Segment.Clip -> clipItem(req.sourceUri, seg, req.keepAudio)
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
        if (!req.adjust.isDefault || req.vkf.isNotEmpty()) {
            val keys = req.vkf.sortedBy { it.t }
            val base = req.adjust
            val rev = req.reverse
            // Reverse me pass 1 forward chalta hai, isliye keyframe ka time ulta karte hain
            videoFx.add(AdjustEffect { t -> Keyframes.interpV(keys, if (rev) total - t else t, base) })
        }
        if (withFinalFx) videoFx.addAll(finalEffects(req, total))

        val builder = if (sound != null) Composition.Builder(sequence, sound) else Composition.Builder(sequence)
        return builder
            .setEffects(Effects(emptyList<AudioProcessor>(), videoFx))
            .build()
    }

    private class Built(val composition: Composition, val cleanup: () -> Unit)

    /** Pass 2: forward file ko ulta karo (video frames overlay se, audio ReverseAudioProcessor se). */
    private fun buildReverse(
        req: Request,
        forward: File,
        total: Float,
        sound: EditedMediaItemSequence?
    ): Built {
        // ReverseAudioProcessor item par lagta hai (composition par nahi), taaki library sound ulta na ho
        val itemAudio = if (req.keepAudio) listOf<AudioProcessor>(ReverseAudioProcessor()) else emptyList()
        val base = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(forward)))
            .setRemoveAudio(!req.keepAudio)
            .setEffects(Effects(itemAudio, emptyList<Effect>()))
            .build()
        val sequence = EditedMediaItemSequence.Builder(base).build()
        val overlay = ReverseFrameOverlay(forward, total, OUT_W, OUT_H)
        val videoFx = mutableListOf<Effect>()
        videoFx.add(OverlayEffect(ImmutableList.of<TextureOverlay>(overlay)))
        videoFx.addAll(finalEffects(req, total))
        val builder = if (sound != null) Composition.Builder(sequence, sound) else Composition.Builder(sequence)
        val comp = builder
            .setEffects(Effects(emptyList<AudioProcessor>(), videoFx))
            .build()
        return Built(comp) { overlay.release() }
    }

    private fun constantSpeed(rate: Float) = object : SpeedProvider {
        override fun getSpeed(timeUs: Long): Float = rate
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
    }

    /** Library sound: alag audio-only sequence, video ki lambai tak loop hoti hai. */
    private fun soundSequence(file: File, offsetSec: Float): EditedMediaItemSequence {
        val clip = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs((offsetSec * 1000f).toLong())
            .build()
        val mi = MediaItem.Builder()
            .setUri(Uri.fromFile(file))
            .setClippingConfiguration(clip)
            .build()
        val item = EditedMediaItem.Builder(mi).setRemoveVideo(true).build()
        return EditedMediaItemSequence.Builder(item).setIsLooping(true).build()
    }

    private suspend fun downloadSound(url: String, temps: MutableList<File>): File = withContext(Dispatchers.IO) {
        val ext = url.substringBefore('?').substringAfterLast('.', "mp3").lowercase()
            .takeIf { it in setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "mp4") } ?: "mp3"
        val f = File(context.cacheDir, "reel_snd_${System.nanoTime()}.$ext")
        temps.add(f)
        val conn = java.net.URL(url).openConnection().apply {
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        conn.getInputStream().use { input -> f.outputStream().use { out -> input.copyTo(out) } }
        if (f.length() < 1024L) throw IllegalStateException(L("Sound file did not download.", "Sound file download nahi hui."))
        f
    }

    /** Offset sound ki lambai se bada ho to 0 par le aao. */
    private fun safeOffset(f: File, offset: Float): Float {
        if (offset <= 0f) return 0f
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.absolutePath)
            val d = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000f
            if (d <= 0f || offset >= d - 0.5f) 0f else offset
        } catch (_: Throwable) {
            0f
        } finally {
            runCatching { r.release() }
        }
    }

    /** Poore frame jitna bitmap, sirf [startSec, endSec) me dikhta hai (output/composition time). */
    private class TimedFrameOverlay(
        private val bitmap: Bitmap,
        private val startSec: Float,
        private val endSec: Float
    ) : BitmapOverlay() {
        // OverlaySettings API 1.8 me badal gayi; isliye time window ke bahar poora transparent bitmap dete hain.
        private val blank: Bitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            val t = presentationTimeUs / 1_000_000f
            return if (t >= startSec && t < endSec) bitmap else blank
        }
    }
}
