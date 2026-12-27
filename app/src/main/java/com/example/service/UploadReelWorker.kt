package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.example.data.model.UserProfile
import com.example.data.repository.FeedAndContentRepository
import com.example.data.repository.MediaUploadRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.io.File

/** Reel upload jo app band hone ke baad bhi chalta rehta hai. */
class UploadReelWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private fun notice(text: String, ongoing: Boolean): android.app.Notification {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel("uploads", "Uploads", NotificationManager.IMPORTANCE_LOW))
        }
        return NotificationCompat.Builder(applicationContext, "uploads")
            .setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle(text).setOngoing(ongoing).build()
    }

    private fun show(text: String) = runCatching {
        applicationContext.getSystemService(NotificationManager::class.java).notify(7002, notice(text, false))
    }

    override suspend fun doWork(): Result {
        val video = File(inputData.getString("video") ?: return Result.failure())
        val thumb = inputData.getString("thumb")?.let { File(it) }
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null || uid != inputData.getString("uid") || !video.exists()) return Result.failure()
        runCatching {
            val n = notice("Reel upload ho rahi hai...", true)
            setForeground(
                if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(7001, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                else ForegroundInfo(7001, n)
            )
        }
        return try {
            val me = FirebaseFirestore.getInstance().collection("users").document(uid).get().await()
                .toObject(UserProfile::class.java) ?: error("profile")
            val media = MediaUploadRepository(applicationContext)
            val videoUrl = media.uploadVideoUri(Uri.fromFile(video)).getOrThrow()
            val thumbUrl = thumb?.let { BitmapFactory.decodeFile(it.path) }?.let { media.uploadBitmap(it, true).getOrNull() }
            FeedAndContentRepository(applicationContext).createReel(
                me, videoUrl, thumbUrl, inputData.getString("caption") ?: "", inputData.getString("filter"),
                inputData.getString("overlay"), inputData.getString("sound"), inputData.getString("soundUrl"),
                description = inputData.getString("description") ?: ""
            ).getOrThrow()
            video.delete()
            thumb?.delete()
            show("Reel publish ho gayi!")
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else {
                video.delete()
                thumb?.delete()
                show("Reel upload fail ho gaya. Dobara try karo.")
                Result.failure()
            }
        }
    }
}
