package com.example.util

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Agli reels pehle se download karke rakhta hai, taaki swipe karte hi chal jayen. */
object ReelCache {
    private const val MAX_BYTES = 200L * 1024 * 1024
    private const val MAX_ONE = 40L * 1024 * 1024

    private fun dir(context: Context) = File(context.cacheDir, "reels").apply { mkdirs() }
    private fun file(context: Context, url: String) = File(dir(context), "${url.hashCode()}_${url.length}.mp4")

    /** Poori download ho chuki file, warna null. */
    fun cached(context: Context, url: String): File? = file(context, url).takeIf { it.length() > 0 }

    fun remove(context: Context, url: String) {
        file(context, url).delete()
    }

    suspend fun prefetch(context: Context, url: String) = withContext(Dispatchers.IO) {
        if (!url.startsWith("http") || cached(context, url) != null) return@withContext
        val target = file(context, url)
        val part = File.createTempFile("reel", ".part", dir(context))
        var connection: HttpURLConnection? = null
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            connection = c
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            if (c.responseCode != 200 || c.contentLengthLong > MAX_ONE) return@withContext
            var total = 0L
            c.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_ONE) return@withContext
                        output.write(buffer, 0, n)
                    }
                }
            }
            if (c.contentLengthLong < 0 || total == c.contentLengthLong) part.renameTo(target)
            trim(context)
        } catch (e: java.io.IOException) {
            // net nahi chala to reel seedha stream ho jayegi
        } finally {
            part.delete()
            connection?.disconnect()
        }
    }

    private fun trim(context: Context) {
        val files = dir(context).listFiles()?.filter { it.name.endsWith(".mp4") }?.sortedByDescending { it.lastModified() } ?: return
        var sum = 0L
        files.forEach { sum += it.length(); if (sum > MAX_BYTES) it.delete() }
    }
}
