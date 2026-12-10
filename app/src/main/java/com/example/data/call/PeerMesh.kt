package com.example.data.call

import android.content.Context
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoTrack
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface MeshCallbacks {
    fun onVideo(uid: String, track: VideoTrack?) {}
    fun onCamVideo(uid: String, track: VideoTrack?) {}
    fun onState(uid: String, state: String) {}
    fun onPeerState(uid: String, mic: Boolean, cam: Boolean) {}
    fun onLost(uid: String) {}
    fun localState(): Pair<Boolean, Boolean> = true to true
}

private open class SdpAdapter : SdpObserver {
    override fun onCreateSuccess(p0: SessionDescription?) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(p0: String?) {}
    override fun onSetFailure(p0: String?) {}
}

private open class PcAdapter : PeerConnection.Observer {
    override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
    override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
    override fun onIceConnectionReceivingChange(p0: Boolean) {}
    override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
    override fun onIceCandidate(p0: IceCandidate?) {}
    override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
    override fun onAddStream(p0: MediaStream?) {}
    override fun onRemoveStream(p0: MediaStream?) {}
    override fun onDataChannel(p0: DataChannel?) {}
    override fun onRenegotiationNeeded() {}
    override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
    override fun onTrack(p0: RtpTransceiver?) {}
    override fun onConnectionChange(p0: PeerConnection.PeerConnectionState?) {}
}

/**
 * Web ke `Mesh` class ka port. Signaling: <base>/sig docs {from,to,t,d(JSON string),n,time}.
 * t = offer | answer | ice. Web ke saath same schema, isliye web <-> Android call chalti hai.
 */
