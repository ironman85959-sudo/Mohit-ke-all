package com.example.data.call

import com.example.util.L
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.ContextCompat
import com.example.data.model.GroupChat
import com.example.data.model.UserProfile
import com.example.data.repository.ChatRepository
import com.example.service.CallForegroundService
import com.example.service.CallNotifications
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.messaging.FirebaseMessaging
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

data class Person(val uid: String, val name: String, val color: String, val photo: String?)
data class IncomingCall(val id: String, val host: String, val kind: String, val gid: String, val title: String)
data class PeerUi(
    val uid: String,
    val state: String = "new",
    val mic: Boolean = true,
    val cam: Boolean = true,
    val video: VideoTrack? = null
)

data class ActiveCall(
    val id: String,
    val kind: String,
    val title: String,
    val group: Boolean,
    val connected: Boolean,
    val startMs: Long,
    val mic: Boolean,
    val cam: Boolean,
    val speaker: Boolean,
    val front: Boolean,
    val peers: List<PeerUi>,
    val joinedCount: Int,
    val amHost: Boolean,
    val ringing: Boolean,
    val sharing: Boolean = false
)

fun mmss(sec: Long): String = "%d:%02d".format(sec / 60, sec % 60)

/**
 * Web ke callStart / callJoin / callEnd ka Android port. Firestore schema same:
 * calls/{id} { host, kind(audio|video), gid, members, joined, ring, status, time } + calls/{id}/sig
 * groups/{gid}.call = { id, kind, host, t }
 */
object CallManager {
    private lateinit var app: Context
    private lateinit var db: FirebaseFirestore
    private var uid: String? = null
    private var listener: ListenerRegistration? = null
    private var authHooked = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _incoming = MutableStateFlow<IncomingCall?>(null)
    val incoming: StateFlow<IncomingCall?> = _incoming.asStateFlow()
    private val _active = MutableStateFlow<ActiveCall?>(null)
    val active: StateFlow<ActiveCall?> = _active.asStateFlow()
    private val _localVideo = MutableStateFlow<VideoTrack?>(null)
    val localVideo: StateFlow<VideoTrack?> = _localVideo.asStateFlow()
    private val _people = MutableStateFlow<Map<String, Person>>(emptyMap())
    val people: StateFlow<Map<String, Person>> = _people.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    val pendingAccept = MutableStateFlow<String?>(null)
    @Volatile var appVisible = false

    val myUid: String? get() = uid
    val busy: Boolean get() = _active.value != null || _incoming.value != null

    private class Session(
        val id: String, val ref: DocumentReference, val kind: String, val gid: String,
        val host: String, val title: String, val group: Boolean, val members: List<String>
    ) {
        var joined: Set<String> = emptySet()
        var live = false
        var t0 = 0L
        var mic = true
        var cam = true
        var speaker = false
        var front = true
        var ended = false
        var ringing = false
        var sharing = false
        val peers = HashMap<String, PeerUi>()
        var mesh: PeerMesh? = null
        var local: LocalMedia? = null
        var reg: ListenerRegistration? = null
        var timeout: Job? = null
    }

    private var session: Session? = null
    private var ringPlayer: MediaPlayer? = null
    private var tone: ToneGenerator? = null

    // ---------------- attach / detach ----------------
    fun attach(context: Context, userId: String) {
        app = context.applicationContext
        db = Fb.db(app)
        if (uid == userId && listener != null) return
        listener?.remove()
        uid = userId
        listener = db.collection("calls").whereArrayContains("ring", userId)
            .addSnapshotListener { sn, _ -> if (sn != null) handleCalls(sn) }
        if (!authHooked) {
            authHooked = true
            FirebaseAuth.getInstance().addAuthStateListener { a ->
                if (a.currentUser == null) detach()
            }
        }
        registerFcm(userId)
    }

    private fun detach() {
        session?.let { end("ended") }
        listener?.remove(); listener = null
        uid = null
        clearIncoming()
    }

