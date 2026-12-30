package com.example.data.upload

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.video.ReelExporter
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Reel upload ki queue: WorkManager chalata hai, studio ya app band ho to bhi. */
object ReelUploader {
    private const val TAG = "reel_upload"
    private const val ID_TAG = "id:"

    data class Status(val active: Int = 0, val failedId: String? = null)

    /** Edit wali request sirf memory me (bitmaps hote hain). Process mar jaye to draft bacha rehta hai. */
    internal val pendingEdits = ConcurrentHashMap<String, ReelExporter.Request>()

    fun dir(context: Context, id: String) = File(context.filesDir, "reel_uploads/$id")

    /** [job] me caption wagaira hota hai. Video private folder me copy hoti hai. */
    suspend fun enqueue(context: Context, job: JSONObject, source: Uri, edit: ReelExporter.Request?) {
        val id = "rl_" + UUID.randomUUID().toString().replace("-", "").take(16)
        val folder = dir(context, id)
        try {
            withContext(Dispatchers.IO) {
                folder.mkdirs()
                if (edit == null) {
                    context.contentResolver.openInputStream(source)?.use { input ->
                        File(folder, "video.mp4").outputStream().use { input.copyTo(it) }
                    } ?: throw IllegalStateException("Could not open selected video.")
                } else {
                    pendingEdits[id] = edit
                }
                job.put("needsExport", edit != null)
                File(folder, "job.json").writeText(job.toString())
            }
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            folder.deleteRecursively()
            pendingEdits.remove(id)
            throw e
        }
        start(context, id)
    }

    fun start(context: Context, id: String) {
        val request = OneTimeWorkRequestBuilder<ReelUploadWorker>()
            .setInputData(workDataOf("id" to id))
            .addTag(TAG)
            .addTag(ID_TAG + id)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(id, ExistingWorkPolicy.REPLACE, request)
    }

    fun discard(context: Context, id: String) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(id)
        pendingEdits.remove(id)
        dir(context, id).deleteRecursively()
        wm.pruneWork()
    }

    fun status(context: Context): Flow<Status> =
        WorkManager.getInstance(context).getWorkInfosByTagFlow(TAG).map { list ->
            val failed = list.filter { it.state == WorkInfo.State.FAILED }
                .mapNotNull { info -> info.tags.firstOrNull { it.startsWith(ID_TAG) }?.removePrefix(ID_TAG) }
                .firstOrNull { dir(context, it).exists() }
            Status(list.count { !it.state.isFinished }, failed)
        }
}
