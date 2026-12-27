package com.example.ui.call

import com.example.util.L
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.call.CallManager
import com.example.data.call.LiveInfo
import com.example.data.call.LiveManager
import com.example.data.call.LiveState
import com.example.data.call.Person
import com.example.ui.components.AvatarBadge
import com.example.ui.viewmodel.FiltromViewModel
import kotlinx.coroutines.launch

private val LiveRed = Color(0xFFEF4444)

@Composable
private fun LiveBadge() {
    Text(
        "LIVE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(LiveRed, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp)
    )
}

/** Home ki story strip ke liye: "Go live" bubble. */
@Composable
fun GoLiveBubble(onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(68.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.size(62.dp).clip(CircleShape).background(LiveRed.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Videocam, contentDescription = "Go live", tint = LiveRed, modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.height(4.dp))
        Text("Go live", style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
    }
}

/** Kisi ki chalti live ka bubble (red ring + LIVE). */
@Composable
fun LiveBubble(l: LiveInfo, person: Person?, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(68.dp).clickable(onClick = onClick)) {
        Box(contentAlignment = Alignment.BottomCenter) {
            AvatarBadge(person?.name ?: "user", person?.color ?: "#888888", person?.photo, size = 62.dp, ringColor = LiveRed)
            LiveBadge()
        }
        Spacer(Modifier.height(4.dp))
        Text(
            person?.name ?: "user", style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GoLiveDialog(vm: FiltromViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val gate = rememberPermissionGate()
    var title by remember { mutableStateOf("") }
    var screenMode by remember { mutableStateOf(false) }
    var withCam by remember { mutableStateOf(true) }
    var starting by remember { mutableStateOf(false) }

    // Screen share: system ka "Start recording/casting" prompt, result aane tak dialog khula rehna chahiye
    val projLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == android.app.Activity.RESULT_OK && data != null) {
            scope.launch {
                val followers = vm.allUsers().filter { vm.currentUserId in it.following }.map { it.userId.ifBlank { it.id } }
                LiveManager.start(title, followers, data, withCam)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                onDismiss()
            }
        } else {
            starting = false
            Toast.makeText(ctx, "Screen share cancelled.", Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!starting) onDismiss() },
        title = { Text("Go live") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(L("Followers will see a LIVE ring. Works best with up to 8 viewers at a time.", "Followers ko LIVE ring dikhegi. Ek time par 8 viewers tak best chalta hai."))
                OutlinedTextField(
                    value = title, onValueChange = { title = it.take(60) },
                    placeholder = { Text("Add a title (optional)") }, singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !screenMode, onClick = { screenMode = false }, label = { Text("Camera") })
                    FilterChip(selected = screenMode, onClick = { screenMode = true }, label = { Text("Screen share") })
                }
                if (screenMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = withCam, onCheckedChange = { withCam = it })
                        Text("Show my facecam (optional)")
                    }
                    Text(
                        L("Viewers will see your whole screen (including notifications). Turn on Do Not Disturb if needed.", "Aapki poori screen viewers ko dikhegi (notifications bhi). Zaroorat ho to Do Not Disturb on kar lo."),
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(enabled = !starting, onClick = {
                if (title.isNotBlank() && !vm.moderateText(title)) return@Button
                if (screenMode) {
                    starting = true
                    gate(withCam) {
                        val mpm = ctx.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE)
                            as android.media.projection.MediaProjectionManager
                        projLauncher.launch(mpm.createScreenCaptureIntent())
                    }
                } else {
                    gate(true) {
                        scope.launch {
                            val followers = vm.allUsers().filter { vm.currentUserId in it.following }.map { it.userId.ifBlank { it.id } }
                            LiveManager.start(title, followers)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                        }
                        onDismiss()
                    }
                }
            }) { Text(if (screenMode) "Share screen" else "Go live") }
        },
        dismissButton = { TextButton(enabled = !starting, onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun FloatingHeart(onDone: () -> Unit) {
    val a = remember { Animatable(0f) }
    val dx = remember { (-40..40).random() }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(2300)); onDone() }
    Icon(
        Icons.Rounded.Favorite, contentDescription = null, tint = LiveRed,
        modifier = Modifier.offset(x = dx.dp, y = (-(a.value * 320f)).dp).alpha(1f - a.value).size(30.dp)
    )
}

@Composable
fun LiveDialog(s: LiveState, people: Map<String, Person>, onModerate: (String) -> Boolean) {
    var text by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val hearts = remember { mutableStateListOf<Int>() }
    LaunchedEffect(Unit) {
        var id = 0
        LiveManager.heartBurst.collect { n -> repeat(n) { hearts.add(id++) } }
    }
    LaunchedEffect(s.chat.size) { if (s.chat.isNotEmpty()) list.animateScrollToItem(s.chat.size - 1) }
    val host = people[s.host]
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false)
    ) {
        KeepScreenOn()
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Box(Modifier.fillMaxSize()) {
                if (s.amHost && s.screen) {
                    // Apni hi screen dikhane se mirror-in-mirror ho jata hai, isliye sirf message
                    Text(
                        L("📱 You are sharing your screen\nViewers can see your screen", "📱 You are sharing your screen\nViewers aapki screen dekh rahe hain"),
                        color = Color(0xFFB0B8C0), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    RtcVideoView(s.video, Modifier.fillMaxSize(), mirror = s.amHost && s.front, fit = s.screen)
                }
                if (!(s.amHost && s.screen) && (s.video == null || s.status.isNotEmpty())) {
                    Text(
                        s.status.ifEmpty { "Starting…" }, color = Color(0xFFB0B8C0),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                // Facecam PiP (screen share ke saath, optional)
                if (s.screen && s.cam != null && (!s.amHost || s.camOn)) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(top = 72.dp, end = 12.dp)
                            .size(width = 96.dp, height = 128.dp).clip(RoundedCornerShape(14.dp))
                    ) { RtcVideoView(s.cam, Modifier.fillMaxSize(), mirror = s.amHost && s.front, overlay = true) }
                }
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AvatarBadge(host?.name ?: "user", host?.color ?: "#888888", host?.photo, size = 38.dp)
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (s.amHost) "You" else (host?.name ?: "user"), color = Color.White, fontWeight = FontWeight.Bold)
                            LiveBadge()
                        }
                        if (s.title.isNotBlank()) Text(s.title, color = Color(0xFFD0D6DC), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("${s.viewers}", color = Color.White)
                    IconButton(onClick = { LiveManager.finish(if (s.amHost) "end" else "leave") }) {
                        Icon(Icons.Rounded.Close, contentDescription = if (s.amHost) "End live" else "Leave", tint = Color.White)
                    }
                }
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp)) {
                    LazyColumn(state = list, modifier = Modifier.fillMaxWidth().height(170.dp)) {
                        items(s.chat, key = { it.id }) { m ->
                            Text(
                                "${people[m.from]?.name ?: "user"}  ${m.text}", color = Color.White, fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 2.dp)
                                    .background(Color(0x66000000), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextField(
                            value = text, onValueChange = { text = it.take(200) },
                            placeholder = { Text("Add a comment…", color = Color(0xFFB0B8C0)) },
                            singleLine = true, modifier = Modifier.weight(1f),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color(0x66000000), unfocusedContainerColor = Color(0x66000000),
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                            )
                        )
                        if (s.amHost) {
                            IconButton(onClick = { LiveManager.toggleMic() }) {
                                Icon(if (s.mic) Icons.Rounded.Mic else Icons.Rounded.MicOff, contentDescription = "Mic", tint = Color.White)
                            }
                            if (!s.screen || s.cam != null) {
                                IconButton(onClick = { LiveManager.flip() }) {
                                    Icon(Icons.Rounded.FlipCameraAndroid, contentDescription = "Flip", tint = Color.White)
                                }
                            }
                            if (s.screen && s.cam != null) {
                                IconButton(onClick = { LiveManager.toggleFacecam() }) {
                                    Icon(
                                        Icons.Rounded.Videocam, contentDescription = "Facecam",
                                        tint = if (s.camOn) Color.White else Color(0x88FFFFFF)
                                    )
                                }
                            }
                        } else {
                            IconButton(onClick = { LiveManager.heart() }) {
                                Icon(Icons.Rounded.FavoriteBorder, contentDescription = "Like", tint = Color.White)
                            }
                        }
                        IconButton(onClick = {
                            val t = text.trim()
                            if (t.isNotEmpty() && onModerate(t)) { LiveManager.sendChat(t); text = "" }
                        }) { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color.White) }
                    }
                }
                Box(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 96.dp)) {
                    hearts.toList().forEach { id -> key(id) { FloatingHeart { hearts.remove(id) } } }
                }
            }
        }
    }
}
