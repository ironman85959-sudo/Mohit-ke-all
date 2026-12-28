package com.example.ui.screens

import androidx.compose.material.icons.rounded.Search
import com.example.util.tr
import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ChatThread
import com.example.data.model.DirectMessage
import com.example.data.model.FiltromUtils
import com.example.data.model.GroupChat
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.call.activeCall
import com.example.ui.call.rememberCallStarter
import com.example.ui.call.rememberJoinCall
import com.example.ui.components.AvatarBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FiltromNetworkOrDataImage
import com.example.ui.components.FullImageDialog
import com.example.ui.theme.FiltromAmber
import com.example.ui.theme.FiltromEmerald
import com.example.ui.theme.FiltromRed
import com.example.ui.viewmodel.FiltromViewModel
import java.io.File
import java.util.Locale

private val REACTION_EMOJIS = listOf("❤️", "😂", "👍", "😮", "😢", "🙏")

@Composable
fun ChatScreen(
    vm: FiltromViewModel,
    initialPeerUid: String?,
    onClearInitialPeer: () -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (com.example.util.AppLock.chatLocked()) return
    val chatsState by vm.chatsState.collectAsStateWithLifecycle()
    val groupsState by vm.groupsState.collectAsStateWithLifecycle()
    val usersState by vm.usersState.collectAsStateWithLifecycle()
    val prefsState by vm.privatePrefsState.collectAsStateWithLifecycle()

    val chats = (chatsState as? UiState.Success)?.data ?: emptyList()
    val groups = (groupsState as? UiState.Success)?.data ?: emptyList()
    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val blocked = (prefsState as? UiState.Success)?.data?.blocked?.toSet() ?: emptySet()

    var activePeerUid by remember(initialPeerUid) { mutableStateOf(initialPeerUid) }
    var activeGroupId by remember { mutableStateOf<String?>(null) }
    var showNewDmDialog by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialPeerUid) {
        if (initialPeerUid != null) {
            activePeerUid = initialPeerUid
            activeGroupId = null
        }
    }

    if (activePeerUid != null) {
        val peerUid = activePeerUid!!
        val peer = users.firstOrNull { it.userId == peerUid }
        val chatId = FiltromUtils.dmChatId(vm.currentUserId, peerUid)
        val chatThread = chats.firstOrNull { it.id == chatId }
        BackHandler {
            activePeerUid = null
            onClearInitialPeer()
        }
        DirectChatConversation(
            vm = vm,
            chatId = chatId,
            chatThread = chatThread,
            peerUid = peerUid,
            peer = peer,
            onBack = {
                activePeerUid = null
                onClearInitialPeer()
            },
            onOpenProfile = { onOpenProfile(peerUid) },
            modifier = modifier
        )
        return
    }

    if (activeGroupId != null) {
        val grp = groups.firstOrNull { it.id == activeGroupId }
        if (grp != null) {
            BackHandler { activeGroupId = null }
            GroupConversationView(
                vm = vm,
                group = grp,
                users = users,
                onBack = { activeGroupId = null },
                modifier = modifier
            )
            return
        } else {
            activeGroupId = null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Messages", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showNewDmDialog = true },
                    modifier = Modifier.testTag("new_dm_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("DM")
                }
                Button(
                    onClick = { showNewGroupDialog = true },
                    modifier = Modifier.testTag("new_group_button")
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Group")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (groups.isNotEmpty()) {
                item {
                    Text(
                        "Groups",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(groups, key = { "grp_${it.id}" }) { grp ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeGroupId = grp.id }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(grp.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("(${grp.members.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (grp.activeCall() != null) {
                                        Surface(color = FiltromEmerald, shape = RoundedCornerShape(6.dp)) {
                                            Text("Live Call", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Text(
                                    grp.lastMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Direct Messages",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val visibleChats = chats.filter { ch ->
                val peerId = ch.members.firstOrNull { it != vm.currentUserId }
                peerId != null && peerId !in blocked
            }

            if (visibleChats.isEmpty() && groups.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        title = stringResource(R.string.empty_chat_title),
                        subtitle = stringResource(R.string.empty_chat_subtitle)
                    )
                }
            } else {
                items(visibleChats, key = { "dm_${it.id}" }) { ch ->
                    val peerId = ch.members.firstOrNull { it != vm.currentUserId } ?: ""
                    val peer = users.firstOrNull { it.userId == peerId }
                    val myRead = (ch.readState[vm.currentUserId] as? Number)?.toLong() ?: 0L
                    val updatedMs = ch.updatedAt?.toDate()?.time ?: 0L
                    val unread = ch.lastSenderId != vm.currentUserId && updatedMs > myRead

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activePeerUid = peerId }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AvatarBadge(
                                name = peer?.name ?: "User",
                                colorHex = peer?.color ?: "#3B4CCA",
                                photoUrl = peer?.photoUrl,
                                size = 44.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer?.name ?: "Friend", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    ch.lastMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (unread) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDmDialog) {
        AlertDialog(
            onDismissRequest = { showNewDmDialog = false },
            title = { Text("Start Conversation") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(users.filter { it.userId != vm.currentUserId && it.userId !in blocked }) { u ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showNewDmDialog = false
                                    activePeerUid = u.userId
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AvatarBadge(u.name, u.color, u.photoUrl, size = 36.dp)
                            Text("@${u.name}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNewDmDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNewGroupDialog) {
        var groupName by remember { mutableStateOf("") }
        val picked = remember { mutableStateListOf<String>() }
        AlertDialog(
            onDismissRequest = { showNewGroupDialog = false },
            title = { Text("Create Group (Max 12)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("Group Name") },
                        singleLine = true
                    )
                    LazyColumn(modifier = Modifier.height(200.dp)) {
                        items(users.filter { it.userId != vm.currentUserId && it.userId !in blocked }) { u ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (u.userId in picked) picked.remove(u.userId)
                                        else if (picked.size < 11) picked.add(u.userId)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = u.userId in picked,
                                    onCheckedChange = {
                                        if (it && picked.size < 11) picked.add(u.userId)
                                        else picked.remove(u.userId)
                                    }
                                )
                                Text("@${u.name}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.createGroup(groupName, picked.toList()) { newId ->
                        showNewGroupDialog = false
                        activeGroupId = newId
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewGroupDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun DirectChatConversation(
    vm: FiltromViewModel,
    chatId: String,
    chatThread: ChatThread?,
    peerUid: String,
    peer: UserProfile?,
    onBack: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val messages by vm.activeDirectMessages.collectAsStateWithLifecycle()
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val shownMessages = if (!searchOpen || searchQuery.isBlank()) messages
        else messages.filter { !it.viewOnce && it.text.contains(searchQuery.trim(), ignoreCase = true) }
    val busy by vm.busy.collectAsStateWithLifecycle()

    LaunchedEffect(chatId) { vm.watchDirectChat(chatId) }
    LaunchedEffect(chatThread?.id, messages.size) {
        if (chatThread != null) vm.markChatRead(chatThread)
    }

    var textInput by remember { mutableStateOf("") }

    // Typing indicator (web jaisa: chats/{id}.typing.{uid})
    var lastTypingSent by remember { mutableStateOf(0L) }
    LaunchedEffect(textInput) {
        if (textInput.isBlank()) {
            if (lastTypingSent != 0L) {
                vm.setTyping(chatId, false)
                lastTypingSent = 0L
            }
        } else {
            val now = System.currentTimeMillis()
            if (now - lastTypingSent > 2500L) {
                vm.setTyping(chatId, true)
                lastTypingSent = now
            }
            kotlinx.coroutines.delay(4000L)
            vm.setTyping(chatId, false)
            lastTypingSent = 0L
        }
    }
    DisposableEffect(chatId) { onDispose { vm.setTyping(chatId, false) } }

    val peerTypingStamp = chatThread?.let { t ->
        ((t.typing[peerUid] ?: t.typingState[peerUid]) as? Number)?.toLong() ?: 0L
    } ?: 0L
    var peerTyping by remember { mutableStateOf(false) }
    LaunchedEffect(peerTypingStamp) {
        if (peerTypingStamp == 0L) {
            peerTyping = false
        } else {
            peerTyping = true
            kotlinx.coroutines.delay(6000L)
            peerTyping = false
        }
    }

    var viewOnce by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<DirectMessage?>(null) }
    var showTtlMenu by remember { mutableStateOf(false) }
    var activeViewOnceUrl by remember { mutableStateOf<String?>(null) }
    var activeFullImg by remember { mutableStateOf<String?>(null) }
    val startCall = rememberCallStarter()

    var isRecording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFile by remember { mutableStateOf<File?>(null) }
    var recordStartMs by remember { mutableStateOf(0L) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            vm.sendDirectMessage(
                peerUid = peerUid,
                text = "",
                photoUri = uri,
                viewOnce = viewOnce,
                replyToAuthor = replyTarget?.senderName,
                replyToText = replyTarget?.text,
                ttlSeconds = chatThread?.ttlSeconds ?: 0
            )
            viewOnce = false
            replyTarget = null
        }
    }

    val startVoiceRecord: () -> Unit = {
        try {
            val outFile = File.createTempFile("voice_", ".m4a", context.cacheDir)
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            recordFile = outFile
            recordStartMs = System.currentTimeMillis()
            isRecording = true
        } catch (_: Exception) {
            vm.emitToast("Could not start microphone.")
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceRecord() else vm.emitToast("Microphone permission required for voice notes.")
    }

    DisposableEffect(Unit) {
        onDispose {
            try { recorder?.release() } catch (_: Exception) {}
        }
    }

    val currentTtl = chatThread?.ttlSeconds ?: 0

    Column(modifier = modifier.fillMaxSize()) {
        Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.clickable(onClick = onOpenProfile)
                    ) {
                        AvatarBadge(peer?.name ?: "Friend", peer?.color ?: "#3B4CCA", peer?.photoUrl, size = 36.dp)
                        Column {
                            Text(peer?.name ?: "Friend", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            val online = peer?.lastSeen?.let { System.currentTimeMillis() - it.toDate().time < 300_000L } == true
                            Text(
                                text = when {
                                    peerTyping -> "typing…"
                                    currentTtl > 0 -> "Disappearing (${currentTtl}s)"
                                    online -> "Active now"
                                    else -> "Direct Chat"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (online || peerTyping) FiltromEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row {
                    Box {
                        IconButton(onClick = { showTtlMenu = true }) {
                            Icon(Icons.Rounded.Timer, contentDescription = "Disappearing timer")
                        }
                        DropdownMenu(expanded = showTtlMenu, onDismissRequest = { showTtlMenu = false }) {
                            listOf(0 to "Timer: Off", 60 to "1 minute", 3600 to "1 hour", 86400 to "24 hours").forEach { (sec, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        showTtlMenu = false
                                        if (chatThread != null) vm.setDisappearingTtl(chatThread, sec)
                                    }
                                )
                            }
                        }
                    }
                    com.example.util.ChatWallpaper.Button()
                    IconButton(onClick = { searchOpen = !searchOpen; searchQuery = "" }) {
                        Icon(Icons.Rounded.Search, contentDescription = tr("Search messages"))
                    }
                    IconButton(onClick = { startCall("audio", listOf(vm.currentUserId, peerUid), "", peer?.name ?: "Friend") }) {
                        Icon(Icons.Rounded.Call, contentDescription = "Audio call")
                    }
                    IconButton(onClick = { startCall("video", listOf(vm.currentUserId, peerUid), "", peer?.name ?: "Friend") }) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Video call")
                    }
                }
            }
        }

        if (searchOpen) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(tr("Search messages")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            )
            if (searchQuery.isNotBlank() && shownMessages.isEmpty()) {
                Text(tr("No messages found"), modifier = Modifier.padding(horizontal = 16.dp))
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().then(com.example.util.ChatWallpaper.modifier()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(shownMessages, key = { it.id }) { msg ->
                val isMine = msg.senderId == vm.currentUserId
                var showReactBar by remember { mutableStateOf(false) }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.widthIn(max = 280.dp).clickable { showReactBar = !showReactBar }
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!msg.replyToText.isNullOrBlank()) {
                                Surface(color = Color.Black.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        "↩ ${msg.replyToAuthor}: ${msg.replyToText}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMine) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(6.dp)
                                    )
                                }
                            }

                            if (!msg.imageUrl.isNullOrBlank()) {
                                if (msg.viewOnce) {
                                    if (msg.viewOnceOpened) {
                                        Text(
                                            "👁 View-once photo opened",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isMine) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        OutlinedButton(onClick = {
                                            activeViewOnceUrl = msg.imageUrl
                                            if (!isMine) vm.openViewOnce(chatId, msg.id)
                                        }) {
                                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("View-Once Photo")
                                        }
                                    }
                                } else {
                                    FiltromNetworkOrDataImage(
                                        model = msg.imageUrl,
                                        contentDescription = "Chat image",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { activeFullImg = msg.imageUrl }
                                    )
                                }
                            }

                            if (!msg.audioUrl.isNullOrBlank()) {
                                VoiceNotePlayerRow(
                                    audioUrl = msg.audioUrl,
                                    durationSec = msg.audioDurationSec ?: 0,
                                    isMine = isMine
                                )
                            }

                            if (msg.text.isNotBlank()) {
                                Text(
                                    text = msg.text,
                                    color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            if (msg.reactions.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    msg.reactions.values.distinct().forEach { r ->
                                        Text(r.toString(), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }

                    if (showReactBar) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            REACTION_EMOJIS.forEach { emoji ->
                                Text(
                                    emoji,
                                    modifier = Modifier
                                        .clickable {
                                            vm.toggleDirectReaction(chatId, msg, emoji)
                                            showReactBar = false
                                        }
                                        .padding(4.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    replyTarget = msg
                                    showReactBar = false
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "Reply", modifier = Modifier.size(16.dp))
                            }
                            if (isMine) {
                                IconButton(
                                    onClick = {
                                        vm.deleteDirectMessage(chatId, msg.id)
                                        showReactBar = false
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Unsend", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            replyTarget?.let { rep ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Replying to ${rep.senderName}: ${rep.text.take(40)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(onClick = { replyTarget = null }) { Text("Cancel") }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = { viewOnce = !viewOnce }) {
                    Icon(
                        Icons.Rounded.Visibility,
                        contentDescription = "Toggle view-once photo",
                        tint = if (viewOnce) FiltromAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Send photo")
                }
                IconButton(onClick = {
                    if (isRecording) {
                        isRecording = false
                        try {
                            recorder?.stop()
                            recorder?.release()
                            recorder = null
                            val sec = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt().coerceAtLeast(1)
                            recordFile?.let { vm.sendVoiceMessage(peerUid, it, sec, currentTtl) }
                        } catch (_: Exception) {
                            vm.emitToast("Voice recording too short.")
                        }
                    } else {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            startVoiceRecord()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }) {
                    Icon(
                        if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = "Record voice note",
                        tint = if (isRecording) FiltromRed else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = { Text(if (isRecording) "Recording voice…" else "Message…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("dm_message_input")
                )
                IconButton(
                    onClick = {
                        vm.sendDirectMessage(
                            peerUid = peerUid,
                            text = textInput,
                            replyToAuthor = replyTarget?.senderName,
                            replyToText = replyTarget?.text,
                            ttlSeconds = currentTtl
                        )
                        textInput = ""
                        replyTarget = null
                    },
                    enabled = !busy && textInput.isNotBlank(),
                    modifier = Modifier.testTag("dm_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                }
            }
        }
    }

    activeFullImg?.let { FullImageDialog(imageUrl = it, onDismiss = { activeFullImg = null }) }
    activeViewOnceUrl?.let { FullImageDialog(imageUrl = it, onDismiss = { activeViewOnceUrl = null }) }
}

@Composable
private fun VoiceNotePlayerRow(
    audioUrl: String,
    durationSec: Int,
    isMine: Boolean
) {
    var playing by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(audioUrl) {
        onDispose {
            try { player?.release() } catch (_: Exception) {}
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(
            onClick = {
                if (playing) {
                    player?.pause()
                    playing = false
                } else {
                    try {
                        val mp = player ?: MediaPlayer().apply {
                            setDataSource(audioUrl)
                            prepare()
                            setOnCompletionListener { playing = false }
                        }
                        player = mp
                        mp.start()
                        playing = true
                    } catch (_: Exception) {}
                }
            },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = "Play voice message",
                tint = if (isMine) Color.White else MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = "Voice note · ${durationSec}s",
            style = MaterialTheme.typography.labelMedium,
            color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun GroupConversationView(
    vm: FiltromViewModel,
    group: GroupChat,
    users: List<UserProfile>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val messages by vm.activeGroupMessages.collectAsStateWithLifecycle()
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val shownMessages = if (!searchOpen || searchQuery.isBlank()) messages
        else messages.filter { it.text.contains(searchQuery.trim(), ignoreCase = true) }
    val busy by vm.busy.collectAsStateWithLifecycle()

    LaunchedEffect(group.id) { vm.watchGroupChat(group.id) }

    var textInput by remember { mutableStateOf("") }
    var showGroupInfo by remember { mutableStateOf(false) }
    val startCall = rememberCallStarter()
    val joinCall = rememberJoinCall()
    val liveCall = group.activeCall()
    fun groupCall(kind: String) {
        val c = liveCall
        if (c != null) joinCall(c.first, c.second == "video") else startCall(kind, group.members, group.id, group.name)
    }
    var activeFullImg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.sendGroupMessage(group, "", uri)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column {
                        Text(group.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${group.members.size} members", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row {
                    com.example.util.ChatWallpaper.Button()
                    IconButton(onClick = { searchOpen = !searchOpen; searchQuery = "" }) {
                        Icon(Icons.Rounded.Search, contentDescription = tr("Search messages"))
                    }
                    IconButton(onClick = { groupCall("audio") }) {
                        Icon(Icons.Rounded.Call, contentDescription = "Group audio call")
                    }
                    IconButton(onClick = { groupCall("video") }) {
                        Icon(Icons.Rounded.Videocam, contentDescription = "Group video call")
                    }
                    IconButton(onClick = { showGroupInfo = true }) {
                        Icon(Icons.Rounded.Info, contentDescription = "Group settings")
                    }
                }
            }
        }

        if (liveCall != null) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Group ${liveCall.second} call is going on", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { groupCall(liveCall.second) }) { Text("Join") }
                }
            }
        }

        if (searchOpen) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(tr("Search messages")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            )
            if (searchQuery.isNotBlank() && shownMessages.isEmpty()) {
                Text(tr("No messages found"), modifier = Modifier.padding(horizontal = 16.dp))
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().then(com.example.util.ChatWallpaper.modifier()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(shownMessages, key = { it.id }) { msg ->
                val isMine = msg.senderId == vm.currentUserId
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    if (!isMine) {
                        Text(msg.senderName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.widthIn(max = 280.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!msg.imageUrl.isNullOrBlank()) {
                                FiltromNetworkOrDataImage(
                                    model = msg.imageUrl,
                                    contentDescription = "Group photo",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { activeFullImg = msg.imageUrl }
                                )
                            }
                            if (msg.text.isNotBlank()) {
                                Text(
                                    msg.text,
                                    color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Send photo")
            }
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                placeholder = { Text("Message ${group.name}…") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    vm.sendGroupMessage(group, textInput)
                    textInput = ""
                },
                enabled = !busy && textInput.isNotBlank()
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
            }
        }
    }

    if (showGroupInfo) {
        val isAdmin = vm.currentUserId in group.admins
        val isOwner = vm.currentUserId == group.ownerId
        var rename by remember(group.name) { mutableStateOf(group.name) }
        AlertDialog(
            onDismissRequest = { showGroupInfo = false },
            title = { Text("Group Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isAdmin) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = rename, onValueChange = { rename = it }, modifier = Modifier.weight(1f), singleLine = true)
                            Button(onClick = { vm.renameGroup(group, rename) }) { Text("Save") }
                        }
                    }
                    HorizontalDivider()
                    Text("Members (${group.members.size}/12)", fontWeight = FontWeight.Bold)
                    LazyColumn(modifier = Modifier.height(170.dp)) {
                        items(users.filter { it.userId in group.members || isAdmin }) { u ->
                            val inGroup = u.userId in group.members
                            val targetAdmin = u.userId in group.admins
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("@${u.name}${if (targetAdmin) " ★" else ""}")
                                if (isAdmin && u.userId != group.ownerId) {
                                    Row {
                                        if (inGroup) {
                                            TextButton(onClick = { vm.toggleGroupAdmin(group, u.userId) }) {
                                                Text(if (targetAdmin) "Demote" else "Admin")
                                            }
                                        }
                                        TextButton(onClick = { vm.toggleGroupMember(group, u.userId) }) {
                                            Text(if (inGroup) "Remove" else "Add")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isOwner) {
                        TextButton(onClick = {
                            vm.toggleGroupMember(group, vm.currentUserId)
                            showGroupInfo = false
                            onBack()
                        }) { Text("Leave", color = MaterialTheme.colorScheme.error) }
                    } else {
                        TextButton(onClick = {
                            vm.deleteGroup(group.id) {
                                showGroupInfo = false
                                onBack()
                            }
                        }) { Text("Delete Group", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { showGroupInfo = false }) { Text("Close") }
                }
            }
        )
    }

    activeFullImg?.let { FullImageDialog(imageUrl = it, onDismiss = { activeFullImg = null }) }
}
