package com.example.data.call

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.service.CallForegroundService
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.webrtc.VideoTrack

data class LiveInfo(
    val host: String, val title: String, val sid: String,
    val viewers: List<String>, val hearts: Long, val beat: Long
)

data class LiveChatMsg(val id: String, val from: String, val text: String, val timeMs: Long)

data class LiveState(
    val host: String,
    val amHost: Boolean,
    val title: String,
    val viewers: Int,
    val hearts: Long,
    val status: String,
    val mic: Boolean,
    val front: Boolean,
    val chat: List<LiveChatMsg>,
    val video: VideoTrack?,
    val cam: VideoTrack? = null,
    val screen: Boolean = false,
    val camOn: Boolean = true
)

/**
 * Web ke liveStart / liveWatch / liveFinish ka port.
 * lives/{hostUid} { host,title,sid,viewers,hearts,time,beat }, lives/{hostUid}/chat, lives/{hostUid}/sig
 */
object LiveManager {
    private const val MAXV = 8
    private lateinit var app: Context
    private lateinit var db: FirebaseFirestore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _lives = MutableStateFlow<List<LiveInfo>>(emptyList())
    val lives: StateFlow<List<LiveInfo>> = _lives.asStateFlow()
    private val _state = MutableStateFlow<LiveState?>(null)
    val state: StateFlow<LiveState?> = _state.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    private val _heartBurst = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    val heartBurst: SharedFlow<Int> = _heartBurst.asSharedFlow()

    val busy: Boolean get() = _state.value != null
    private var listReg: ListenerRegistration? = null
    private var uid: String? = null

    private class Sess(val host: String, val ref: DocumentReference, val amHost: Boolean, var sid: String) {
        var ended = false
        var title = ""
        var viewers: List<String> = emptyList()
        var hearts: Long? = null
        var status = ""
        var mic = true
        var front = true
        var chat: List<LiveChatMsg> = emptyList()
        var video: VideoTrack? = null
        var cam: VideoTrack? = null
        var screen = false
        var camOn = true
        var mesh: PeerMesh? = null
        var local: LocalMedia? = null
        var reg: ListenerRegistration? = null
        var chatReg: ListenerRegistration? = null
        var beat: Job? = null
        var check: Job? = null
        var lastDoc: LiveInfo? = null
        var lastHeart = 0L
    }

    private var sess: Sess? = null

    fun fresh(l: LiveInfo?) = l != null && l.beat > 0 && System.currentTimeMillis() - l.beat < 120_000

    fun attach(context: Context, userId: String) {
        app = context.applicationContext
        db = Fb.db(app)
        if (uid == userId && listReg != null) return
        listReg?.remove()
        uid = userId
        listReg = db.collection("lives").orderBy("time", Query.Direction.DESCENDING).limit(30)
            .addSnapshotListener { sn, _ ->
                if (sn == null) return@addSnapshotListener
                _lives.value = sn.documents.map { d ->
                    LiveInfo(
                        d.getString("host") ?: d.id, d.getString("title") ?: "", d.getString("sid") ?: "",
                        (d.get("viewers") as? List<*>)?.map { it.toString() } ?: emptyList(),
                        d.getLong("hearts") ?: 0L, d.getLong("beat") ?: 0L
                    )
                }
                CallManager.ensurePeople(_lives.value.map { it.host })
            }
        FirebaseAuth.getInstance().addAuthStateListener { if (it.currentUser == null) finish("end") }
    }

    private fun has(p: String) = ContextCompat.checkSelfPermission(app, p) == PackageManager.PERMISSION_GRANTED

