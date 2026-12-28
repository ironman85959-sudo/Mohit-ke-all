package com.example.data.repository

import com.example.util.L
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Firestore config/appVersion me likhi nayi APK ko download karke install screen tak le jata hai. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    val force: Boolean,
    val sha256: String
)

object AppUpdater {
    // Sirf apni GitHub repos se update allow (admin account compromise ho to bhi kahin aur ka link nahi chalega)
    const val ALLOWED_PREFIX = "https://github.com/ironman85959-sudo/"
    const val DEFAULT_APK_URL = "https://github.com/ironman85959-sudo/filtrom-download/releases/latest/download/Filtrom.apk"

    private val ref get() = FirebaseFirestore.getInstance().collection("config").document("appVersion")

    fun currentVersionCode(): Int = BuildConfig.VERSION_CODE

    fun isNewer(info: UpdateInfo): Boolean = info.versionCode > BuildConfig.VERSION_CODE

    fun isAllowedUrl(url: String): Boolean = url.startsWith(ALLOWED_PREFIX)

    suspend fun fetch(): UpdateInfo? = try {
        val d = ref.get().await()
        if (!d.exists()) null else UpdateInfo(
            versionCode = (d.getLong("versionCode") ?: 0L).toInt(),
            versionName = d.getString("versionName").orEmpty(),
            apkUrl = d.getString("apkUrl").orEmpty(),
            notes = d.getString("notes").orEmpty(),
            force = d.getBoolean("force") == true,
            sha256 = d.getString("sha256").orEmpty().trim().lowercase()
        )
    } catch (_: Exception) {
        null
    }

    suspend fun save(info: UpdateInfo) {
        ref.set(
            mapOf(
                "versionCode" to info.versionCode,
                "versionName" to info.versionName.trim(),
                "apkUrl" to info.apkUrl.trim(),
                "notes" to info.notes.trim(),
                "force" to info.force,
                "sha256" to info.sha256.trim().lowercase()
            )
        ).await()
    }

    /** APK download (progress 0-100). sha256 diya ho to match na hone par file delete + error. */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val out = File(dir, "Filtrom-${info.versionCode}.apk")
            val client = OkHttpClient.Builder().followRedirects(true).followSslRedirects(true).build()
            client.newCall(Request.Builder().url(info.apkUrl).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException(L("Download failed (code ${resp.code}).", "Download nahi hui (code ${resp.code})."))
                val body = resp.body ?: throw IOException(L("Empty file received.", "Khali file mili."))
                val total = body.contentLength()
                val md = MessageDigest.getInstance("SHA-256")
                body.byteStream().use { input ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            o.write(buf, 0, n)
                            md.update(buf, 0, n)
                            read += n
                            if (total > 0) onProgress((read * 100 / total).toInt())
                        }
                    }
                }
                if (info.sha256.isNotEmpty()) {
                    val hex = md.digest().joinToString("") { "%02x".format(it) }
                    if (hex != info.sha256) {
                        out.delete()
                        throw IOException(L("File SHA-256 did not match. Update stopped.", "File ka SHA-256 match nahi hua. Update roka gaya."))
                    }
                }
            }
            out
        }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
