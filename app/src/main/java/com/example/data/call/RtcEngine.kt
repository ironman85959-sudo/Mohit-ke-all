package com.example.data.call

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

/** Firestore (same database id as the rest of the app). */
object Fb {
    fun db(ctx: Context): FirebaseFirestore =
        FirebaseFirestore.getInstance(ctx.applicationContext.getString(R.string.firestore_database_id))
}

/** WebRTC factory + shared EGL context. */
object RtcEngine {
    val eglBase: EglBase by lazy { EglBase.create() }
    private var factory: PeerConnectionFactory? = null

    @Synchronized
    fun factory(ctx: Context): PeerConnectionFactory {
        factory?.let { return it }
        val app = ctx.applicationContext
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(app).createInitializationOptions()
        )
        val f = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
        factory = f
        return f
    }
}

/**
 * ICE / TURN config. Firestore `config/calls`:
 * { ice:[{urls:["turn:..."], username:"", credential:""}], meteredHost:"app.metered.live", meteredKey:"..." }
 * Credentials ab app/web ke code me nahi, Firestore me rehte hain (rotate karna ho to sirf yahan badlo).
 */
object IceConfig {
    private var cached: List<PeerConnection.IceServer>? = null
    private var cachedAt = 0L
    var lastInfo: String = "not loaded"
        private set
    private val http by lazy { OkHttpClient() }

    private fun server(urls: List<String>, user: String?, pass: String?): PeerConnection.IceServer {
        val b = PeerConnection.IceServer.builder(urls)
        if (!user.isNullOrBlank()) b.setUsername(user)
        if (!pass.isNullOrBlank()) b.setPassword(pass)
        return b.createIceServer()
    }

    private fun parse(arr: JSONArray, out: MutableList<PeerConnection.IceServer>) {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val u = o.opt("urls")
            val urls = when (u) {
                is String -> listOf(u)
                is JSONArray -> (0 until u.length()).map { u.getString(it) }
                else -> emptyList()
            }
            if (urls.isEmpty()) continue
            out.add(server(urls, o.optString("username"), o.optString("credential")))
        }
    }

    suspend fun load(ctx: Context, force: Boolean = false): List<PeerConnection.IceServer> {
        val now = System.currentTimeMillis()
        cached?.let { if (!force && now - cachedAt < 30 * 60_000L) return it }
        val out = mutableListOf(
            server(
                listOf(
                    "stun:stun.l.google.com:19302",
                    "stun:stun1.l.google.com:19302",
                    "stun:stun.cloudflare.com:3478"
                ), null, null
            )
        )
        try {
            val snap = Fb.db(ctx).collection("config").document("calls").get().await()
            val d = snap.data ?: emptyMap()
            val host = (d["meteredHost"] as? String).orEmpty()
            val key = (d["meteredKey"] as? String).orEmpty()
            if (host.isNotBlank() && key.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val req = Request.Builder()
                            .url("https://$host/api/v1/turn/credentials?apiKey=$key").build()
                        http.newCall(req).execute().use { r ->
                            if (r.isSuccessful) parse(JSONArray(r.body?.string() ?: "[]"), out)
                        }
                    }
                }
            }
            @Suppress("UNCHECKED_CAST")
            val list = d["ice"] as? List<Map<String, Any?>>
            if (list != null && out.size == 1) {
                val arr = JSONArray()
                list.forEach { arr.put(JSONObject(it)) }
                parse(arr, out)
            }
        } catch (_: Exception) {
        }
        val turn = out.count { s -> s.urls.any { it.startsWith("turn") } }
        lastInfo = "${out.size} servers, TURN: ${if (turn > 0) "yes" else "NO (config/calls missing)"}"
        cached = out
        cachedAt = now
        return out
    }
}

/**
 * Local mic + camera. Screen-share mode me: main track "scr0" = screen, facecam (optional) = "cam0".
 * Normal mode me camera track "v0" (pehle jaisa).
 */