class PeerMesh(
    ctx: Context,
    private val base: DocumentReference,
    private val me: String,
    private val local: LocalMedia?,
    private val ice: List<PeerConnection.IceServer>,
    private val scope: CoroutineScope,
    private val noDataChannel: Boolean,
    private val maxBps: Int,
    private val shouldOffer: (String) -> Boolean,
    private val cb: MeshCallbacks
) {
    private val factory = RtcEngine.factory(ctx)
    private var dead = false

    private inner class Peer(val uid: String) {
        lateinit var pc: PeerConnection
        var dc: DataChannel? = null
        var dcOpen = false
        val pending = mutableListOf<IceCandidate>()
        var remoteSet = false
        var tries = 0
        var state = "new"
        var retry: Job? = null
        val lock = Mutex()
    }

    private val peers = HashMap<String, Peer>()
    private val early = HashMap<String, MutableList<IceCandidate>>()
    private var sigReg: ListenerRegistration? = null
    private val sigCol = base.collection("sig")

    init {
        sigReg = sigCol.whereEqualTo("to", me).addSnapshotListener { sn, _ ->
            if (sn == null) return@addSnapshotListener
            val added = sn.documentChanges.filter { it.type == DocumentChange.Type.ADDED }
                .map { it.document }
                .sortedBy { (it.getLong("n") ?: 0L) }
            added.forEach { d ->
                val from = d.getString("from") ?: return@forEach
                val t = d.getString("t") ?: return@forEach
                val data = d.getString("d") ?: "null"
                d.reference.delete()
                scope.launch { onSig(from, t, data) }
            }
        }
    }

    fun has(uid: String) = peers.containsKey(uid)
    fun peerIds(): Set<String> = peers.keys.toSet()

    private fun make(uid: String): Peer {
        drop(uid, true)
        val p = Peer(uid)
        val cfg = PeerConnection.RTCConfiguration(ice).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val obs = object : PcAdapter() {
            override fun onIceCandidate(c: IceCandidate?) {
                c ?: return
                val o = JSONObject()
                    .put("candidate", c.sdp)
                    .put("sdpMid", c.sdpMid)
                    .put("sdpMLineIndex", c.sdpMLineIndex)
                scope.launch { send(uid, "ice", o) }
            }

            override fun onTrack(t: RtpTransceiver?) {
                val tr = t?.receiver?.track()
                if (tr is VideoTrack) scope.launch { if (tr.id() == "cam0") cb.onCamVideo(uid, tr) else cb.onVideo(uid, tr) }
            }

            override fun onDataChannel(ch: DataChannel?) {
                ch ?: return
                scope.launch { attachDc(p, ch) }
            }

            override fun onConnectionChange(s: PeerConnection.PeerConnectionState?) {
                scope.launch { connState(p, s ?: return@launch) }
            }
        }
        p.pc = factory.createPeerConnection(cfg, obs) ?: throw IllegalStateException("PeerConnection failed")
        local?.audioTrack?.let { p.pc.addTrack(it, listOf("s0")) }
        local?.videoTrack?.let { p.pc.addTrack(it, listOf("s0")) }
        local?.camTrack?.let { p.pc.addTrack(it, listOf("s0")) }
        early.remove(uid)?.let { p.pending.addAll(it) }
        peers[uid] = p
        return p
    }

    private fun connState(p: Peer, s: PeerConnection.PeerConnectionState) {
        if (peers[p.uid] !== p) return
        p.state = when (s) {
            PeerConnection.PeerConnectionState.CONNECTED -> "connected"
            PeerConnection.PeerConnectionState.CONNECTING -> "connecting"
            PeerConnection.PeerConnectionState.FAILED -> "failed"
            PeerConnection.PeerConnectionState.DISCONNECTED -> "disconnected"
            PeerConnection.PeerConnectionState.CLOSED -> "closed"
            else -> "new"
        }
        cb.onState(p.uid, p.state)
        if (p.state == "connected") {
            p.retry?.cancel(); p.tries = 0; capBitrate(p)
        }
        if (p.state == "failed" || p.state == "disconnected") {
            p.retry?.cancel()
            p.retry = scope.launch {
                delay(if (p.state == "failed") 400 else 6000)
                if (dead || peers[p.uid] !== p || p.state == "connected") return@launch
                if (p.tries >= 2) { cb.onLost(p.uid); return@launch }
                if (shouldOffer(p.uid)) {
                    val n = p.tries + 1
                    offer(p.uid)
                    peers[p.uid]?.tries = n
                }
            }
        }
    }

    private fun capBitrate(p: Peer) {
        if (maxBps <= 0) return
        runCatching {
            p.pc.senders.forEach { s ->
                if (s.track()?.kind() == "video") {
                    val par = s.parameters
                    par.encodings.forEach { it.maxBitrateBps = maxBps }
                    s.parameters = par
                }
            }
        }
    }

    private fun attachDc(p: Peer, ch: DataChannel) {
        p.dc = ch
        ch.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(l: Long) {}
            override fun onStateChange() {
                if (ch.state() == DataChannel.State.OPEN) {
                    p.dcOpen = true
                    scope.launch { sendState(p) }
                }
            }

            override fun onMessage(b: DataChannel.Buffer?) {
                b ?: return
                val bytes = ByteArray(b.data.remaining())
                b.data.get(bytes)
                runCatching {
                    val o = JSONObject(String(bytes))
                    scope.launch { cb.onPeerState(p.uid, o.optBoolean("mic", true), o.optBoolean("cam", true)) }
                }
            }
        })
    }

    private fun sendState(p: Peer) {
        val (mic, cam) = cb.localState()
        val j = JSONObject().put("mic", mic).put("cam", cam).toString()
        runCatching { p.dc?.send(DataChannel.Buffer(ByteBuffer.wrap(j.toByteArray()), false)) }
    }

    /** mic/cam badla to sabko batao (web data channel 'st'). */
    fun broadcastState() {
        peers.values.forEach { if (it.dcOpen) sendState(it) }
    }

    private fun send(to: String, t: String, d: JSONObject) {
        sigCol.add(
            mapOf(
                "from" to me, "to" to to, "t" to t, "d" to d.toString(),
                "n" to System.currentTimeMillis(), "time" to FieldValue.serverTimestamp()
            )
        )
    }

    suspend fun offer(uid: String) {
        val p = make(uid)
        p.lock.withLock {
            try {
                if (!noDataChannel) attachDc(p, p.pc.createDataChannel("st", DataChannel.Init()))
                val o = createOffer(p.pc)
                setLocal(p.pc, o)
                send(uid, "offer", JSONObject().put("type", "offer").put("sdp", o.description))
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun onSig(from: String, t: String, data: String) {
        if (dead) return
        val d = runCatching { JSONObject(data) }.getOrNull() ?: return
        when (t) {
            "offer" -> {
                val p = make(from)
                p.lock.withLock {
                    try {
                        setRemote(p.pc, SessionDescription(SessionDescription.Type.OFFER, d.optString("sdp")))
                        p.remoteSet = true
                        flush(p)
                        val a = createAnswer(p.pc)
                        setLocal(p.pc, a)
                        send(from, "answer", JSONObject().put("type", "answer").put("sdp", a.description))
                    } catch (_: Exception) {
                    }
                }
            }
            "answer" -> {
                val p = peers[from] ?: return
                p.lock.withLock {
                    try {
                        setRemote(p.pc, SessionDescription(SessionDescription.Type.ANSWER, d.optString("sdp")))
                        p.remoteSet = true
                        flush(p)
                    } catch (_: Exception) {
                    }
                }
            }
            "ice" -> {
                val c = IceCandidate(d.optString("sdpMid"), d.optInt("sdpMLineIndex"), d.optString("candidate"))
                val p = peers[from]
                if (p == null) { early.getOrPut(from) { mutableListOf() }.add(c); return }
                p.lock.withLock {
                    if (p.remoteSet) runCatching { p.pc.addIceCandidate(c) } else p.pending.add(c)
                }
            }
        }
    }

    private fun flush(p: Peer) {
        p.pending.toList().forEach { runCatching { p.pc.addIceCandidate(it) } }
        p.pending.clear()
    }

    fun drop(uid: String, quiet: Boolean = false) {
        val p = peers.remove(uid) ?: return
        p.retry?.cancel()
        runCatching { p.dc?.close() }
        runCatching { p.pc.close() }
        runCatching { p.pc.dispose() }
        if (!quiet) { cb.onVideo(uid, null); cb.onCamVideo(uid, null) }
    }

    fun close() {
        dead = true
        sigReg?.remove(); sigReg = null
        peers.keys.toList().forEach { drop(it, true) }
    }

    // ---- suspend wrappers ----
    private suspend fun createOffer(pc: PeerConnection): SessionDescription =
        suspendCancellableCoroutine { k ->
            pc.createOffer(object : SdpAdapter() {
                override fun onCreateSuccess(s: SessionDescription?) { if (s != null) k.resume(s) }
                override fun onCreateFailure(e: String?) { k.resumeWithException(RuntimeException(e)) }
            }, MediaConstraints())
        }

    private suspend fun createAnswer(pc: PeerConnection): SessionDescription =
        suspendCancellableCoroutine { k ->
            pc.createAnswer(object : SdpAdapter() {
                override fun onCreateSuccess(s: SessionDescription?) { if (s != null) k.resume(s) }
                override fun onCreateFailure(e: String?) { k.resumeWithException(RuntimeException(e)) }
            }, MediaConstraints())
        }

    private suspend fun setLocal(pc: PeerConnection, s: SessionDescription) =
        suspendCancellableCoroutine<Unit> { k ->
            pc.setLocalDescription(object : SdpAdapter() {
                override fun onSetSuccess() { k.resume(Unit) }
                override fun onSetFailure(e: String?) { k.resumeWithException(RuntimeException(e)) }
            }, s)
        }

    private suspend fun setRemote(pc: PeerConnection, s: SessionDescription) =
        suspendCancellableCoroutine<Unit> { k ->
            pc.setRemoteDescription(object : SdpAdapter() {
                override fun onSetSuccess() { k.resume(Unit) }
                override fun onSetFailure(e: String?) { k.resumeWithException(RuntimeException(e)) }
            }, s)
        }
}
