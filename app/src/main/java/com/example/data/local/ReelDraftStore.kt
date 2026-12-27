package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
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
        val savedAt: Long,
        /** D3d: poora edit state (JSON file) save hai ya nahi. Purane drafts me false. */
        val hasState: Boolean = false,
        val description: String = ""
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
                    savedAt = o.optLong("savedAt"),
                    hasState = File(dir, "${o.getString("id")}.json").exists(),
                    description = o.optString("description")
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
        trimEndSec: Float,
        stateJson: String? = null,
        layerBitmaps: Map<Long, Bitmap> = emptyMap(),
        description: String = ""
    ): Draft {
        val id = existingId ?: "d${System.currentTimeMillis()}"
        val target = File(dir, "$id.mp4")
        val isOwnFile = videoUri.scheme == "file" && videoUri.path == target.absolutePath
        if (!isOwnFile) {
            context.contentResolver.openInputStream(videoUri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            } ?: throw IllegalStateException("Could not read video for draft.")
        }
        if (stateJson != null) {
            File(dir, "$id.json").writeText(stateJson)
            clearLayerFiles(id)
            layerBitmaps.forEach { (layerId, bmp) ->
                File(dir, "${id}_l$layerId.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        val draft = Draft(
            id, target.absolutePath, caption, filterName, overlayText,
            soundName, soundUrl, speedLabel, trimEndSec, System.currentTimeMillis(),
            hasState = File(dir, "$id.json").exists(),
            description = description
        )
        val all = list().filter { it.id != id } + draft
        persist(all)
        return draft
    }

    /** Draft ka poora edit state (JSON) ya null. */
    fun readState(id: String): String? =
        File(dir, "$id.json").takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }

    /** Draft ke image layer (watermark) ki PNG file. */
    fun layerFile(id: String, layerId: Long): File = File(dir, "${id}_l$layerId.png")

    private fun clearLayerFiles(id: String) {
        dir.listFiles()?.filter { it.name.startsWith("${id}_l") && it.name.endsWith(".png") }?.forEach { it.delete() }
    }

    fun delete(id: String) {
        File(dir, "$id.mp4").delete()
        File(dir, "$id.json").delete()
        clearLayerFiles(id)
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
                    .put("description", it.description)
            )
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }
}
