package com.example.ui.screens

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.AddCircleOutline
import com.example.util.L
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.foundation.layout.heightIn
import android.provider.OpenableColumns
import com.example.data.video.ReelMerger
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import com.example.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.local.ReelDraftStore
import com.example.data.repository.MediaUploadRepository
import com.example.data.video.EditLayer
import com.example.data.video.LayerKind
import com.example.data.video.LayerRenderer
import com.example.data.video.ReelEditMath
import com.example.data.video.ReelExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.PathEffect
import com.example.data.video.CssFilter
import com.example.data.video.Keyframes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.FiltromUtils
import com.example.data.model.ReelItem
import com.example.data.model.UiState
import com.example.ui.components.AvatarBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LoadingCenter
import com.example.ui.theme.FiltromAmber
import com.example.ui.theme.FiltromRed
import com.example.ui.viewmodel.FiltromViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsScreen(
    vm: FiltromViewModel,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val reelsState by vm.reelsState.collectAsStateWithLifecycle()
    val prefsState by vm.privatePrefsState.collectAsStateWithLifecycle()
    val usersState by vm.usersState.collectAsStateWithLifecycle()

    val prefs = (prefsState as? UiState.Success)?.data
    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val blocked = prefs?.blocked?.toSet() ?: emptySet()

    var showStudio by remember { mutableStateOf(false) }
    var studioPresetSound by remember { mutableStateOf<String?>(null) }
    var studioPresetSoundUrl by remember { mutableStateOf<String?>(null) }
    var activeCommentReel by remember { mutableStateOf<ReelItem?>(null) }
    var activeShareReel by remember { mutableStateOf<ReelItem?>(null) }
    var muted by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        when (val state = reelsState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LoadingCenter()
            }
            is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                ErrorStateCard(state.message)
            }
            is UiState.Success -> {
                val visibleReels = com.example.util.Interests.order(
                    "reels", state.data.filter { it.userId !in blocked }, { it.id }, { it.userId }, { it.caption }
                )
                if (visibleReels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            EmptyStateCard(
                                icon = Icons.Rounded.Videocam,
                                title = stringResource(R.string.empty_reels_title),
                                subtitle = stringResource(R.string.empty_reels_subtitle)
                            )
                            Button(
                                onClick = {
                                    studioPresetSound = null
                                    showStudio = true
                                },
                                modifier = Modifier.testTag("empty_create_reel_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Create Reel")
                            }
                        }
                    }
                } else {
                    val pagerState = rememberPagerState { visibleReels.size }
                    // Agli reels pehle se download (data saver me sirf 1)
                    val cacheCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
                    val localPrefs by vm.localPrefs.collectAsStateWithLifecycle()
                    val lowRam = androidx.compose.runtime.remember { com.example.util.LowRam.isLow(cacheCtx) }
                    val ahead = if (localPrefs.dataSaver || lowRam) 0 else 1
                    LaunchedEffect(pagerState.currentPage, visibleReels.size) {
                        for (i in 1..ahead) {
                            val next = visibleReels.getOrNull(pagerState.currentPage + i) ?: break
                            com.example.util.ReelCache.prefetch(cacheCtx, next.videoUrl)
                        }
                    }
                    VerticalPager(
                        state = pagerState,
                        // aas-paas wali reel pehle se taiyar
                        // kam RAM par sirf dikh rahi reel ka player
                        beyondViewportPageCount = if (lowRam) 0 else 1,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIdx ->
                        val reel = visibleReels[pageIdx]
                        val isSaved = "reel_${reel.id}" in (prefs?.savedKeys ?: emptyList())
                        val isCurrent = pagerState.currentPage == pageIdx

                        LaunchedEffect(isCurrent, reel.id) {
                            if (isCurrent) vm.markReelViewed(reel)
                        }

                        ReelPlayerCard(
                            reel = reel,
                            currentUserId = vm.currentUserId,
                            isPlaying = isCurrent,
                            muted = muted,
                            isSaved = isSaved,
                            onToggleMute = { muted = !muted },
                            onAuthorClick = { onOpenProfile(reel.userId) },
                            onLike = {
                                if (vm.currentUserId !in reel.likes) com.example.util.Interests.learn(reel.userId, reel.caption, 2)
                                vm.toggleReelLike(reel)
                            },
                            onOpenComments = {
                                vm.watchReelComments(reel.id)
                                activeCommentReel = reel
                            },
                            onShare = { activeShareReel = reel },
                            onSave = { vm.toggleSaveItem("reel_${reel.id}") },
                            onUseSound = { sound, soundLink ->
                                studioPresetSound = sound
                                studioPresetSoundUrl = soundLink
                                showStudio = true
                            },
                            onDelete = { vm.deleteReel(reel.id) },
                            onEdit = { caption, description -> vm.editReel(reel.id, caption, description) },
                            onAddToStory = { vm.addReelToStory(reel) },
                            onReport = { reason -> vm.submitReport("reel", reel.id, reel.userId, reel.caption, reason) }
                        )
                    }
                }
            }
        }

        // Top Bar Overlay
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Reels",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = {
                    studioPresetSound = null
                    studioPresetSoundUrl = null
                    showStudio = true
                },
                modifier = Modifier.testTag("open_reel_studio_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reel Studio")
            }
        }
    }

    if (showStudio) {
        ReelStudioDialog(
            vm = vm,
            presetSound = studioPresetSound,
            presetSoundUrl = studioPresetSoundUrl,
            onDismiss = { showStudio = false }
        )
    }

    activeCommentReel?.let { reel ->
        val comments by vm.activeReelComments.collectAsStateWithLifecycle()
        var text by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { activeCommentReel = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Reel Comments", style = MaterialTheme.typography.titleMedium)
                LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(comments, key = { it.id }) { c ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            AvatarBadge(c.authorName, c.authorColor, null, size = 28.dp, userId = c.userId)
                            Column {
                                Text("@${c.authorName}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(c.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text("Add comment…") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    IconButton(onClick = {
                        vm.addReelComment(reel, text)
                        text = ""
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }

    activeShareReel?.let { reel ->
        AlertDialog(
            onDismissRequest = { activeShareReel = null },
            title = { Text("Share Reel") },
            text = {
                LazyColumn(modifier = Modifier.height(220.dp)) {
                    items(users.filter { it.userId != vm.currentUserId && it.userId !in blocked }) { u ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.sendDirectMessage(
                                        peerUid = u.userId,
                                        text = "Shared @${reel.authorName}'s reel: ${reel.caption.take(60)}",
                                        sharedRef = "reel:${reel.id}"
                                    )
                                    activeShareReel = null
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AvatarBadge(u.name, u.color, u.photoUrl, size = 32.dp)
                            Text("@${u.name}")
                        }
                    }
                }
            },
            confirmButton = {
                val shareCtx = androidx.compose.ui.platform.LocalContext.current
                Row {
                    TextButton(onClick = {
                        com.example.util.AppLinks.shareText(
                            shareCtx,
                            "Watch @${reel.authorName}'s reel on Filtrom: ${com.example.util.AppLinks.userLink(reel.userId)}",
                            "Share reel"
                        )
                        activeShareReel = null
                    }) { Text("Share link") }
                    TextButton(onClick = { activeShareReel = null }) { Text("Close") }
                }
            }
        )
    }
}

@Composable
private fun ReelPlayerCard(
    reel: ReelItem,
    currentUserId: String,
    isPlaying: Boolean,
    muted: Boolean,
    isSaved: Boolean,
    onToggleMute: () -> Unit,
    onAuthorClick: () -> Unit,
    onLike: () -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onUseSound: (String, String?) -> Unit,
    onDelete: () -> Unit,
    onEdit: (String, String) -> Unit,
    onReport: (String) -> Unit,
    onAddToStory: () -> Unit
) {
    var reporting by remember(reel.id) { mutableStateOf(false) }
    if (reporting) {
        AlertDialog(
            onDismissRequest = { reporting = false },
            title = { Text("Report Reel") },
            text = {
                Column {
                    listOf("Spam or misleading", "Harassment or hate", "Inappropriate content", "Stolen content").forEach { r ->
                        TextButton(onClick = {
                            onReport(r)
                            reporting = false
                        }) { Text(r) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { reporting = false }) { Text("Cancel") } }
        )
    }
    var editing by remember(reel.id) { mutableStateOf(false) }
    var showMore by remember(reel.id) { mutableStateOf(false) }
    if (editing) {
        var newCaption by remember { mutableStateOf(reel.caption) }
        var newDescription by remember { mutableStateOf(reel.description) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Edit reel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newCaption,
                        onValueChange = { newCaption = it.take(500) },
                        label = { Text("Caption (#hashtags)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newDescription,
                        onValueChange = { newDescription = it.take(2000) },
                        label = { Text("Description") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onEdit(newCaption, newDescription)
                    editing = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } }
        )
    }
    val liked = currentUserId in reel.likes
    // 5 second dekha = pasand ka ishara
    LaunchedEffect(reel.id, isPlaying) {
        if (isPlaying) {
            kotlinx.coroutines.delay(5000)
            com.example.util.Interests.learn(reel.userId, reel.caption, 1)
        }
    }
    val isMine = reel.userId == currentUserId

    // Reel ke saath uska sound (library / remix) chalao
    val reelSoundUrl = reel.soundUrl
    if (!reelSoundUrl.isNullOrBlank()) {
        DisposableEffect(reelSoundUrl, isPlaying, muted) {
            var mp: android.media.MediaPlayer? = null
            if (isPlaying) {
                mp = try {
                    android.media.MediaPlayer().apply {
                        setDataSource(reelSoundUrl)
                        isLooping = true
                        val v = if (muted) 0f else 1f
                        setVolume(v, v)
                        setOnPreparedListener { it.start() }
                        prepareAsync()
                    }
                } catch (_: Exception) {
                    null
                }
            }
            onDispose { runCatching { mp?.release() } }
        }
    }

    com.example.util.DoubleTapLikeBox(
        liked = liked,
        onLike = onLike,
        onTap = onToggleMute,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // BUG FIX (black screen): factory sirf ek baar chalta hai, isliye pehle isPlaying/muted
        // purani value pe atak jate the. Ab hamesha latest value padhte hain.
        val playingNow by androidx.compose.runtime.rememberUpdatedState(isPlaying)
        val mutedNow by androidx.compose.runtime.rememberUpdatedState(muted)
        val hasReelSound = !reel.soundUrl.isNullOrBlank()
        var videoReady by remember(reel.id) { mutableStateOf(false) }
        val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        var appResumed by remember { mutableStateOf(true) }
        DisposableEffect(lifecycleOwner) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) appResumed = false
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) appResumed = true
            }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }
        val playerContext = LocalContext.current
        // Page chhodte hi decoder free karo, warna kuch reels ke baad sab black ho jate hain
        val player = remember(reel.id, reel.videoUrl) { com.example.util.ReelCache.player(playerContext) }
        DisposableEffect(player) {
            var retried = false
            player.addListener(object : androidx.media3.common.Player.Listener {
                override fun onRenderedFirstFrame() {
                    videoReady = true
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    if (retried) return
                    retried = true
                    // halka version na chale to asli video
                    com.example.util.ReelCache.remove(playerContext, com.example.util.ReelCache.playUrl(reel.videoUrl))
                    player.setMediaItem(androidx.media3.common.MediaItem.fromUri(reel.videoUrl))
                    player.prepare()
                }
            })
            player.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            player.setMediaItem(androidx.media3.common.MediaItem.fromUri(com.example.util.ReelCache.playUrl(reel.videoUrl)))
            player.prepare()
            onDispose { player.release() }
        }
        LaunchedEffect(player, playingNow, appResumed, mutedNow, hasReelSound) {
            player.volume = if (mutedNow || hasReelSound) 0f else 1f
            player.playWhenReady = playingNow && appResumed
        }

        AndroidView(
            factory = { ctx ->
                androidx.media3.ui.PlayerView(ctx).apply {
                    useController = false
                    isClickable = false
                }
            },
            update = { it.player = player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize()
        )

        // Video aane tak thumbnail aur loader (kaali screen nahi)
        if (!videoReady) {
            if (!reel.thumbUrl.isNullOrBlank()) {
                coil.compose.AsyncImage(
                    model = reel.thumbUrl,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            androidx.compose.material3.CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Filter / Studio Overlay Tag
        if (!reel.overlaySummary.isNullOrBlank()) {
            Surface(
                color = Color.Black.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp)
            ) {
                Text(
                    text = reel.overlaySummary,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Mute badge
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 64.dp, end = 14.dp)
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
        ) {
            Icon(
                if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Toggle audio",
                tint = Color.White
            )
        }

        // Bottom info + right actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.clickable(onClick = onAuthorClick)
                ) {
                    AvatarBadge(reel.authorName, reel.authorColor, reel.authorPhoto, size = 36.dp, userId = reel.userId)
                    Text("@${reel.authorName}", color = Color.White, fontWeight = FontWeight.Bold)
                    reel.filterName?.let {
                        Surface(color = Color.White.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                it,
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (reel.caption.isNotBlank()) {
                    Text(reel.caption, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                }
                if (reel.description.isNotBlank()) {
                    Text(
                        reel.description,
                        color = Color.LightGray,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = if (showMore) 8 else 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { showMore = !showMore }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${reel.views.size} views", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                    reel.soundName?.let { snd ->
                        Surface(
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.clickable { onUseSound(snd, reel.soundUrl) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = FiltromAmber, modifier = Modifier.size(14.dp))
                                Text("Use sound: $snd", color = Color.White, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = onLike) {
                        Icon(
                            if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Like reel",
                            tint = if (liked) FiltromRed else Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text("${reel.likes.size}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onClick = onOpenComments) {
                        Icon(
                            Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Reel comments",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text("${reel.commentsCount}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
                RailAction(Icons.Rounded.AddCircleOutline, "Story", onAddToStory)
                IconButton(onClick = onShare) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Share reel", tint = Color.White)
                }
                IconButton(onClick = onSave) {
                    Icon(
                        if (isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Save reel",
                        tint = if (isSaved) FiltromAmber else Color.White
                    )
                }
                if (!isMine) {
                    RailAction(Icons.Rounded.Flag, "Report") { reporting = true }
                }
                if (isMine) {
                    RailAction(Icons.Rounded.Edit, "Edit") { editing = true }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reel", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun RailAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun ReelStudioDialog(
    vm: FiltromViewModel,
    presetSound: String?,
    onDismiss: () -> Unit,
    presetSoundUrl: String? = null
) {
    val context = LocalContext.current
    val studioScope = rememberCoroutineScope()
    val draftStore = remember { ReelDraftStore(context) }
    var drafts by remember { mutableStateOf(draftStore.list()) }
    var draftId by remember { mutableStateOf<String?>(null) }
    val soundLibrary by produceState(initialValue = emptyList<MediaUploadRepository.SoundItem>()) {
        value = vm.loadSounds()
    }

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var caption by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var publishing by remember { mutableStateOf(false) }
    var filterName by remember { mutableStateOf("Normal") }
    var overlayText by remember { mutableStateOf("") }
    var soundName by remember { mutableStateOf(presetSound ?: "Original Audio") }
    var soundUrl by remember { mutableStateOf(presetSoundUrl) }
    var speedLabel by remember { mutableStateOf("1.0x") }
    var trimEndSec by remember { mutableFloatStateOf(30f) }
    // D3d: sound offset, original audio, cover frame, draft restore
    var soundOffset by remember { mutableFloatStateOf(0f) }
    var keepAudio by remember { mutableStateOf(true) }
    var thumbSec by remember { mutableFloatStateOf(0f) }
    var pendingDraft by remember { mutableStateOf<ReelDraftStore.Draft?>(null) }

    // D1: asli video edit (Media3)
    val editState = remember { ReelEditState() }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var playerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    // R1: multiple videos merge
    val merger = remember { ReelMerger(context) }
    var mergeUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showMerge by remember { mutableStateOf(false) }
    var merging by remember { mutableStateOf(false) }
    var mergePct by remember { mutableStateOf(0) }
    var mergeJob by remember { mutableStateOf<Job?>(null) }

    val drawPaths = remember { mutableStateListOf<List<Offset>>() }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) videoUri = uri
    }

    val multiVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(ReelMerger.MAX_CLIPS)
    ) { uris ->
        if (uris.isNotEmpty()) {
            mergeUris = (mergeUris + uris).distinct().take(ReelMerger.MAX_CLIPS)
            showMerge = true
        }
    }

    val watermarkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            studioScope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                }?.let { b ->
                    if (b.width > 720) {
                        Bitmap.createScaledBitmap(b, 720, (b.height * 720f / b.width).toInt().coerceAtLeast(1), true)
                    } else b
                }
                if (bmp != null) editState.addImageLayer(bmp) else vm.emitToast(L("Image did not load.", "Image load nahi hui."))
            }
        }
    }

    suspend fun restoreDraft(d: ReelDraftStore.Draft) {
        val ex = withContext(Dispatchers.Default) {
            val json = draftStore.readState(d.id) ?: return@withContext null
            ReelEditSerializer.restore(editState, json) { lid ->
                runCatching { BitmapFactory.decodeFile(draftStore.layerFile(d.id, lid).absolutePath) }.getOrNull()
            }
        } ?: return
        soundOffset = ex.soundOffset
        keepAudio = ex.keepAudio
        thumbSec = ex.thumbSec
        drawPaths.clear()
        val w = previewSize.width.toFloat()
        val h = previewSize.height.toFloat()
        if (w > 0f && h > 0f) {
            ex.strokes.forEach { st -> drawPaths.add(st.map { Offset(it.first * w, it.second * h) }) }
        }
    }

    LaunchedEffect(videoUri) {
        val uri = videoUri
        if (uri == null) {
            editState.reset(0f)
        } else {
            val d = withContext(Dispatchers.IO) {
                runCatching {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(context, uri)
                        (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000f
                    } finally {
                        runCatching { r.release() }
                    }
                }.getOrDefault(0f)
            }
            editState.reset(d)
            val pd = pendingDraft
            pendingDraft = null
            if (pd != null && pd.hasState) {
                restoreDraft(pd)
            } else {
                thumbSec = 0f
                // purani global speed chip (draft se) sab parts par lagao
                val sp = speedLabel.removeSuffix("x").toFloatOrNull() ?: 1f
                if (sp != 1f) editState.setAllRates(sp)
            }
        }
    }

    // Preview: deleted/trim se bahar ke hisse skip, part ki speed, playhead sync
    LaunchedEffect(videoViewRef, playerRef) {
        while (true) {
            delay(120)
            val vv = videoViewRef ?: continue
            if (editState.durationSec <= 0f || editState.scrubbing) continue
            val pos = vv.currentPosition / 1000f
            editState.playhead = pos
            val eff = editState.effectiveParts()
            val firstKept = eff.firstOrNull { !it.deleted } ?: continue
            val cur = eff.firstOrNull { pos >= it.a && pos < it.b }
            when {
                cur == null -> {
                    val next = eff.firstOrNull { it.a > pos && !it.deleted } ?: firstKept
                    vv.seekTo((next.a * 1000).toInt())
                }
                cur.deleted -> {
                    val next = eff.firstOrNull { it.a >= cur.b && !it.deleted } ?: firstKept
                    vv.seekTo((next.a * 1000).toInt())
                }
                else -> runCatching {
                    val mp = playerRef
                    if (mp != null && mp.isPlaying) {
                        val params = mp.playbackParams
                        if (params.speed != cur.rate) mp.playbackParams = params.setSpeed(cur.rate)
                    }
                }
            }
        }
    }

    // D3d: video ki original awaaz on/off (preview)
    LaunchedEffect(playerRef, keepAudio) {
        val v = if (keepAudio) 1f else 0f
        runCatching { playerRef?.setVolume(v, v) }
    }

    // D3d: library sound ka preview, video ke saath chalti/rukti hai, offset se loop
    LaunchedEffect(soundUrl) {
        val url = soundUrl ?: return@LaunchedEffect
        val sp = MediaPlayer()
        try {
            withContext(Dispatchers.IO) {
                sp.setDataSource(url)
                sp.prepare()
            }
            sp.isLooping = true
            var lastOffset = soundOffset
            var lastPos = 0f
            sp.seekTo((soundOffset * 1000f).toInt())
            while (true) {
                delay(150)
                val vv = videoViewRef
                val playing = vv?.isPlaying == true
                val pos = (vv?.currentPosition ?: 0) / 1000f
                if (soundOffset != lastOffset || pos < lastPos - 0.5f) {
                    lastOffset = soundOffset
                    sp.seekTo((soundOffset * 1000f).toInt())
                }
                lastPos = pos
                if (playing && !sp.isPlaying) sp.start()
                if (!playing && sp.isPlaying) sp.pause()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // sound preview na chale to bhi export chalega
        } finally {
            runCatching { sp.release() }
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        if (success && pendingCaptureUri != null) {
            videoUri = pendingCaptureUri
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val file = File.createTempFile("reel_rec_", ".mp4", context.cacheDir)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCaptureUri = uri
            captureVideoLauncher.launch(uri)
        } else {
            vm.emitToast("Camera permission is needed to record video.")
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        // Android 14+ drew the dialog under the system bars and cut off its bottom
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0E1222)) {
                val quickLayer = if (overlayText.isNotBlank()) {
                    EditLayer(
                        id = -1L, kind = LayerKind.TEXT, text = overlayText.take(60), fontKey = "Bold",
                        stroke = true, size = LayerRenderer.defaultTextSize(overlayText.take(60), "Bold"),
                        start = 0f, end = 100000f, y = 0.8f
                    )
                } else null
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reel Studio", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close studio", tint = Color.White)
                    }
                }

                // Preview + Vector Drawing Board (9:16, export jaisa frame)
                val allLayers = listOfNotNull(quickLayer) + editState.layers
                val srcPlayhead = editState.playhead
                val outTime = ReelEditMath.toOutputTime(
                    editState.parts.toList(), editState.trimStart, editState.trimEnd, srcPlayhead,
                    editState.freezes.toList()
                )

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .height(380.dp)
                            .aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF1A2038))
                            .onSizeChanged { previewSize = it },
                        contentAlignment = Alignment.Center
                    ) {
                        if (videoUri != null) {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        setOnPreparedListener { mp ->
                                            mp.isLooping = true
                                            playerRef = mp
                                            start()
                                        }
                                        videoViewRef = this
                                    }
                                },
                                update = { vv ->
                                    if (vv.tag != videoUri) {
                                        vv.tag = videoUri
                                        vv.setVideoURI(videoUri)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                "Record with Camera or pick a video below",
                                color = Color.LightGray,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }

                        // Layers preview (export wala hi renderer)
                        if (previewSize.width > 0 && previewSize.height > 0) {
                            allLayers.forEachIndexed { idx, layer ->
                                val isSel = layer.id != -1L && editState.layers.getOrNull(editState.selectedLayer)?.id == layer.id
                                val visible = outTime?.let { t -> t >= layer.start && t < layer.end } ?: false
                                if (isSel || visible) {
                                    val live = visible && LayerRenderer.isAnimated(layer)
                                    val qt = if (live) ((outTime ?: 0f) * 15f).toInt() else 0
                                    val bmp = remember(layer, previewSize, live, qt) {
                                        if (live) {
                                            LayerRenderer.renderAt(layer, previewSize.width, previewSize.height, qt / 15f)
                                        } else {
                                            LayerRenderer.render(layer, previewSize.width, previewSize.height)
                                        }
                                    }
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(editState.selectedLayer, editState.moveVideo) {
                                    val layerMode = editState.layers.getOrNull(editState.selectedLayer) != null
                                    if (layerMode) {
                                        // Layer chuni hai: drag = move, pinch = size, do ungli = rotate
                                        detectTransformGestures { _, pan, zoom, rot ->
                                            videoViewRef?.pause()
                                            editState.gestureLayer(
                                                pan.x / size.width.coerceAtLeast(1),
                                                pan.y / size.height.coerceAtLeast(1),
                                                zoom, rot
                                            )
                                        }
                                    } else if (editState.moveVideo) {
                                        detectTransformGestures { _, pan, zoom, rot ->
                                            videoViewRef?.pause()
                                            editState.gestureVideo(
                                                pan.x / size.width.coerceAtLeast(1),
                                                pan.y / size.height.coerceAtLeast(1),
                                                zoom, rot
                                            )
                                        }
                                    } else {
                                        detectDragGestures(
                                            onDragStart = { start -> activeStroke = listOf(start) },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                activeStroke = activeStroke + change.position
                                            },
                                            onDragEnd = {
                                                if (activeStroke.size > 1) drawPaths.add(activeStroke)
                                                activeStroke = emptyList()
                                            }
                                        )
                                    }
                                }
                        ) {
                            fun renderStroke(pts: List<Offset>) {
                                if (pts.size < 2) return
                                val path = Path().apply {
                                    moveTo(pts[0].x, pts[0].y)
                                    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                                }
                                drawPath(path, color = FiltromAmber, style = Stroke(width = size.width * 0.012f))
                            }
                            drawPaths.forEach(::renderStroke)
                            renderStroke(activeStroke)

                            // Video zoom/pan/rotate guide: export me frame ka jo hissa dikhega uska dabba
                            val va = Keyframes.interpV(editState.vkf.toList(), outTime ?: 0f, editState.adjust)
                            if (editState.moveVideo || editState.vkf.isNotEmpty() ||
                                va.z != 1f || va.px != 0f || va.py != 0f || va.rot != 0f
                            ) {
                                val ctr = Offset(size.width / 2f, size.height / 2f)
                                val zz = va.z.coerceAtLeast(1f)
                                withTransform({
                                    scale(1f / zz, 1f / zz, ctr)
                                    rotate(-va.rot, ctr)
                                    translate(-va.px * 0.5f * size.width, -va.py * 0.5f * size.height)
                                }) {
                                    drawRect(
                                        color = Color(0xFFF5A524),
                                        style = Stroke(
                                            width = 3f * zz,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f * zz, 12f * zz))
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                val file = File.createTempFile("reel_rec_", ".mp4", context.cacheDir)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                pendingCaptureUri = uri
                                captureVideoLauncher.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("studio_record_video_button")
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Record")
                    }
                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier.weight(1f).testTag("studio_pick_video_button")
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Upload Video")
                    }
                    if (drawPaths.isNotEmpty()) {
                        OutlinedButton(onClick = { drawPaths.clear() }) { Text("Clear Draw") }
                    }
                }

                OutlinedButton(
                    onClick = {
                        multiVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    enabled = !merging && !publishing,
                    modifier = Modifier.fillMaxWidth().testTag("studio_merge_videos_button")
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Merge multiple videos")
                }

                // Filters & Speed
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    CssFilter.NAMES.forEach { f ->
                        FilterChip(selected = filterName == f, onClick = { filterName = f }, label = { Text(f) })
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("0.5x", "1.0x", "1.5x", "2.0x").forEach { sp ->
                        FilterChip(
                            selected = speedLabel == sp,
                            onClick = {
                                speedLabel = sp
                                editState.setAllRates(sp.removeSuffix("x").toFloat())
                            },
                            label = { Text("Whole reel $sp") }
                        )
                    }
                }

                ReelEditorPanel(
                    state = editState,
                    onSeek = { t -> videoViewRef?.seekTo((t * 1000).toInt()) },
                    onAddWatermark = {
                        watermarkPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onTemplate = { t ->
                        editState.applyTemplate(t)
                        filterName = t.filter
                    },
                    onTogglePlay = {
                        videoViewRef?.let { vv -> if (vv.isPlaying) vv.pause() else vv.start() }
                    },
                    toast = { vm.emitToast(it) }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = soundUrl == null && soundName == "Original Audio",
                        onClick = { soundName = "Original Audio"; soundUrl = null },
                        label = { Text("♪ Original Audio") }
                    )
                    // Remix: kisi dusri reel ka sound "Use sound" se aata hai, wo library me na ho to bhi dikhta hai
                    if (soundUrl != null && soundLibrary.none { it.url == soundUrl }) {
                        FilterChip(selected = true, onClick = {}, label = { Text("♪ $soundName") })
                    }
                    soundLibrary.forEach { snd ->
                        FilterChip(
                            selected = soundUrl == snd.url,
                            onClick = { soundName = snd.name; soundUrl = snd.url },
                            label = { Text("♪ ${snd.name}") }
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(com.example.util.L("Keep the original video sound", "Video ki original awaaz rakho"), color = Color.White, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = keepAudio, onCheckedChange = { keepAudio = it })
                }
                if (soundUrl != null) {
                    Text(
                        "Sound start ${"%.1f".format(soundOffset)}" + L("s · loops under the video and is mixed in the export", "s · video ke neeche loop hoti hai, export me mix hogi"),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = soundOffset.coerceIn(0f, 60f),
                        onValueChange = { soundOffset = it },
                        valueRange = 0f..60f
                    )
                }
                if (videoUri != null) {
                    val coverMax = maxOf(editState.outputLength(), 0.5f)
                    Text(
                        com.example.util.L("Cover frame ${"%.1f".format(thumbSec.coerceIn(0f, coverMax))}s (reel thumbnail)", "Cover frame ${"%.1f".format(thumbSec.coerceIn(0f, coverMax))}s (reel ka thumbnail)"),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Slider(
                        value = thumbSec.coerceIn(0f, coverMax),
                        onValueChange = { thumbSec = it },
                        valueRange = 0f..coverMax
                    )
                }

                OutlinedTextField(
                    value = overlayText,
                    onValueChange = { overlayText = it },
                    label = { Text("On-screen text overlay") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("Reel caption (#hashtags)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("reel_caption_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(2000) },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        val uri = videoUri
                        if (uri == null) {
                            vm.emitToast("Please record or pick a video first.")
                            return@OutlinedButton
                        }
                        val szD = previewSize
                        val strokesD = drawPaths.toList().map { st ->
                            st.map { o -> (o.x / szD.width.coerceAtLeast(1)) to (o.y / szD.height.coerceAtLeast(1)) }
                        }
                        val stateJson = ReelEditSerializer.toJson(
                            editState, StudioExtras(soundOffset, keepAudio, thumbSec, strokesD)
                        )
                        val layerBmps = ReelEditSerializer.layerBitmaps(editState)
                        studioScope.launch {
                            val res = withContext(Dispatchers.IO) {
                                runCatching {
                                    draftStore.save(
                                        uri, draftId, caption, filterName, overlayText,
                                        soundName, soundUrl, speedLabel,
                                        if (editState.durationSec > 0f) editState.trimEnd else trimEndSec,
                                        stateJson, layerBmps, description
                                    )
                                }
                            }
                            res.onSuccess {
                                draftId = it.id
                                drafts = draftStore.list()
                                vm.emitToast("Draft saved.")
                            }.onFailure { vm.emitToast(it.message ?: "Draft save failed.") }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save as draft")
                }

                if (drafts.isNotEmpty()) {
                    Text("Drafts (${drafts.size})", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        drafts.forEach { d ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    selected = draftId == d.id,
                                    onClick = {
                                        draftId = d.id
                                        val newUri = Uri.fromFile(java.io.File(d.videoPath))
                                        if (d.hasState) {
                                            if (videoUri == newUri && editState.durationSec > 0f) {
                                                studioScope.launch {
                                                    editState.reset(editState.durationSec)
                                                    restoreDraft(d)
                                                }
                                            } else {
                                                pendingDraft = d
                                            }
                                        }
                                        videoUri = newUri
                                        caption = d.caption
                                        description = d.description
                                        filterName = d.filterName
                                        overlayText = d.overlayText
                                        soundName = d.soundName
                                        soundUrl = d.soundUrl
                                        speedLabel = d.speedLabel
                                        trimEndSec = d.trimEndSec
                                    },
                                    label = { Text(d.caption.ifBlank { "Untitled draft" }.take(18)) }
                                )
                                TextButton(onClick = {
                                    draftStore.delete(d.id)
                                    if (draftId == d.id) draftId = null
                                    drafts = draftStore.list()
                                }) { Text("✕") }
                            }
                        }
                    }
                }

            }
                Button(
                    onClick = {
                        val uri = videoUri
                        if (uri == null) {
                            vm.emitToast("Please record or pick a video first.")
                            return@Button
                        }
                        val layersForExport = listOfNotNull(quickLayer) + editState.layers.toList()
                        val needsExport = editState.isEdited || layersForExport.isNotEmpty() ||
                            drawPaths.isNotEmpty() || filterName != "Normal" ||
                            soundUrl != null || !keepAudio
                        val summary = listOfNotNull(
                            overlayText.takeIf { it.isNotBlank() },
                            if (speedLabel != "1.0x") "Speed $speedLabel" else null
                        ).joinToString(" · ").takeIf { it.isNotBlank() }

                        fun queue(edit: ReelExporter.Request?, draft: String?) {
                            vm.publishReel(
                                videoUri = uri,
                                edit = edit,
                                thumbSec = thumbSec,
                                caption = caption,
                                description = description,
                                filterName = filterName,
                                overlaySummary = summary,
                                soundName = soundName,
                                soundUrl = soundUrl,
                                draftId = draft,
                                onQueued = onDismiss,
                                onError = { publishing = false }
                            )
                        }

                        if (!needsExport) {
                            publishing = true
                            queue(null, draftId)
                            return@Button
                        }

                        val segs = editState.segments()
                        if (segs.isEmpty()) {
                            vm.emitToast(L("No part left.", "Koi part bacha nahi."))
                            return@Button
                        }
                        if (editState.outputLength() > ReelEditMath.MAX_REEL_SEC + 0.5f) {
                            vm.emitToast(L("A reel can be at most ${ReelEditMath.MAX_REEL_SEC.toInt()} seconds. Shorten it with trim/split/speed.", "Reel max ${ReelEditMath.MAX_REEL_SEC.toInt()} sec ki ho sakti hai. Trim/split/speed se chhoti karo."))
                            return@Button
                        }
                        val sz = previewSize
                        val strokes = drawPaths.toList().map { st ->
                            st.map { o -> Pair(o.x / sz.width.coerceAtLeast(1), o.y / sz.height.coerceAtLeast(1)) }
                        }
                        publishing = true
                        // edit beech me ruk jaye to kaam na jaye: pehle draft save
                        val stateJson = ReelEditSerializer.toJson(
                            editState, StudioExtras(soundOffset, keepAudio, thumbSec, strokes)
                        )
                        val layerBmps = ReelEditSerializer.layerBitmaps(editState)
                        studioScope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching {
                                    draftStore.save(
                                        uri, draftId, caption, filterName, overlayText,
                                        soundName, soundUrl, speedLabel, editState.trimEnd,
                                        stateJson, layerBmps, description
                                    )
                                }.getOrNull()
                            }
                            saved?.let { draftId = it.id }
                            val drawing = if (strokes.isNotEmpty()) {
                                withContext(Dispatchers.Default) {
                                    LayerRenderer.renderDrawing(
                                        strokes, FiltromAmber.toArgb(), ReelExporter.OUT_W, ReelExporter.OUT_H
                                    )
                                }
                            } else null
                            queue(
                                ReelExporter.Request(
                                    uri, segs, layersForExport, drawing, filterName,
                                    editState.transition, editState.reverse,
                                    editState.adjust, editState.chroma, editState.vkf.toList(),
                                    events = editState.events.toList(),
                                    soundUrl = soundUrl,
                                    soundOffset = soundOffset,
                                    keepAudio = keepAudio
                                ),
                                saved?.id ?: draftId
                            )
                        }
                    },
                    enabled = !publishing,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(52.dp).testTag("publish_reel_button")
                ) {
                    Text(
                        when {
                            publishing -> L("Starting…", "Shuru ho rahi hai…")
                            else -> "Upload Reel"
                        }
                    )
                }
            }
        }
    }

    if (showMerge) {
        AlertDialog(
            onDismissRequest = { if (!merging) showMerge = false },
            title = { Text("Merge videos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        L("Videos are joined in this order. Use up/down to reorder.", "Videos isi order me ek ke baad ek judengi. Order up/down se badlo."),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Column(
                        modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        mergeUris.forEachIndexed { i, u ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${i + 1}. ${displayNameOf(context, u)}",
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                IconButton(
                                    enabled = !merging && i > 0,
                                    onClick = {
                                        mergeUris = mergeUris.toMutableList().also {
                                            val t = it[i]; it[i] = it[i - 1]; it[i - 1] = t
                                        }
                                    }
                                ) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up") }
                                IconButton(
                                    enabled = !merging && i < mergeUris.lastIndex,
                                    onClick = {
                                        mergeUris = mergeUris.toMutableList().also {
                                            val t = it[i]; it[i] = it[i + 1]; it[i + 1] = t
                                        }
                                    }
                                ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down") }
                                IconButton(
                                    enabled = !merging,
                                    onClick = { mergeUris = mergeUris.toMutableList().also { it.removeAt(i) } }
                                ) { Icon(Icons.Rounded.Close, contentDescription = "Remove") }
                            }
                        }
                    }
                    if (merging) Text(L("Merging… $mergePct%", "Merge ho raha hai… $mergePct%"), style = MaterialTheme.typography.labelLarge)
                }
            },
            confirmButton = {
                Button(
                    enabled = !merging && mergeUris.size >= 2,
                    onClick = {
                        merging = true
                        mergePct = 0
                        mergeJob = studioScope.launch {
                            val res = merger.merge(mergeUris.toList()) { mergePct = it }
                            merging = false
                            res.onSuccess { f ->
                                videoUri = Uri.fromFile(f)
                                mergeUris = emptyList()
                                showMerge = false
                                vm.emitToast(L("Merged. Now edit trim/filter/sound.", "Merge ho gaya. Ab trim/filter/sound edit karo."))
                            }.onFailure { vm.emitToast("Merge fail: ${it.message ?: "unknown error"}") }
                        }
                    }
                ) { Text("Merge (${mergeUris.size})") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        enabled = !merging && mergeUris.size < ReelMerger.MAX_CLIPS,
                        onClick = {
                            multiVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        }
                    ) { Text("Add more") }
                    TextButton(onClick = {
                        if (merging) {
                            mergeJob?.cancel()
                            merging = false
                        } else {
                            mergeUris = emptyList()
                            showMerge = false
                        }
                    }) { Text(if (merging) "Cancel" else "Close") }
                }
            }
        )
    }
}

private fun displayNameOf(context: android.content.Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "Video"
    } catch (_: Exception) {
        "Video"
    }
}

private fun extractVideoThumb(context: android.content.Context, uri: Uri, sec: Float = 0f): Bitmap? {
    return try {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(context, uri)
        val bmp = retriever.getFrameAtTime(
            (sec.coerceAtLeast(0f) * 1_000_000f).toLong(),
            MediaMetadataRetriever.OPTION_CLOSEST
        ) ?: retriever.getFrameAtTime(0)
        retriever.release()
        bmp
    } catch (_: Exception) {
        null
    }
}
