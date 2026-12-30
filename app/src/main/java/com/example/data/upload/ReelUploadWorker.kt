package com.example.data.upload

import com.example.util.L
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.data.local.ReelDraftStore
import com.example.data.model.UserProfile
import com.example.data.repository.EconomyRepository
import com.example.data.repository.FeedAndContentRepository
import com.example.data.repository.MediaUploadRepository
import com.example.data.repository.SocialGraphRepository
import com.example.data.video.ReelExporter
import com.google.firebase.auth.FirebaseAuth
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val CHANNEL = "uploads_v1"
private const val MAX_ATTEMPTS = 5

/** Video edit (agar ho), upload aur reel publish. Har step ka result disk par, taaki retry wahi se chale. */
class ReelUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val ctx = applicationContext
    private val notifications = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val noteId = id.hashCode()

    /** Dobara try karne se theek na hone wali galti. */
    private class Permanent(message: String) : Exception(message)

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground(note(L("Uploading reel…", "Reel upload ho rahi hai…"), true))

    override suspend fun doWork(): Result {
        val jobId = inputData.getString("id") ?: return Result.failure()
        val folder = ReelUploader.dir(ctx, jobId)
        val jobFile = File(folder, "job.json")
        if (!jobFile.exists()) return Result.failure()
        return try {
            // Android 12+ par background se foreground mana ho sakta hai; tab bhi upload chalega
            runCatching { setForeground(getForegroundInfo()) }
            publish(jobId, folder, jobFile)
            folder.deleteRecursively()
            done(L("Reel published", "Reel publish ho gayi"))
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            if (e !is Permanent && runAttemptCount < MAX_ATTEMPTS) {
                Result.retry()
            } else {
                done("Reel upload fail: ${e.message ?: "unknown error"}")
                Result.failure()
            }
        }
    }

    private suspend fun publish(jobId: String, folder: File, jobFile: File) {
        val job = JSONObject(jobFile.readText())
        val uid = job.getString("uid")
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) throw Permanent(L("Sign in with the same account.", "Isi account se login karo."))

        val video = File(folder, "video.mp4")
        if (job.getBoolean("needsExport") && !video.exists()) {
            val edit = ReelUploader.pendingEdits[jobId]
                ?: throw Permanent(L("Editing stopped because the app was closed. Publish again from the draft.", "App band hone se edit ruk gayi. Draft se dobara publish karo."))
            var last = -1
            val out = ReelExporter(ctx).export(edit) { pct ->
                if (pct != last) {
                    last = pct
                    notifications.notify(noteId, note(L("Editing video… $pct%", "Video edit ho rahi hai… $pct%"), true))
                }
            }.getOrElse { throw Permanent("Export: ${it.message ?: "unknown error"}") }
            if (!out.renameTo(video)) {
                out.copyTo(video, overwrite = true)
                out.delete()
            }
            ReelUploader.pendingEdits.remove(jobId)
        }

        notifications.notify(noteId, note(L("Uploading reel…", "Reel upload ho rahi hai…"), true))
        val media = MediaUploadRepository(ctx)
        media.refreshConfig()
        if (!job.has("videoUrl")) {
            if (seconds(video) > MediaUploadRepository.MAX_REEL_SECONDS + 0.5) {
                throw Permanent(L("A reel can be at most ${MediaUploadRepository.MAX_REEL_SECONDS} seconds.", "Reel max ${MediaUploadRepository.MAX_REEL_SECONDS} sec ki ho sakti hai."))
            }
            job.put("videoUrl", media.uploadVideoUri(Uri.fromFile(video)).getOrThrow())
            jobFile.writeText(job.toString())
        }
        if (!job.has("thumbUrl")) {
            val thumb = frame(video, job.optDouble("thumbSec", 0.0))
            job.put("thumbUrl", thumb?.let { media.uploadBitmap(it, true).getOrNull() } ?: "")
            jobFile.writeText(job.toString())
        }

        fun text(key: String): String? = job.optString(key).takeIf { it.isNotBlank() }
        val me = UserProfile(
            id = uid, userId = uid, name = job.optString("name"),
            color = job.optString("color", "#3B4CCA"), photoUrl = text("photo")
        )
        FeedAndContentRepository(ctx).createReel(
            me, job.getString("videoUrl"), text("thumbUrl"), job.optString("caption"),
            text("filterName"), text("overlaySummary"), text("soundName"), text("soundUrl"),
            description = job.optString("description"), reelId = jobId
        ).getOrThrow()

        // Publish ho chuka: aage ki koi galti upload ko fail na kare
        runCatching {
            val social = SocialGraphRepository(ctx)
            val mentions = job.optJSONArray("mentions")
            if (mentions != null) {
                for (i in 0 until mentions.length()) social.sendNotif(mentions.getString(i), me, "mention")
            }
            EconomyRepository().bumpTask(uid, "posted")
            text("draftId")?.let { ReelDraftStore(ctx).delete(it) }
        }
    }

    private suspend fun seconds(file: File): Double = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0
        } catch (_: Exception) {
            0.0
        } finally {
            runCatching { r.release() }
        }
    }

    private suspend fun frame(file: File, sec: Double): Bitmap? = withContext(Dispatchers.IO) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            r.getFrameAtTime((sec.coerceAtLeast(0.0) * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST)
                ?: r.getFrameAtTime(0)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    private fun note(text: String, ongoing: Boolean): Notification {
        if (Build.VERSION.SDK_INT >= 26) {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL, "Uploads", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Filtrom")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .build()
    }

    /** Ongoing notification WorkManager hata deta hai, isliye result alag id par. */
    private fun done(text: String) = notifications.notify(noteId + 1, note(text, false))

    private fun foreground(n: Notification): ForegroundInfo =
        if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(noteId, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(noteId, n)
        }
}
