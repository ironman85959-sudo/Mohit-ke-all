package com.example.data.local

import android.content.Context
import android.net.Uri
import java.io.File
import java.net.URL

/** Agli reels pehle se download karke rakhta hai. */
object ReelCache {
    private fun file(c: Context, url: String) = File(File(c.cacheDir, "reels").apply { mkdirs() }, "${url.hashCode()}.mp4")

    /** Cloudinary video ko chhota (720px, H.264) mangwata hai, taaki har phone pe jaldi chale. */
    private fun light(url: String) =
        if ("res.cloudinary.com" in url) url.replace("/video/upload/", "/video/upload/c_limit,w_720,q_auto,vc_h264/") else url

    fun uri(c: Context, url: String): Uri = file(c, url).let { if (it.exists()) Uri.fromFile(it) else Uri.parse(light(url)) }

    fun fetch(c: Context, url: String) {
        val target = file(c, url)
        if (target.exists() || !url.startsWith("http")) return
        val part = File(target.path + ".part")
        runCatching {
            if (System.currentTimeMillis() - part.lastModified() > 600_000) part.delete() // adhoora purana download
            if (!part.createNewFile()) return
            URL(light(url)).openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            part.renameTo(target)
        }
        part.delete()
        target.parentFile?.listFiles()?.sortedByDescending { it.lastModified() }?.drop(12)?.forEach { it.delete() }
    }
}
