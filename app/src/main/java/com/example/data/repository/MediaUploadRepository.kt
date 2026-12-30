package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.util.Base64
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

class MediaUploadRepository(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    data class SupaProject(val name: String, val url: String, val key: String, val bucket: String)
    data class CldAccount(val name: String, val cloud: String, val preset: String)
    data class StorageConfig(
        val projects: List<SupaProject>,
        val active: Int,
        val cld: List<CldAccount>,
        val cactive: Int,
        val soundsUrl: String? = null
    )
    data class SoundItem(val name: String, val artist: String, val url: String)

    private val defaultSupa = SupaProject(
        "Main",
        "https://kgdjbenofergrsxhnpro.supabase.co",
        "sb_publishable_ptB91aPtkV3mWjf1lqyDCg_X7hJe5M4",
        "uploads"
    )
    private val defaultCld = CldAccount("Main", "axtvokee", "Filtrom")

    private val _config = MutableStateFlow(StorageConfig(listOf(defaultSupa), 0, listOf(defaultCld), 0))
    val config: StateFlow<StorageConfig> = _config.asStateFlow()

    private val configRef get() = FirebaseFirestore.getInstance().collection("config").document("storage")

    init {
        // Web jaisa hi: config/storage { projects, active, cld, cactive }
        runCatching {
            configRef.addSnapshotListener { d, _ ->
                if (d != null && d.exists()) applyConfig(d)
            }
        }
    }

    /** Background upload ke liye: listener ka intezaar kiye bina config lao. */
    suspend fun refreshConfig() {
        runCatching {
            val d = configRef.get().await()
            if (d.exists()) applyConfig(d)
        }
    }

    private fun applyConfig(d: com.google.firebase.firestore.DocumentSnapshot) {
        @Suppress("UNCHECKED_CAST")
        val ps = (d.get("projects") as? List<Map<String, Any?>>).orEmpty().mapNotNull {
            val url = (it["url"] as? String)?.trimEnd('/') ?: return@mapNotNull null
            val key = it["key"] as? String ?: return@mapNotNull null
            SupaProject(it["name"] as? String ?: "Project", url, key, it["bucket"] as? String ?: "uploads")
        }.ifEmpty { listOf(defaultSupa) }
        @Suppress("UNCHECKED_CAST")
        val cs = (d.get("cld") as? List<Map<String, Any?>>).orEmpty().mapNotNull {
            val cloud = it["cloud"] as? String ?: return@mapNotNull null
            CldAccount(it["name"] as? String ?: "Account", cloud, it["preset"] as? String ?: "Filtrom")
        }.ifEmpty { listOf(defaultCld) }
        val a = ((d.getLong("active") ?: 0L).toInt()).coerceIn(0, ps.size - 1)
        val ca = ((d.getLong("cactive") ?: 0L).toInt()).coerceIn(0, cs.size - 1)
        _config.value = StorageConfig(ps, a, cs, ca, d.getString("soundsUrl")?.takeIf { it.isNotBlank() })
    }

    // Admin: Supabase projects save / switch
    suspend fun saveSupabase(list: List<SupaProject>, active: Int) {
        configRef.set(
            mapOf(
                "projects" to list.map { mapOf("name" to it.name, "url" to it.url, "key" to it.key, "bucket" to it.bucket) },
                "active" to active
            ),
            SetOptions.merge()
        ).await()
    }

    // Admin: Cloudinary accounts save / switch
    suspend fun saveCloudinary(list: List<CldAccount>, active: Int) {
        configRef.set(
            mapOf(
                "cld" to list.map { mapOf("name" to it.name, "cloud" to it.cloud, "preset" to it.preset) },
                "cactive" to active
            ),
            SetOptions.merge()
        ).await()
    }

    // Admin: sounds.json ka link (khali chhodo to active Supabase bucket ka sounds.json use hota hai)
    suspend fun saveSoundsUrl(url: String) {
        configRef.set(mapOf("soundsUrl" to url.trim()), SetOptions.merge()).await()
    }

    @Volatile private var soundsCache: List<SoundItem>? = null

    // Web jaisa sounds.json: [{name, artist, url | file}]
    suspend fun loadSounds(force: Boolean = false): List<SoundItem> = withContext(Dispatchers.IO) {
        if (!force) soundsCache?.let { return@withContext it }
        val c = _config.value
        val candidates = buildList {
            c.soundsUrl?.let { add(it) }
            rotated(c.projects, c.active).forEach {
                add("${it.url}/storage/v1/object/public/${it.bucket}/sounds.json")
                add("${it.url}/storage/v1/object/public/${it.bucket}/sounds/sounds.json")
            }
        }
        for (u in candidates) {
            try {
                val req = Request.Builder().url(u).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val arr = org.json.JSONArray(resp.body?.string().orEmpty())
                    val base = u.substringBeforeLast('/') + "/"
                    val list = (0 until arr.length()).mapNotNull { i ->
                        val o = arr.optJSONObject(i) ?: return@mapNotNull null
                        val name = o.optString("name")
                        val direct = o.optString("url")
                        val file = o.optString("file")
                        val full = when {
                            direct.isNotBlank() -> direct
                            file.isNotBlank() -> base + Uri.encode(file, "/")
                            else -> return@mapNotNull null
                        }
                        if (name.isBlank()) null else SoundItem(name, o.optString("artist"), full)
                    }
                    soundsCache = list
                    return@withContext list
                }
            } catch (_: Exception) { /* next candidate */ }
        }
        emptyList()
    }

    // active se shuru karke baaki projects par failover
    private fun <T> rotated(list: List<T>, active: Int): List<T> =
        list.indices.map { list[(active + it) % list.size] }

    private fun uploadToSupabase(bytes: ByteArray, fileName: String): String? {
        val c = _config.value
        for (p in rotated(c.projects, c.active)) {
            try {
                val req = Request.Builder()
                    .url("${p.url}/storage/v1/object/${p.bucket}/$fileName")
                    .addHeader("apikey", p.key)
                    .addHeader("Authorization", "Bearer ${p.key}")
                    .addHeader("Content-Type", "image/jpeg")
                    .post(bytes.toRequestBody("image/jpeg".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) return "${p.url}/storage/v1/object/public/${p.bucket}/$fileName"
                }
            } catch (_: Exception) { /* next project */ }
        }
        return null
    }

    private fun uploadToCloudinary(file: File, mimeType: String): String {
        val c = _config.value
        var last: Exception? = null
        for (a in rotated(c.cld, c.cactive)) {
            try {
                val multipart = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("upload_preset", a.preset)
                    .addFormDataPart("file", file.name, file.asRequestBody(mimeType.toMediaType()))
                    .build()
                val req = Request.Builder()
                    .url("https://api.cloudinary.com/v1_1/${a.cloud}/video/upload")
                    .post(multipart)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) return JSONObject(raw).getString("secure_url")
                    last = IllegalStateException("Upload failed (${resp.code})")
                }
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                last = e }
        }
        throw last ?: IllegalStateException("Upload failed")
    }

    companion object {
        const val MAX_REEL_SECONDS = 60
    }

    suspend fun uploadImageUri(uri: Uri, dataSaver: Boolean = false): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val compressed = compressImageUri(uri, dataSaver)
                val fileName = "filtrom_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg"
                uploadToSupabase(compressed, fileName)?.let { return@runCatching it }
                val tiny = ensureUnderBytes(compressed, 120_000)
                "data:image/jpeg;base64,${Base64.encodeToString(tiny, Base64.NO_WRAP)}"
            }
        }

    suspend fun uploadBitmap(bitmap: Bitmap, dataSaver: Boolean = false): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baos = ByteArrayOutputStream()
                val quality = if (dataSaver) 62 else 80
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                val compressed = ensureUnderBytes(baos.toByteArray(), 180_000)
                val fileName = "filtrom_story_${System.currentTimeMillis()}_${(100..999).random()}.jpg"
                uploadToSupabase(compressed, fileName)?.let { return@runCatching it }
                val tiny = ensureUnderBytes(compressed, 120_000)
                "data:image/jpeg;base64,${Base64.encodeToString(tiny, Base64.NO_WRAP)}"
            }
        }

    suspend fun uploadVideoOrAudioFile(file: File, mimeType: String): Result<String> =
        withContext(Dispatchers.IO) { runCatching { uploadToCloudinary(file, mimeType) } }

    private fun videoDurationSeconds(uri: Uri): Double {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0
        } catch (_: Exception) {
            0.0
        } finally {
            runCatching { r.release() }
        }
    }

    suspend fun uploadVideoUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            // Web jaisa: reel max 60 sec
            if (videoDurationSeconds(uri) > MAX_REEL_SECONDS + 0.5) {
                throw IllegalStateException("Reel can be at most $MAX_REEL_SECONDS seconds.")
            }
            val tempFile = File.createTempFile("filtrom_vid_", ".mp4", context.cacheDir)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Could not open selected video.")
                uploadToCloudinary(tempFile, "video/mp4")
            } finally {
                tempFile.delete()
            }
        }
    }

    private fun compressImageUri(uri: Uri, dataSaver: Boolean): ByteArray {
        val maxDim = if (dataSaver) 720 else 1080
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: throw IllegalStateException("Unable to decode image.")

        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, if (dataSaver) 62 else 80, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun ensureUnderBytes(bytes: ByteArray, limit: Int): ByteArray {
        if (bytes.size <= limit) return bytes
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
        var quality = 70
        var out = bytes
        while (out.size > limit && quality >= 25) {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            out = baos.toByteArray()
            quality -= 15
        }
        bmp.recycle()
        return out
    }
}