class LocalMedia(
    private val ctx: Context,
    val withVideo: Boolean,
    private val small: Boolean,
    private val screenData: Intent? = null,
    private val withCam: Boolean = true
) {
    private val f = RtcEngine.factory(ctx)
    private var audioSource: AudioSource? = null
    var audioTrack: AudioTrack? = null
        private set
    private var videoSource: VideoSource? = null
    var videoTrack: VideoTrack? = null
        private set
    /** Sirf screen-share mode me: facecam ka alag track. */
    var camTrack: VideoTrack? = null
        private set
    private var capturer: VideoCapturer? = null
    private var helper: SurfaceTextureHelper? = null
    private var screenCapturer: VideoCapturer? = null
    private var screenHelper: SurfaceTextureHelper? = null
    private var screenSource: VideoSource? = null
    var front = true
        private set
    val isScreen: Boolean get() = screenData != null
    /** User ne system se screen sharing band kar di. */
    var onScreenStopped: (() -> Unit)? = null

    private fun startCamera(trackId: String): VideoTrack? {
        val en = Camera2Enumerator(ctx)
        val name = en.deviceNames.firstOrNull { en.isFrontFacing(it) } ?: en.deviceNames.firstOrNull() ?: return null
        val cap = en.createCapturer(name, null) ?: return null
        capturer = cap
        helper = SurfaceTextureHelper.create("cap", RtcEngine.eglBase.eglBaseContext)
        videoSource = f.createVideoSource(false)
        cap.initialize(helper, ctx, videoSource!!.capturerObserver)
        if (small) cap.startCapture(480, 360, 24) else cap.startCapture(640, 480, 24)
        return f.createVideoTrack(trackId, videoSource)
    }

    private fun startScreen(): VideoTrack? {
        val data = screenData ?: return null
        val cap = ScreenCapturerAndroid(data, object : MediaProjection.Callback() {
            override fun onStop() { onScreenStopped?.invoke() }
        })
        screenCapturer = cap
        screenHelper = SurfaceTextureHelper.create("scr", RtcEngine.eglBase.eglBaseContext)
        screenSource = f.createVideoSource(true)
        cap.initialize(screenHelper, ctx, screenSource!!.capturerObserver)
        val dm = ctx.resources.displayMetrics
        val w = 720
        var h = (w * dm.heightPixels / dm.widthPixels.toFloat()).toInt()
        h -= h % 2
        cap.startCapture(w, h, 15)
        return f.createVideoTrack("scr0", screenSource)
    }

    fun start() {
        audioSource = f.createAudioSource(MediaConstraints())
        audioTrack = f.createAudioTrack("a0", audioSource)
        if (screenData != null) {
            videoTrack = startScreen()
            if (withCam) camTrack = startCamera("cam0")
            return
        }
        if (!withVideo) return
        videoTrack = startCamera("v0")
    }

    private var swapped = false

    /** Video call me camera ki jagah screen bhejo (same track, renegotiation nahi chahiye). */
    fun swapToScreen(data: Intent): Boolean {
        val src = videoSource ?: return false
        if (swapped || screenData != null) return false
        return try {
            runCatching { capturer?.stopCapture() }
            val cap = ScreenCapturerAndroid(data, object : MediaProjection.Callback() {
                override fun onStop() { onScreenStopped?.invoke() }
            })
            screenHelper = SurfaceTextureHelper.create("scr", RtcEngine.eglBase.eglBaseContext)
            cap.initialize(screenHelper, ctx, src.capturerObserver)
            val dm = ctx.resources.displayMetrics
            val w = 720
            var h = (w * dm.heightPixels / dm.widthPixels.toFloat()).toInt()
            h -= h % 2
            cap.startCapture(w, h, 15)
            screenCapturer = cap
            swapped = true
            videoTrack?.setEnabled(true)
            true
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            runCatching { screenHelper?.dispose() }
            screenHelper = null
            runCatching { if (small) capturer?.startCapture(480, 360, 24) else capturer?.startCapture(640, 480, 24) }
            false
        }
    }

    /** Screen share band, camera wapas. */
    fun swapBackToCamera() {
        if (!swapped) return
        onScreenStopped = null
        runCatching { screenCapturer?.stopCapture() }
        runCatching { screenCapturer?.dispose() }
        runCatching { screenHelper?.dispose() }
        screenCapturer = null
        screenHelper = null
        swapped = false
        runCatching { if (small) capturer?.startCapture(480, 360, 24) else capturer?.startCapture(640, 480, 24) }
    }

    fun setMic(on: Boolean) { audioTrack?.setEnabled(on) }
    fun setCam(on: Boolean) { (if (screenData != null) camTrack else videoTrack)?.setEnabled(on) }

    fun flip(done: (Boolean) -> Unit) {
        (capturer as? CameraVideoCapturer)?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) { front = isFront; done(isFront) }
            override fun onCameraSwitchError(err: String?) {}
        })
    }

    fun stop() {
        onScreenStopped = null
        runCatching { screenCapturer?.stopCapture() }
        runCatching { screenCapturer?.dispose() }
        runCatching { screenHelper?.dispose() }
        runCatching { (capturer)?.stopCapture() }
        runCatching { capturer?.dispose() }
        runCatching { helper?.dispose() }
        runCatching { camTrack?.dispose() }
        runCatching { videoTrack?.dispose() }
        runCatching { screenSource?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { audioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        capturer = null; helper = null; videoTrack = null; videoSource = null; audioTrack = null; audioSource = null
        screenCapturer = null; screenHelper = null; screenSource = null; camTrack = null
    }
}
