package com.example.data.video

import com.example.util.L
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Kai videos ko ek ke baad ek jod kar ek 9:16 mp4 banata hai. Output file Reel Studio me
 * normal video ki tarah khulti hai, phir trim/filter/sound/export sab pehle jaisa chalta hai.
 */
@OptIn(UnstableApi::class)
class ReelMerger(private val context: Context) {

    companion object {
        const val MAX_CLIPS = 10
        const val MAX_TOTAL_SEC = 300f
    }

    private class Probe(val totalSec: Float, val allHaveAudio: Boolean, val allHaveVideo: Boolean)

    private fun probe(uris: List<Uri>): Probe {
        var total = 0f
        var audio = true
        var video = true
        uris.forEach { uri ->
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                total += ms / 1000f
                if (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != "yes") audio = false
                if (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != "yes") video = false
            } catch (_: Exception) {
                video = false
            } finally {
                runCatching { r.release() }
            }
        }
        return Probe(total, audio, video)
    }

    /** Success: merged mp4 file. Failure message seedha user ko toast me dikha sakte ho. */
    suspend fun merge(uris: List<Uri>, onProgress: (Int) -> Unit = {}): Result<File> {
        if (uris.size < 2) return Result.failure(IllegalArgumentException(L("Choose at least 2 videos.", "Kam se kam 2 videos chuno.")))
        if (uris.size > MAX_CLIPS) return Result.failure(IllegalArgumentException(com.example.util.L("At most $MAX_CLIPS videos at once.", "Ek baar me max $MAX_CLIPS videos.")))

        val info = withContext(Dispatchers.IO) { probe(uris) }
        if (!info.allHaveVideo) return Result.failure(IllegalArgumentException(L("A file is not a video or cannot be opened.", "Koi file video nahi hai ya khul nahi rahi.")))
        if (info.totalSec > MAX_TOTAL_SEC) {
            return Result.failure(IllegalArgumentException(L("Total length is ${info.totalSec.toInt()}s. Max ${MAX_TOTAL_SEC.toInt()}s.", "Total length ${info.totalSec.toInt()}s hai. Max ${MAX_TOTAL_SEC.toInt()}s.")))
        }
        // Kisi clip me awaaz na ho to sab ki awaaz hata dete hain (warna merge atak sakta hai)
        val keepAudio = info.allHaveAudio

        val out = File(context.cacheDir, "reel_merge_${System.currentTimeMillis()}.mp4")
        return try {
            val items = uris.map { uri ->
                EditedMediaItem.Builder(MediaItem.fromUri(uri))
                    .setRemoveAudio(!keepAudio)
                    .build()
            }
            val sequence = EditedMediaItemSequence.Builder(*items.toTypedArray()).build()
            val composition = Composition.Builder(sequence)
                .setEffects(
                    Effects(
                        emptyList<AudioProcessor>(),
                        listOf(
                            Presentation.createForWidthAndHeight(
                                ReelExporter.OUT_W, ReelExporter.OUT_H,
                                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                            )
                        )
                    )
                )
                .build()
            run(composition, out, onProgress)
            Result.success(out)
        } catch (e: CancellationException) {
            out.delete()
            throw e
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            out.delete()
            Result.failure(e)
        }
    }

    private suspend fun run(composition: Composition, out: File, onProgress: (Int) -> Unit) =
        withContext(Dispatchers.Main) {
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
}
