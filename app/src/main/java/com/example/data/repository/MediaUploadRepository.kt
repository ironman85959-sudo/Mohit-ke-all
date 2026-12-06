package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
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

    // Public client configuration matching Filtrom storage buckets
    private val supabaseBucketUrl =
        "https://kgdjbenofergrsxhnpro.supabase.co/storage/v1/object/uploads"
    private val supabasePublishableKey =
        "sb_publishable_ptB91aPtkV3mWjf1lqyDCg_X7hJe5M4"
    private val cloudinaryUploadUrl =
        "https://api.cloudinary.com/v1_1/axtvokee/video/upload"
    private val cloudinaryPreset = "Filtrom"

    suspend fun uploadImageUri(uri: Uri, dataSaver: Boolean = false): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val compressed = compressImageUri(uri, dataSaver)
                try {
                    val fileName = "filtrom_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg"
                    val body = compressed.toRequestBody("image/jpeg".toMediaType())
                    val req = Request.Builder()
                        .url("$supabaseBucketUrl/$fileName")
                        .addHeader("apikey", supabasePublishableKey)
                        .addHeader("Authorization", "Bearer $supabasePublishableKey")
                        .addHeader("Content-Type", "image/jpeg")
                        .post(body)
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            return@runCatching "https://kgdjbenofergrsxhnpro.supabase.co/storage/v1/object/public/uploads/$fileName"
                        }
                    }
                } catch (_: Exception) {
                    // Fall back cleanly to compact base64 JPEG data URL below
                }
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
                try {
                    val fileName = "filtrom_story_${System.currentTimeMillis()}_${(100..999).random()}.jpg"
                    val req = Request.Builder()
                        .url("$supabaseBucketUrl/$fileName")
                        .addHeader("apikey", supabasePublishableKey)
                        .addHeader("Authorization", "Bearer $supabasePublishableKey")
                        .addHeader("Content-Type", "image/jpeg")
                        .post(compressed.toRequestBody("image/jpeg".toMediaType()))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            return@runCatching "https://kgdjbenofergrsxhnpro.supabase.co/storage/v1/object/public/uploads/$fileName"
                        }
                    }
                } catch (_: Exception) {
                    // Fall back to base64
                }
                val tiny = ensureUnderBytes(compressed, 120_000)
                "data:image/jpeg;base64,${Base64.encodeToString(tiny, Base64.NO_WRAP)}"
            }
        }

    suspend fun uploadVideoOrAudioFile(file: File, mimeType: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val multipart = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("upload_preset", cloudinaryPreset)
                    .addFormDataPart("file", file.name, file.asRequestBody(mimeType.toMediaType()))
                    .build()
                val req = Request.Builder()
                    .url(cloudinaryUploadUrl)
                    .post(multipart)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Upload failed (${resp.code}): $raw")
                    }
                    val json = JSONObject(raw)
                    json.getString("secure_url")
                }
            }
        }

    suspend fun uploadVideoUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val tempFile = File.createTempFile("filtrom_vid_", ".mp4", context.cacheDir)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Could not open selected video.")
                val multipart = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("upload_preset", cloudinaryPreset)
                    .addFormDataPart(
                        "file",
                        tempFile.name,
                        tempFile.asRequestBody("video/mp4".toMediaType())
                    )
                    .build()
                val req = Request.Builder()
                    .url(cloudinaryUploadUrl)
                    .post(multipart)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Video upload failed (${resp.code})")
                    }
                    JSONObject(raw).getString("secure_url")
                }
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
