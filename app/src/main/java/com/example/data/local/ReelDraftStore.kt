package com.example.data.local

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Reel Studio drafts: video app ke private folder me copy hota hai, baaki settings SharedPreferences me. */
class ReelDraftStore(private val context: Context) {

    data class Draft(
        val id: String,
        val videoPath: String,
        val caption: String,
        val filterName: String,
        val overlayText: String,
        val soundName: String,
        val soundUrl: String?,
        val speedLabel: String,
        val trimEndSec: Float,
        val savedAt: Long
    )

    private val dir = File(context.filesDir, "reel_drafts").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("reel_drafts", Context.MODE_PRIVATE)

    fun list(): List<Draft> {
        val raw = prefs.getString("items", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val path = o.optString("videoPath")
                if (path.isBlank() || !File(path).exists()) return@mapNotNull null
                Draft(
                    id = o.getString("id"),
                    videoPath = path,
                    caption = o.optString("caption"),
                    filterName = o.optString("filterName", "Normal"),
                    overlayText = o.optString("overlayText"),
                    soundName = o.optString("soundName", "Original Audio"),
                    soundUrl = o.optString("soundUrl").takeIf { it.isNotBlank() },
                    speedLabel = o.optString("speedLabel", "1.0x"),
                    trimEndSec = o.optDouble("trimEndSec", 30.0).toFloat(),
                    savedAt = o.optLong("savedAt")
                )
            }.sortedByDescending { it.savedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Draft save karo (existingId ho to usi ko update karta hai). Background thread par chalao. */
    fun save(
        videoUri: Uri,
        existingId: String?,
        caption: String,
        filterName: String,
        overlayText: String,
        soundName: String,
        soundUrl: String?,
        speedLabel: String,
        trimEndSec: Float
    ): Draft {
        val id = existingId ?: "d${System.currentTimeMillis()}"
        val target = File(dir, "$id.mp4")
        val isOwnFile = videoUri.scheme == "file" && videoUri.path == target.absolutePath
        if (!isOwnFile) {
            context.contentResolver.openInputStream(videoUri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            } ?: throw IllegalStateException("Could not read video for draft.")
        }
        val draft = Draft(
            id, target.absolutePath, caption, filterName, overlayText,
            soundName, soundUrl, speedLabel, trimEndSec, System.currentTimeMillis()
        )
        val all = list().filter { it.id != id } + draft
        persist(all)
        return draft
    }

    fun delete(id: String) {
        File(dir, "$id.mp4").delete()
        persist(list().filter { it.id != id })
    }

    private fun persist(items: List<Draft>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("videoPath", it.videoPath)
                    .put("caption", it.caption)
                    .put("filterName", it.filterName)
                    .put("overlayText", it.overlayText)
                    .put("soundName", it.soundName)
                    .put("soundUrl", it.soundUrl ?: "")
                    .put("speedLabel", it.speedLabel)
                    .put("trimEndSec", it.trimEndSec.toDouble())
                    .put("savedAt", it.savedAt)
            )
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }
}
