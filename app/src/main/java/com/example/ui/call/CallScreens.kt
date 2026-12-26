package com.example.ui.call

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.call.ActiveCall
import com.example.data.call.CallManager
import com.example.data.call.IncomingCall
import com.example.data.call.LiveManager
import com.example.data.call.PeerUi
import com.example.data.call.Person
import com.example.data.call.RtcEngine
import com.example.data.call.mmss
import com.example.data.model.GroupChat
import com.example.ui.components.AvatarBadge
import com.example.ui.viewmodel.FiltromViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

private val GreenBtn = Color(0xFF22C55E)
private val RedBtn = Color(0xFFEF4444)

/** Group doc se chalti hui call (web: g.call = {id,kind,host,t}, 3 ghante tak valid). */
fun GroupChat.activeCall(): Pair<String, String>? {
    val c = call ?: return null
    val id = c["id"] as? String ?: return null
    val t = (c["t"] as? Number)?.toLong() ?: 0L
    if (System.currentTimeMillis() - t > 3 * 3600_000L) return null
    return id to ((c["kind"] as? String) ?: "audio")
}

@Composable
fun RtcVideoView(track: VideoTrack?, modifier: Modifier = Modifier, mirror: Boolean = false, overlay: Boolean = false, fit: Boolean = false) {
    val ctx = LocalContext.current
    val renderer = remember { SurfaceViewRenderer(ctx) }
    DisposableEffect(renderer) {
        renderer.init(RtcEngine.eglBase.eglBaseContext, null)
        renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
        renderer.setEnableHardwareScaler(true)
        renderer.setZOrderMediaOverlay(overlay)
        onDispose { runCatching { renderer.release() } }
    }
    DisposableEffect(fit, renderer) {
        renderer.setScalingType(if (fit) RendererCommon.ScalingType.SCALE_ASPECT_FIT else RendererCommon.ScalingType.SCALE_ASPECT_FILL)
        onDispose { }
    }
    DisposableEffect(track, renderer, mirror) {
        renderer.setMirror(mirror)
        runCatching { track?.addSink(renderer) }
        onDispose { runCatching { track?.removeSink(renderer) } }
    }
    AndroidView(factory = { renderer }, modifier = modifier)
}

/** Permissions maango, phir action chalao. needVideo => camera bhi. */
@Composable
fun rememberPermissionGate(): (Boolean, () -> Unit) -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val p = pending
        pending = null
        p?.invoke()
    }
    return remember {
        { needVideo: Boolean, go: () -> Unit ->
            val want = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (needVideo) want.add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= 33) want.add(Manifest.permission.POST_NOTIFICATIONS)
            val missing = want.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isEmpty()) go() else { pending = go; launcher.launch(missing.toTypedArray()) }
        }
    }
}

@Composable
fun rememberCallStarter(): (String, List<String>, String, String) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val gate = rememberPermissionGate()
    return remember {
        { kind: String, members: List<String>, gid: String, title: String ->
            gate(kind == "video") {
                scope.launch {
                    CallManager.start(kind, members, gid, title)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                }
            }
        }
    }
}

@Composable
fun rememberJoinCall(): (String, Boolean) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val gate = rememberPermissionGate()
    return remember {
        { id: String, video: Boolean ->
            gate(video) {
                scope.launch { CallManager.join(id)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() } }
            }
        }
    }
}

@Composable
internal fun KeepScreenOn() {
    val v = LocalView.current
    DisposableEffect(v) {
        val w = (v.parent as? DialogWindowProvider)?.window
        w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

private fun fullScreen() = DialogProperties(
    dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false
)

/** App ke root par ek baar lagao: incoming popup + active call + live. */
@Composable
fun CallHost(vm: FiltromViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val gate = rememberPermissionGate()
    val incoming by CallManager.incoming.collectAsStateWithLifecycle()
    val active by CallManager.active.collectAsStateWithLifecycle()
    val live by LiveManager.state.collectAsStateWithLifecycle()
    val people by CallManager.people.collectAsStateWithLifecycle()
    val pend by CallManager.pendingAccept.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { CallManager.messages.collect { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() } }
    LaunchedEffect(Unit) { LiveManager.messages.collect { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() } }

    // Notification ke "Accept" se aaye to seedha join
    LaunchedEffect(pend, incoming) {
        val id = pend
        val inc = incoming
        if (id != null && inc != null && inc.id == id) {
            CallManager.pendingAccept.value = null
            gate(inc.kind == "video") {
                scope.launch { CallManager.join(id)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() } }
            }
        }
    }

    val a = active
    val inc = incoming
    when {
        a != null -> ActiveCallDialog(a, people)
        inc != null -> IncomingDialog(
            inc, people,
            onAccept = {
                gate(inc.kind == "video") {
                    scope.launch { CallManager.join(inc.id)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() } }
                }
            },
            onDecline = { CallManager.decline(inc.id) }
        )
    }
    live?.let { LiveDialog(it, people, onModerate = { t -> vm.moderateText(t) }) }
}

@Composable
private fun RoundBtn(color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, size: Int = 64, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(size.dp).clip(CircleShape).background(color).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size((size * 0.45f).dp)) }
}