    private fun registerFcm(userId: String) {
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { t -> saveToken(app, userId, t) }
        }
    }

    fun saveToken(ctx: Context, userId: String, token: String) {
        Fb.db(ctx).collection("fcm").document(userId)
            .set(mapOf("tokens" to FieldValue.arrayUnion(token), "at" to System.currentTimeMillis()),
                com.google.firebase.firestore.SetOptions.merge())
    }

    // ---------------- people cache ----------------
    fun ensurePeople(uids: Collection<String>) {
        uids.filter { it.isNotBlank() && it !in _people.value }.forEach { u ->
            scope.launch {
                runCatching {
                    val d = db.collection("users").document(u).get().await()
                    val p = Person(
                        u, d.getString("name") ?: "user", d.getString("color") ?: "#3B4CCA",
                        d.getString("photoUrl")?.takeIf { it.isNotBlank() } ?: d.getString("photo")
                    )
                    _people.value = _people.value + (u to p)
                }
            }
        }
    }

    private suspend fun nameOf(u: String): String {
        _people.value[u]?.let { return it.name }
        return runCatching { db.collection("users").document(u).get().await().getString("name") }.getOrNull() ?: "user"
    }

    private suspend fun titleFor(gid: String, members: List<String>, host: String): String {
        val me = uid ?: ""
        if (gid.isNotEmpty()) {
            val n = runCatching { db.collection("groups").document(gid).get().await().getString("name") }.getOrNull()
            return n?.takeIf { it.isNotBlank() } ?: "Group call"
        }
        return nameOf(members.firstOrNull { it != me } ?: host)
    }

    // ---------------- incoming ----------------
    private fun handleCalls(sn: QuerySnapshot) {
        val me = uid ?: return
        val now = System.currentTimeMillis()
        val list = sn.documents.filter { d ->
            val host = d.getString("host") ?: return@filter false
            val ring = (d.get("ring") as? List<*>)?.map { it.toString() } ?: emptyList()
            val t = d.getTimestamp("time")?.toDate()?.time ?: now
            host != me && me in ring && now - t < 60_000
        }
        val c = list.firstOrNull()
        val cur = _incoming.value
        if (c != null && _active.value == null && !LiveManager.busy && cur?.id != c.id) {
            onIncoming(c)
        } else if (cur != null && list.none { it.id == cur.id }) {
            clearIncoming()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun onIncoming(d: DocumentSnapshot) {
        val id = d.id
        val host = d.getString("host") ?: return
        val kind = d.getString("kind") ?: "audio"
        val gid = d.getString("gid") ?: ""
        val members = (d.get("members") as? List<*>)?.map { it.toString() } ?: emptyList()
        scope.launch {
            val title = titleFor(gid, members, host)
            if (_active.value != null || _incoming.value?.id == id) return@launch
            _incoming.value = IncomingCall(id, host, kind, gid, title)
            ensurePeople(listOf(host))
            if (appVisible) { CallNotifications.cancelIncoming(app, id); startRingtone() } else CallNotifications.showIncoming(app, id, title, kind)
            // 45s ke baad apne aap hat jaye
            launch { delay(45_000); if (_incoming.value?.id == id) clearIncoming() }
        }
    }

    private fun clearIncoming() {
        val c = _incoming.value
        _incoming.value = null
        stopRing()
        if (c != null) CallNotifications.cancelIncoming(app, c.id)
    }

    fun decline(id: String) {
        val me = uid ?: return
        if (_incoming.value?.id == id) clearIncoming()
        CallNotifications.cancelIncoming(app, id)
        db.collection("calls").document(id).update("ring", FieldValue.arrayRemove(me))
    }

    // ---------------- ringtone ----------------
    private fun startRingtone() {
        stopRing()
        runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            mp.setDataSource(app, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
            mp.isLooping = true
            mp.prepare()
            mp.start()
            ringPlayer = mp
        }
        runCatching {
            val v = app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            val pat = longArrayOf(0, 600, 400, 600, 1200)
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pat, 0))
            else @Suppress("DEPRECATION") v.vibrate(pat, 0)
        }
    }

    private fun startRingback() {
        runCatching {
            tone = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80).also { it.startTone(ToneGenerator.TONE_SUP_RINGTONE) }
        }
    }

    private fun stopRing() {
        runCatching { ringPlayer?.stop(); ringPlayer?.release() }
        ringPlayer = null
        runCatching { tone?.stopTone(); tone?.release() }
        tone = null
        runCatching { (app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel() }
    }

    // ---------------- start / join ----------------
    private fun precheck(kind: String, joiningId: String? = null): String? {
        if (uid == null) return "Please sign in first."
        // Jis incoming call ko hum uthane ja rahe hain, wo "busy" nahi maani jayegi
        val otherIncoming = _incoming.value?.let { it.id != joiningId } ?: false
        if (_active.value != null || otherIncoming || LiveManager.busy) return "You are already in a call or live."
        if (FirebaseAuth.getInstance().currentUser?.isEmailVerified != true) return "Verify your email first."
        fun has(p: String) = ContextCompat.checkSelfPermission(app, p) == PackageManager.PERMISSION_GRANTED
        if (!has(Manifest.permission.RECORD_AUDIO)) return "Allow microphone permission."
        if (kind == "video" && !has(Manifest.permission.CAMERA)) return "Allow camera permission."
        return null
    }

    /** Returns error text, ya null agar sab theek. */
    suspend fun start(kind: String, members: List<String>, gid: String, title: String): String? {
        if (com.example.util.AppControl.blocked("calls")) return com.example.util.AppControl.PAUSED
        val me = uid ?: return "Please sign in first."
        precheck(kind)?.let { return it }
        val all = (members + me).distinct().take(12)
        return try {
            for (peer in all.filter { it != me }) {
                if (com.example.data.repository.MinorGuard.blocked(me, peer)) return com.example.data.repository.MinorGuard.MESSAGE
            }
            val ref = db.collection("calls").document()
            val ring = all.filter { it != me }
            ref.set(
                mapOf(
                    "host" to me, "kind" to kind, "gid" to gid, "members" to all,
                    "joined" to listOf(me), "ring" to ring, "status" to "ringing",
                    "time" to FieldValue.serverTimestamp()
                )
            ).await()
            if (gid.isNotEmpty()) {
                db.collection("groups").document(gid).update(
                    mapOf(
                        "call" to mapOf("id" to ref.id, "kind" to kind, "host" to me, "t" to System.currentTimeMillis()),
                        "callActive" to true,
                        "callKind" to if (kind == "video") "Video" else "Audio"
                    )
                )
            }
            begin(Session(ref.id, ref, kind, gid, me, title, all.size > 2 || gid.isNotEmpty(), all), setOf(me), true)
            null
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            // begin() beech me fail ho to session atka reh jata tha -> "already in a call"
            if (session != null) end("ended")
            e.message ?: "Could not start the call."
        }
    }

    suspend fun join(id: String): String? {
        val me = uid ?: return "Please sign in first."
        val ref = db.collection("calls").document(id)
        val snap = runCatching { ref.get().await() }.getOrNull()
        if (snap == null || !snap.exists()) { decline(id); return "This call has ended." }
        val kind = snap.getString("kind") ?: "audio"
        precheck(kind, joiningId = id)?.let { return it }
        val joined = (snap.get("joined") as? List<*>)?.map { it.toString() } ?: emptyList()
        val cap = if (kind == "video") 6 else 8
        if (joined.size >= cap && me !in joined) { decline(id); return "This call is full." }
        val gid = snap.getString("gid") ?: ""
        val members = (snap.get("members") as? List<*>)?.map { it.toString() } ?: emptyList()
        val host = snap.getString("host") ?: ""
        val title = _incoming.value?.takeIf { it.id == id }?.title ?: titleFor(gid, members, host)
        if (_incoming.value?.id == id) clearIncoming() else stopRing()
        CallNotifications.cancelIncoming(app, id)
        return try {
            begin(Session(id, ref, kind, gid, host, title, members.size > 2 || gid.isNotEmpty(), members), joined.toSet(), false)
            ref.update(
                mapOf("joined" to FieldValue.arrayUnion(me), "ring" to FieldValue.arrayRemove(me), "status" to "live")
            ).await()
            null
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            end("ended")
            e.message ?: "Could not join."
        }
    }

    private suspend fun begin(s: Session, joined: Set<String>, host: Boolean) {
        val me = uid!!
        session = s
        s.joined = joined
        s.speaker = s.kind == "video"
        CallForegroundService.start(app, s.title, s.kind == "video")
        val lm = LocalMedia(app, s.kind == "video", s.group)
        lm.start()
        s.local = lm
        _localVideo.value = lm.videoTrack
        s.cam = s.kind == "video"
        setAudioMode(true, s.speaker)
        val ice = IceConfig.load(app)
        s.mesh = PeerMesh(
            app, s.ref, me, lm, ice, scope, false, if (s.group) 280_000 else 900_000,
            { other -> me > other },
            object : MeshCallbacks {
                override fun onVideo(uid: String, track: VideoTrack?) {
                    s.peers[uid] = (s.peers[uid] ?: PeerUi(uid)).copy(video = track); publish(s)
                }
                override fun onState(uid: String, state: String) {
                    s.peers[uid] = (s.peers[uid] ?: PeerUi(uid)).copy(state = state); publish(s)
                }
                override fun onPeerState(uid: String, mic: Boolean, cam: Boolean) {
                    s.peers[uid] = (s.peers[uid] ?: PeerUi(uid)).copy(mic = mic, cam = cam); publish(s)
                }
                override fun onLost(uid: String) {
                    s.peers[uid] = (s.peers[uid] ?: PeerUi(uid)).copy(state = "failed"); publish(s)
                }
                override fun localState() = s.mic to s.cam
            }
        )
        ensurePeople(s.members)
        s.reg = s.ref.addSnapshotListener { sn, _ -> if (sn != null) onCallDoc(s, sn, host) }
        if (host) {
            s.ringing = true
            startRingback()
            s.timeout = scope.launch {
                delay(45_000)
                if (s.live || s.ended) return@launch
                if (s.group) { s.ref.update("ring", emptyList<String>()); s.ringing = false; stopRing(); publish(s) }
                else end("noanswer")
            }
        }
        publish(s)
    }

    private fun onCallDoc(s: Session, sn: DocumentSnapshot, host: Boolean) {
        if (session !== s || s.ended) return
        val me = uid ?: return
        if (!sn.exists()) { end("ended"); return }
        val j = (sn.get("joined") as? List<*>)?.map { it.toString() }?.toSet() ?: emptySet()
        val ring = (sn.get("ring") as? List<*>) ?: emptyList<Any>()
        s.joined.forEach { u -> if (u != me && u !in j) { s.mesh?.drop(u); s.peers.remove(u) } }
        s.joined = j
        if (me in j) j.forEach { u ->
            if (u != me && s.mesh?.has(u) == false && me > u) scope.launch { s.mesh?.offer(u) }
        }
        if (!s.live && j.size > 1) {
            s.live = true; s.t0 = System.currentTimeMillis(); s.ringing = false
            stopRing(); s.timeout?.cancel()
        }
        if (s.live && j.size <= 1 && !s.group) { end("ended"); return }
        if (!s.live && !s.group && host && ring.isEmpty() && j.size <= 1) { end("declined"); return }
        publish(s)
    }

    private fun publish(s: Session) {
        if (session !== s || s.ended) return
        val me = uid ?: ""
        val peers = s.joined.filter { it != me }.map { u -> s.peers[u] ?: PeerUi(u) }
        _active.value = ActiveCall(
            s.id, s.kind, s.title, s.group, s.live, s.t0, s.mic, s.cam, s.speaker, s.front,
            peers, s.joined.size, s.host == me, s.ringing, s.sharing
        )
    }

    // ---------------- controls ----------------
    fun toggleMic() {
        val s = session ?: return
        s.mic = !s.mic; s.local?.setMic(s.mic); s.mesh?.broadcastState(); publish(s)
    }

    fun toggleCam() {
        val s = session ?: return
        if (s.kind != "video") return
        s.cam = !s.cam; s.local?.setCam(s.cam); s.mesh?.broadcastState(); publish(s)
    }

    /** Video call me screen share shuru (MediaProjection result Intent chahiye). */
    fun startScreenShare(data: Intent) {
        val s = session ?: return
        if (s.kind != "video" || s.sharing) return
        scope.launch {
            // Android 14+: mediaProjection type ke saath foreground service dobara start
            CallForegroundService.start(app, s.title, true, true)
            delay(700)
            s.local?.onScreenStopped = { scope.launch { stopScreenShare() } }
            if (s.local?.swapToScreen(data) == true) {
                s.sharing = true
                publish(s)
            } else {
                _messages.tryEmit(L("Could not start screen share.", "Screen share shuru nahi ho paya."))
            }
        }
    }

    fun stopScreenShare() {
        val s = session ?: return
        if (!s.sharing) return
        s.local?.swapBackToCamera()
        s.local?.setCam(s.cam)
        s.sharing = false
        CallForegroundService.start(app, s.title, true, false)
        publish(s)
    }

    fun flipCamera() {
        val s = session ?: return
        s.local?.flip { f -> s.front = f; publish(s) }
    }

    fun toggleSpeaker() {
        val s = session ?: return
        s.speaker = !s.speaker; setAudioMode(true, s.speaker); publish(s)
    }

    @Suppress("DEPRECATION")
    private fun setAudioMode(inCall: Boolean, speaker: Boolean) {
        runCatching {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = if (inCall) AudioManager.MODE_IN_COMMUNICATION else AudioManager.MODE_NORMAL
            am.isSpeakerphoneOn = inCall && speaker
        }
    }

    fun endFromNotification() { end("ended") }

    // ---------------- end ----------------
    fun end(why: String = "ended") {
        val s = session ?: return
        if (s.ended) return
        s.ended = true
        scope.launch { teardown(s, why) }
    }

    private suspend fun teardown(s: Session, why: String) {
        val me = uid
        stopRing()
        s.timeout?.cancel()
        s.reg?.remove()
        runCatching { s.mesh?.close() }
        runCatching { s.local?.stop() }
        setAudioMode(false, false)
        CallForegroundService.stop(app)
        session = null
        _active.value = null
        _localVideo.value = null
        if (me == null) return
        val dur = if (s.live) (System.currentTimeMillis() - s.t0) / 1000 else 0L
        val other = s.members.firstOrNull { it != me }
        var last = false
        try {
            db.runTransaction(com.google.firebase.firestore.Transaction.Function<Any?> { t ->
                last = false
                val snap = t.get(s.ref)
                if (snap.exists()) {
                    val j = (snap.get("joined") as? List<*>)?.map { it.toString() }?.filter { it != me } ?: emptyList()
                    if (j.isNotEmpty()) t.update(s.ref, "joined", j) else { t.delete(s.ref); last = true }
                }
                null
            }).await()
            if (last && s.gid.isNotEmpty()) {
                db.collection("groups").document(s.gid)
                    .update(mapOf("call" to FieldValue.delete(), "callActive" to false, "callKind" to FieldValue.delete()))
            }
            val lbl = (if (s.kind == "video") "Video" else "Audio") + " call"
            if (!s.group) {
                if (s.host == me && !s.live && other != null) {
                    sendDm(other, (if (why == "declined") "Declined " else "Missed ") + lbl.lowercase())
                    if (why != "declined") notify(other, "mcall")
                } else if (s.live && last && other != null) {
                    sendDm(other, "$lbl · ${mmss(dur)}")
                }
            } else if (last && s.live && s.gid.isNotEmpty()) {
                sendGroupSystem(s.gid, "Group ${lbl.lowercase()} ended · ${mmss(dur)}")
            }
        } catch (_: Exception) {
        }
        if (why == "noanswer") _messages.tryEmit("No answer.")
        else if (why == "declined") _messages.tryEmit("Call declined.")
    }

    // ---------------- helpers: messages / notifs ----------------
    suspend fun myProfile(): UserProfile {
        val me = uid ?: return UserProfile(userId = "", name = "user")
        val d = runCatching { db.collection("users").document(me).get().await() }.getOrNull()
        val p = d?.toObject(UserProfile::class.java)
        return (p ?: UserProfile(name = d?.getString("name") ?: "user")).copy(userId = me)
    }

    private suspend fun sendDm(peer: String, text: String) {
        runCatching { ChatRepository(app).sendDirectMessage(peer, myProfile(), text) }
    }

    private suspend fun sendGroupSystem(gid: String, text: String) {
        runCatching {
            val g = db.collection("groups").document(gid).get().await().toObject(GroupChat::class.java) ?: return
            ChatRepository(app).sendGroupMessage(g, myProfile(), text, null, true)
        }
    }

    /** Notification doc (Android schema, jaise baaki notifs). */
    suspend fun notify(to: String, type: String) {
        val me = myProfile()
        if (to == me.userId) return
        runCatching {
            db.collection("notifs").document("ntf_" + java.util.UUID.randomUUID().toString().replace("-", "").take(16)).set(
                mapOf(
                    "toUserId" to to, "fromUserId" to me.userId,
                    "fromName" to me.name.ifBlank { "user" }.take(40),
                    "fromColor" to me.color.ifBlank { "#3B4CCA" },
                    "type" to type, "status" to "info", "seen" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }
}