    /** followers: unko 'glive' notif jayegi. Returns error ya null. */
    suspend fun start(
        title: String,
        followers: List<String>,
        screenData: Intent? = null,
        withCam: Boolean = true
    ): String? {
        if (com.example.util.AppControl.blocked("live")) return com.example.util.AppControl.PAUSED
        val me = uid ?: return "Please sign in first."
        if (busy || CallManager.busy) return "Finish your current call or live first."
        if (FirebaseAuth.getInstance().currentUser?.isEmailVerified != true) return "Verify your email first."
        val needCam = screenData == null || withCam
        if (!has(Manifest.permission.RECORD_AUDIO) || (needCam && !has(Manifest.permission.CAMERA))) {
            return if (needCam) "Allow camera and microphone permission." else "Allow microphone permission."
        }
        return try {
            val ref = db.collection("lives").document(me)
            val sid = System.currentTimeMillis().toString(36) + (1000..9999).random()
            ref.set(
                mapOf(
                    "host" to me, "title" to title.trim().take(60), "sid" to sid, "viewers" to emptyList<String>(),
                    "hearts" to 0, "time" to FieldValue.serverTimestamp(), "beat" to System.currentTimeMillis()
                )
            ).await()
            begin(Sess(me, ref, true, sid), screenData, withCam)
            followers.take(30).forEach { f -> scope.launch { CallManager.notify(f, "glive") } }
            null
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            e.message ?: "Could not go live."
        }
    }

    suspend fun watch(host: String): String? {
        val me = uid ?: return "Please sign in first."
        if (busy || CallManager.busy) return "Finish your current call or live first."
        val ref = db.collection("lives").document(host)
        val d = runCatching { ref.get().await() }.getOrNull()
        val info = d?.takeIf { it.exists() }?.let {
            LiveInfo(
                host, it.getString("title") ?: "", it.getString("sid") ?: "",
                (it.get("viewers") as? List<*>)?.map { v -> v.toString() } ?: emptyList(),
                it.getLong("hearts") ?: 0L, it.getLong("beat") ?: 0L
            )
        }
        if (!fresh(info)) return "This live has ended."
        if (info!!.viewers.size >= MAXV && me !in info.viewers) return "This live is full right now."
        return try {
            begin(Sess(host, ref, false, info.sid), null, true)
            ref.update("viewers", FieldValue.arrayUnion(me)).await()
            null
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            finish("leave")
            e.message ?: "Could not open the live."
        }
    }

    private suspend fun begin(s: Sess, screenData: Intent?, withCam: Boolean) {
        val me = uid!!
        sess = s
        val screenMode = s.amHost && screenData != null
        s.screen = screenMode
        s.camOn = true
        CallForegroundService.start(app, "Live", s.amHost && (!screenMode || withCam), screenMode)
        if (screenMode) {
            // Android 14+: mediaProjection se pehle foreground service chalu honi chahiye
            var n = 0
            while (!CallForegroundService.active && n < 30) { delay(100); n++ }
        }
        val ice = IceConfig.load(app)
        if (s.amHost) {
            val lm = LocalMedia(app, true, false, screenData, withCam)
            lm.onScreenStopped = { scope.launch { finish("end") } }
            lm.start()
            s.local = lm
            s.status = ""
            s.mesh = PeerMesh(app, s.ref, me, lm, ice, scope, true, if (screenMode) 900_000 else 450_000, { true }, object : MeshCallbacks {})
            s.beat = scope.launch {
                while (true) { delay(25_000); s.ref.update("beat", System.currentTimeMillis()) }
            }
        } else {
            s.status = "Connecting to live…"
            s.mesh = PeerMesh(app, s.ref, me, null, ice, scope, false, 0, { false }, object : MeshCallbacks {
                override fun onVideo(uid: String, track: VideoTrack?) {
                    s.video = track
                    if (track != null) { s.status = ""; s.screen = track.id() == "scr0" }
                    publish(s)
                }
                override fun onCamVideo(uid: String, track: VideoTrack?) { s.cam = track; publish(s) }
                override fun onState(uid: String, state: String) {
                    if (state == "failed") s.status = "Connection failed. Try again." else if (state == "connecting" && s.video == null) s.status = "Connecting to live…"
                    publish(s)
                }
            })
            s.check = scope.launch {
                while (true) { delay(15_000); if (!fresh(s.lastDoc)) { finish("ended"); break } }
            }
        }
        s.reg = s.ref.addSnapshotListener { sn, _ ->
            if (sess !== s || s.ended || sn == null) return@addSnapshotListener
            if (!sn.exists()) { finish("ended"); return@addSnapshotListener }
            s.title = sn.getString("title") ?: ""
            s.viewers = (sn.get("viewers") as? List<*>)?.map { it.toString() } ?: emptyList()
            s.sid = sn.getString("sid") ?: s.sid
            val hr = sn.getLong("hearts") ?: 0L
            s.hearts?.let { prev -> if (hr > prev) _heartBurst.tryEmit(minOf(5L, hr - prev).toInt()) }
            s.hearts = hr
            s.lastDoc = LiveInfo(s.host, s.title, s.sid, s.viewers, hr, sn.getLong("beat") ?: 0L)
            if (s.amHost) {
                val v = s.viewers.toSet()
                s.mesh?.peerIds()?.forEach { if (it !in v) s.mesh?.drop(it) }
                s.viewers.forEach { u ->
                    if (s.mesh?.has(u) == false && (s.mesh?.peerIds()?.size ?: 0) < MAXV) scope.launch { s.mesh?.offer(u) }
                }
            }
            CallManager.ensurePeople(s.viewers + s.host)
            publish(s)
        }
        s.chatReg = s.ref.collection("chat").orderBy("time", Query.Direction.DESCENDING).limit(40)
            .addSnapshotListener { sn, _ ->
                if (sess !== s || sn == null) return@addSnapshotListener
                s.chat = sn.documents.mapNotNull { d ->
                    if (d.getString("s") != s.sid) null
                    else LiveChatMsg(d.id, d.getString("from") ?: "", d.getString("t") ?: "", d.getTimestamp("time")?.toDate()?.time ?: System.currentTimeMillis())
                }.sortedBy { it.timeMs }
                CallManager.ensurePeople(s.chat.map { it.from })
                publish(s)
            }
        publish(s)
    }