@Composable
private fun IncomingDialog(c: IncomingCall, people: Map<String, Person>, onAccept: () -> Unit, onDecline: () -> Unit) {
    val host = people[c.host]
    Dialog(onDismissRequest = {}, properties = fullScreen()) {
        KeepScreenOn()
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF101418)) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                AvatarBadge(host?.name ?: c.title, host?.color ?: "#3B4CCA", host?.photo, size = 120.dp)
                Spacer(Modifier.height(20.dp))
                Text(c.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                val k = if (c.kind == "video") "video" else "audio"
                Text(
                    if (c.gid.isNotEmpty()) "${host?.name ?: "Someone"} is starting a group $k call…" else "Incoming $k call…",
                    color = Color(0xFFB0B8C0), textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(64.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(64.dp)) {
                    RoundBtn(RedBtn, Icons.Rounded.CallEnd, "Decline", 72, onDecline)
                    RoundBtn(GreenBtn, if (c.kind == "video") Icons.Rounded.Videocam else Icons.Rounded.Call, "Accept", 72, onAccept)
                }
            }
        }
    }
}

@Composable
private fun CtlBtn(on: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    RoundBtn(if (on) Color.White else Color(0x55FFFFFF), icon, desc, 56, onClick)
}

@Composable
private fun ActiveCallDialog(a: ActiveCall, people: Map<String, Person>) {
    val elapsed by produceState(0L, a.connected, a.startMs) {
        while (true) {
            value = if (a.connected) (System.currentTimeMillis() - a.startMs) / 1000 else 0L
            delay(1000)
        }
    }
    val localVideo by CallManager.localVideo.collectAsStateWithLifecycle()
    val video = a.kind == "video"
    val shareCtx = LocalContext.current
    val shareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == android.app.Activity.RESULT_OK && d != null) CallManager.startScreenShare(d)
    }
    Dialog(onDismissRequest = {}, properties = fullScreen()) {
        KeepScreenOn()
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
            Box(Modifier.fillMaxSize()) {
                if (a.peers.isEmpty()) {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(a.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(if (a.amHost) "Calling…" else "Connecting…", color = Color(0xFFB0B8C0))
                    }
                } else {
                    Column(Modifier.fillMaxSize().padding(top = 72.dp, bottom = 120.dp)) {
                        a.peers.chunked(if (a.peers.size >= 3) 2 else 1).forEach { row ->
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                row.forEach { p -> PeerTile(p, a.kind, people[p.uid], Modifier.weight(1f).fillMaxHeight().padding(2.dp)) }
                            }
                        }
                    }
                }
                Column(Modifier.align(Alignment.TopStart).padding(16.dp)) {
                    Text(a.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        if (a.connected) mmss(elapsed) + (if (a.group) " · ${a.joinedCount} in call" else "")
                        else if (a.amHost) "Calling…" else "Connecting…",
                        color = Color(0xFFB0B8C0), fontSize = 13.sp
                    )
                }
                if (video && a.cam) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(top = 72.dp, end = 12.dp)
                            .width(100.dp).height(140.dp).clip(RoundedCornerShape(12.dp))
                    ) { RtcVideoView(localVideo, Modifier.fillMaxSize(), mirror = a.front, overlay = true) }
                }
                if (!a.group) a.peers.singleOrNull()?.let { com.example.ui.screens.GiftButton(it.uid) }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
                ) {
                    CtlBtn(a.mic, if (a.mic) Icons.Rounded.Mic else Icons.Rounded.MicOff, "Mute") { CallManager.toggleMic() }
                    if (video) {
                        CtlBtn(a.cam, if (a.cam) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff, "Camera") { CallManager.toggleCam() }
                        CtlBtn(true, Icons.Rounded.FlipCameraAndroid, "Flip") { CallManager.flipCamera() }
                        CtlBtn(a.sharing, if (a.sharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare, "Share") {
                            if (a.sharing) CallManager.stopScreenShare()
                            else {
                                val mpm = shareCtx.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE)
                                    as android.media.projection.MediaProjectionManager
                                shareLauncher.launch(mpm.createScreenCaptureIntent())
                            }
                        }
                    }
                    CtlBtn(a.speaker, if (a.speaker) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff, "Speaker") { CallManager.toggleSpeaker() }
                    RoundBtn(RedBtn, Icons.Rounded.CallEnd, "End call", 56) { CallManager.end("ended") }
                }
            }
        }
    }
}

@Composable
private fun PeerTile(p: PeerUi, kind: String, person: Person?, modifier: Modifier) {
    val showVideo = kind == "video" && p.cam && p.video != null
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF1B1F24))) {
        if (showVideo) {
            RtcVideoView(p.video, Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AvatarBadge(person?.name ?: "user", person?.color ?: "#888888", person?.photo, size = 84.dp)
            }
        }
        val st = when (p.state) {
            "failed" -> " · connection lost"
            "connecting", "new" -> " · connecting…"
            else -> ""
        }
        Text(
            (person?.name ?: "user") + (if (!p.mic) " · muted" else "") + st,
            color = Color.White, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                .background(Color(0x88000000), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
