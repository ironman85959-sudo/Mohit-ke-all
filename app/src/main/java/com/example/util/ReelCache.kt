package com.example.util

import android.content.Context
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Reels stream hoti hain aur cache banti hai; agli reels ka sirf shuruaati hissa pehle se aata hai. */
object ReelCache {
    private const val MAX_BYTES = 200L * 1024 * 1024
    private const val PREFETCH_BYTES = 1_500_000L

    private var cache: SimpleCache? = null

    @Synchronized
    private fun cache(context: Context): SimpleCache = cache ?: SimpleCache(
        File(context.cacheDir, "reels_v2"),
        LeastRecentlyUsedCacheEvictor(MAX_BYTES),
        StandaloneDatabaseProvider(context.applicationContext)
    ).also {
        cache = it
        File(context.cacheDir, "reels").deleteRecursively() // purana cache
    }

    private fun source(context: Context) = CacheDataSource.Factory()
        .setCache(cache(context.applicationContext))
        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context.applicationContext, DefaultHttpDataSource.Factory()))
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /** Thoda buffer aate hi chalne wala player. */
    fun player(context: Context): ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(source(context)))
        .setLoadControl(
            DefaultLoadControl.Builder().apply {
                if (LowRam.isLow(context)) {
                    setBufferDurationsMs(2_000, 8_000, 500, 1_000)
                    setTargetBufferBytes(8 * 1024 * 1024)
                    setPrioritizeTimeOverSizeThresholds(false)
                } else {
                    setBufferDurationsMs(2_500, 30_000, 500, 1_000)
                }
            }.build()
        )
        .build()

    /** Cloudinary video ko halka (720p) mangao; baaki URL waise hi. */
    fun playUrl(url: String): String =
        if (url.startsWith("https://res.cloudinary.com/") && url.contains("/video/upload/v")) {
            url.replace("/video/upload/v", "/video/upload/q_auto:eco,w_720,c_limit,vc_h264/v")
        } else url

    fun remove(context: Context, url: String) {
        runCatching { cache(context.applicationContext).removeResource(url) }
    }

    suspend fun prefetch(context: Context, url: String) = withContext(Dispatchers.IO) {
        if (!url.startsWith("http")) return@withContext
        val spec = DataSpec.Builder().setUri(Uri.parse(playUrl(url))).setLength(PREFETCH_BYTES).build()
        try {
            CacheWriter(source(context).createDataSource(), spec, null) { _, _, _ -> ensureActive() }.cache()
        } catch (e: java.io.IOException) {
            // net nahi chala to reel seedha stream ho jayegi
        }
    }
}
