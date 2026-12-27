package com.example.data.local

import android.content.Context
import android.net.Uri
import java.io.File
import java.net.URL

/** Agli reels pehle se download karke rakhta hai. */
object ReelCache {
    private fun file(c: Context, url: String) = File(File(c.cacheDir, "reels").apply { mkdirs() }, "${url.hashCode()}.mp4")

    fun uri(c: Context, url: String): Uri = file(c, url).let { if (it.exists()) Uri.fromFile(it) else Uri.parse(url) }

    fun fetch(c: Context, url: String) {
        val target = file(c, url)
        if (target.exists() || !url.startsWith("http")) return
        val part = File(target.path + ".part")
        runCatching {
            if (System.currentTimeMillis() - part.lastModified() > 600_000) part.delete() // adhoora purana download
            if (!part.createNewFile()) return
            URL(url).openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            part.renameTo(target)
        }
        part.delete()
        target.parentFile?.listFiles()?.sortedByDescending { it.lastModified() }?.drop(12)?.forEach { it.delete() }
    }
}