    private fun publish(s: Sess) {
        if (sess !== s || s.ended) return
        _state.value = LiveState(
            s.host, s.amHost, s.title, s.viewers.size, s.hearts ?: 0L, s.status, s.mic, s.front,
            s.chat.takeLast(30), if (s.amHost) s.local?.videoTrack else s.video,
            if (s.amHost) s.local?.camTrack else s.cam, s.screen, s.camOn
        )
    }

    fun sendChat(text: String) {
        val s = sess ?: return
        val me = uid ?: return
        val t = text.trim().take(200)
        if (t.isEmpty()) return
        s.ref.collection("chat").add(mapOf("from" to me, "t" to t, "s" to s.sid, "time" to FieldValue.serverTimestamp()))
    }

    fun heart() {
        val s = sess ?: return
        val now = System.currentTimeMillis()
        if (now - s.lastHeart < 450) return
        s.lastHeart = now
        s.ref.update("hearts", FieldValue.increment(1))
    }

    fun toggleMic() {
        val s = sess ?: return
        s.mic = !s.mic; s.local?.setMic(s.mic); publish(s)
    }

    /** Screen-share me facecam on/off (host). */
    fun toggleFacecam() {
        val s = sess ?: return
        s.camOn = !s.camOn; s.local?.setCam(s.camOn); publish(s)
    }

    fun flip() {
        val s = sess ?: return
        s.local?.flip { f -> s.front = f; publish(s) }
    }

    /** why: "end"/"leave" (user ne), "ended" (host ne band kiya). */
    fun finish(why: String) {
        val s = sess ?: return
        if (s.ended) return
        s.ended = true
        s.beat?.cancel(); s.check?.cancel()
        s.reg?.remove(); s.chatReg?.remove()
        runCatching { s.mesh?.close() }
        runCatching { s.local?.stop() }
        CallForegroundService.stop(app)
        sess = null
        _state.value = null
        val me = uid ?: return
        scope.launch {
            runCatching {
                if (s.amHost) {
                    s.ref.delete().await()
                    repeat(4) {
                        val sn = s.ref.collection("chat").limit(300).get().await()
                        if (sn.isEmpty) return@repeat
                        val b = db.batch(); sn.documents.forEach { b.delete(it.reference) }; b.commit().await()
                    }
                    val sg = s.ref.collection("sig").whereEqualTo("from", me).limit(300).get().await()
                    if (!sg.isEmpty) { val b = db.batch(); sg.documents.forEach { b.delete(it.reference) }; b.commit().await() }
                    _messages.tryEmit("Your live has ended.")
                } else {
                    if (why == "leave") s.ref.update("viewers", FieldValue.arrayRemove(me)).await()
                    if (why == "ended") _messages.tryEmit("The live has ended.")
                }
            }
        }
    }
}
