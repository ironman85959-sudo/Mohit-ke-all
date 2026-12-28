package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.FiltromUtils
import com.example.data.model.StoryItem
import com.example.data.model.UiState
import com.example.ui.components.AvatarBadge
import com.example.ui.components.FiltromNetworkOrDataImage
import com.example.ui.theme.FiltromAmber
import com.example.ui.theme.FiltromEmerald
import com.example.ui.theme.FiltromRed
import com.example.ui.viewmodel.FiltromViewModel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class StoryOverlayText(
    val text: String,
    val xFrac: Float = 0.5f,
    val yFrac: Float = 0.45f,
    val colorHex: Int = android.graphics.Color.WHITE
)

@Composable
fun StoryEditorDialog(
    vm: FiltromViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val busy by vm.busy.collectAsStateWithLifecycle()

    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var bgPresetIdx by remember { mutableIntStateOf(0) }
    var filterPreset by remember { mutableStateOf("Normal") }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var transition by remember { mutableStateOf("fade") }
    var soundName by remember { mutableStateOf("None") }
    var closeFriendsOnly by remember { mutableStateOf(false) }

    val stickers = remember { mutableStateListOf<StoryOverlayText>() }
    var newStickerText by remember { mutableStateOf("") }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOptA by remember { mutableStateOf("Yes") }
    var pollOptB by remember { mutableStateOf("No") }
    var askQuestion by remember { mutableStateOf("") }
    var showStickerTools by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedPhotoUri = uri
    }

    val bgPalettes = listOf(
        Pair(0xFF3B4CCA.toInt(), 0xFF1E277A.toInt()),
        Pair(0xFFD6336C.toInt(), 0xFFF5A524.toInt()),
        Pair(0xFF0D9488.toInt(), 0xFF1E293B.toInt()),
        Pair(0xFF7C3AED.toInt(), 0xFFEC4899.toInt())
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0E1222)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Create Story",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                // Story Preview Canvas
                val p = bgPalettes[bgPresetIdx]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(listOf(Color(p.first), Color(p.second)))
                        )
                ) {
                    if (selectedPhotoUri != null) {
                        AsyncImage(
                            model = selectedPhotoUri,
                            contentDescription = "Story background photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    stickers.forEachIndexed { idx, s ->
                        var offsetX by remember(idx) { mutableFloatStateOf(s.xFrac * 240f) }
                        var offsetY by remember(idx) { mutableFloatStateOf(s.yFrac * 260f) }
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                                .pointerInput(idx) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        offsetX = (offsetX + drag.x).coerceIn(10f, 520f)
                                        offsetY = (offsetY + drag.y).coerceIn(10f, 520f)
                                        stickers[idx] = s.copy(
                                            xFrac = (offsetX / 550f).coerceIn(0.1f, 0.85f),
                                            yFrac = (offsetY / 550f).coerceIn(0.1f, 0.85f)
                                        )
                                    }
                                }
                                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(s.text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (pollQuestion.isNotBlank()) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(pollQuestion, color = Color.Black, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(pollOptA.ifBlank { "Yes" }, color = Color(0xFF3B4CCA))
                                    Text("|", color = Color.Gray)
                                    Text(pollOptB.ifBlank { "No" }, color = Color(0xFFD6336C))
                                }
                            }
                        }
                    }
                }

                // Media & Canvas Background Controls
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("story_pick_photo")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Photo")
                    }
                    OutlinedButton(onClick = {
                        selectedPhotoUri = null
                        bgPresetIdx = (bgPresetIdx + 1) % bgPalettes.size
                    }) {
                        Text("Cycle Color")
                    }
                    OutlinedButton(onClick = { showStickerTools = !showStickerTools }) {
                        Text(if (showStickerTools) "Hide Interactive" else "+ Poll / Q&A")
                    }
                }

                // Add Text / Emoji sticker
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newStickerText,
                        onValueChange = { newStickerText = it },
                        placeholder = { Text("Add text or emoji (@tag)...") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Button(onClick = {
                        if (newStickerText.isNotBlank()) {
                            stickers.add(StoryOverlayText(newStickerText.trim()))
                            newStickerText = ""
                        }
                    }) { Text("Add") }
                }

                // Filters & Adjustments
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("Normal", "Vivid", "Mono", "Warm", "Cool").forEach { f ->
                        FilterChip(
                            selected = filterPreset == f,
                            onClick = { filterPreset = f },
                            label = { Text(f) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Brightness", color = Color.White, style = MaterialTheme.typography.labelSmall)
                        Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -60f..60f)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Contrast", color = Color.White, style = MaterialTheme.typography.labelSmall)
                        Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.6f..1.6f)
                    }
                }

                // Music & Transition
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("None", "Golden Hour", "Midnight Glow", "City Walk", "Lo-Fi Drift").forEach { s ->
                        FilterChip(
                            selected = soundName == s,
                            onClick = { soundName = s },
                            label = { Text(if (s == "None") "No Music" else "♪ $s") }
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("fade", "slide", "zoom").forEach { t ->
                        FilterChip(
                            selected = transition == t,
                            onClick = { transition = t },
                            label = { Text("Transition: $t") }
                        )
                    }
                }

                if (showStickerTools) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A2038))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = pollQuestion,
                            onValueChange = { pollQuestion = it },
                            label = { Text("Optional Poll Question") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = pollOptA,
                                onValueChange = { pollOptA = it },
                                label = { Text("Option A") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = pollOptB,
                                onValueChange = { pollOptB = it },
                                label = { Text("Option B") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = askQuestion,
                            onValueChange = { askQuestion = it },
                            label = { Text("Optional Question Box Prompt") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Close Friends Only", color = FiltromEmerald, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = closeFriendsOnly,
                        onCheckedChange = { closeFriendsOnly = it },
                        modifier = Modifier.testTag("story_close_friends_switch")
                    )
                }

                Button(
                    onClick = {
                        val bmp = renderStoryBitmap(
                            context = context,
                            photoUri = selectedPhotoUri,
                            colorA = p.first,
                            colorB = p.second,
                            filterPreset = filterPreset,
                            brightness = brightness,
                            contrast = contrast,
                            stickers = stickers.toList()
                        )
                        vm.publishStoryFromBitmap(
                            bitmap = bmp,
                            transition = transition,
                            soundName = soundName.takeIf { it != "None" },
                            closeFriendsOnly = closeFriendsOnly,
                            pollQuestion = pollQuestion.takeIf { it.isNotBlank() },
                            pollOptionA = pollOptA.takeIf { pollQuestion.isNotBlank() },
                            pollOptionB = pollOptB.takeIf { pollQuestion.isNotBlank() },
                            askQuestion = askQuestion.takeIf { it.isNotBlank() },
                            onDone = onDismiss
                        )
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("publish_story_button")
                ) {
                    Text(if (busy) "Publishing…" else "Share to Story (24h)")
                }
            }
        }
    }
}

private fun renderStoryBitmap(
    context: android.content.Context,
    photoUri: Uri?,
    colorA: Int,
    colorB: Int,
    filterPreset: String,
    brightness: Float,
    contrast: Float,
    stickers: List<StoryOverlayText>
): Bitmap {
    val w = 720
    val h = 1080
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)

    val cm = ColorMatrix()
    when (filterPreset) {
        "Mono" -> cm.setSaturation(0f)
        "Vivid" -> cm.setSaturation(1.45f)
        "Warm" -> cm.setScale(1.12f, 1.02f, 0.88f, 1f)
        "Cool" -> cm.setScale(0.88f, 0.98f, 1.15f, 1f)
    }
    val adjust = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, brightness,
            0f, contrast, 0f, 0f, brightness,
            0f, 0f, contrast, 0f, brightness,
            0f, 0f, 0f, 1f, 0f
        )
    )
    cm.postConcat(adjust)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(cm)
    }

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            colorA, colorB, android.graphics.Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

    if (photoUri != null) {
        try {
            val raw = context.contentResolver.openInputStream(photoUri)?.use { BitmapFactory.decodeStream(it) }
            if (raw != null) {
                val scale = maxOf(w.toFloat() / raw.width, h.toFloat() / raw.height)
                val dw = raw.width * scale
                val dh = raw.height * scale
                val left = (w - dw) / 2f
                val top = (h - dh) / 2f
                val dest = android.graphics.RectF(left, top, left + dw, top + dh)
                canvas.drawBitmap(raw, null, dest, paint)
                raw.recycle()
            }
        } catch (_: Exception) {
        }
    }

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 54f
        isFakeBoldText = true
        setShadowLayer(8f, 0f, 3f, android.graphics.Color.BLACK)
    }
    stickers.forEach { st ->
        canvas.drawText(st.text, st.xFrac * w, st.yFrac * h, textPaint)
    }
    return out
}

@Composable
fun StoryViewerDialog(
    vm: FiltromViewModel,
    stories: List<StoryItem>,
    onDismiss: () -> Unit,
    onOpenProfile: (String) -> Unit
) {
    var index by remember { mutableIntStateOf(0) }
    val activeStory = stories.getOrNull(index)
    if (activeStory == null) {
        onDismiss()
        return
    }

    val highlightsState by vm.highlightsState.collectAsStateWithLifecycle()
    val answers by vm.activeStoryAnswers.collectAsStateWithLifecycle()
    val myHighlights = (highlightsState as? UiState.Success)?.data
        ?.filter { it.userId == vm.currentUserId } ?: emptyList()

    var replyText by remember { mutableStateOf("") }
    var answerText by remember { mutableStateOf("") }
    var showInsights by remember { mutableStateOf(false) }
    var showHighlightDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeStory.id) {
        vm.markStoryViewed(activeStory)
        vm.watchStoryDetails(activeStory)
        delay(6500)
        if (index + 1 < stories.size) index++ else onDismiss()
    }

    val isMine = activeStory.userId == vm.currentUserId
    val liked = vm.currentUserId in activeStory.likes

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (!activeStory.imageUrl.isNullOrBlank()) {
                FiltromNetworkOrDataImage(
                    model = activeStory.imageUrl,
                    contentDescription = "Story media",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            val storyVideo = activeStory.videoUrl
            if (!storyVideo.isNullOrBlank()) {
                val videoContext = androidx.compose.ui.platform.LocalContext.current
                val player = androidx.compose.runtime.remember(storyVideo) {
                    com.example.util.ReelCache.player(videoContext).apply {
                        repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
                        setMediaItem(androidx.media3.common.MediaItem.fromUri(com.example.util.ReelCache.playUrl(storyVideo)))
                        prepare()
                        playWhenReady = true
                    }
                }
                androidx.compose.runtime.DisposableEffect(player) { onDispose { player.release() } }
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        androidx.media3.ui.PlayerView(ctx).apply { useController = false; isClickable = false }
                    },
                    update = { it.player = player },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Tap zones for Prev/Next
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { if (index > 0) index-- }
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { if (index + 1 < stories.size) index++ else onDismiss() }
                )
            }

            // Top progress & header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stories.forEachIndexed { i, _ ->
                        LinearProgressIndicator(
                            progress = { if (i <= index) 1f else 0.15f },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.clickable {
                            onDismiss()
                            onOpenProfile(activeStory.userId)
                        }
                    ) {
                        AvatarBadge(
                            userId = activeStory.userId,
                            name = activeStory.authorName,
                            colorHex = activeStory.authorColor,
                            photoUrl = activeStory.authorPhoto,
                            size = 36.dp
                        )
                        Column {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(activeStory.authorName, color = Color.White, fontWeight = FontWeight.Bold)
                                if (activeStory.closeFriendsOnly) {
                                    Surface(color = FiltromEmerald, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            "Close Friends",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(FiltromUtils.formatTimeAgo(activeStory.createdAt), color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                                activeStory.soundName?.let { s ->
                                    Text("♪ $s", color = FiltromAmber, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    Row {
                        if (isMine) {
                            IconButton(onClick = { showHighlightDialog = true }) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save highlight", tint = Color.White)
                            }
                            IconButton(onClick = { showInsights = true }) {
                                Icon(Icons.Rounded.Visibility, contentDescription = "Story insights", tint = Color.White)
                            }
                            IconButton(onClick = {
                                vm.deleteStory(activeStory.id)
                                onDismiss()
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete story", tint = Color.White)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close story", tint = Color.White)
                        }
                    }
                }
            }

            // Interactive stickers + Bottom Reply Bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!activeStory.pollQuestion.isNullOrBlank()) {
                    val optA = activeStory.pollOptionA ?: "Yes"
                    val optB = activeStory.pollOptionB ?: "No"
                    val votes = activeStory.pollVotes
                    val myVote = (votes[vm.currentUserId] as? Number)?.toInt()
                    Surface(color = Color.White.copy(alpha = 0.94f), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(activeStory.pollQuestion, color = Color.Black, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { vm.voteStoryPoll(activeStory, 0) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("${if (myVote == 0) "✓ " else ""}$optA (${votes.values.count { (it as? Number)?.toInt() == 0 }})")
                                }
                                OutlinedButton(
                                    onClick = { vm.voteStoryPoll(activeStory, 1) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("${if (myVote == 1) "✓ " else ""}$optB (${votes.values.count { (it as? Number)?.toInt() == 1 }})")
                                }
                            }
                        }
                    }
                }

                if (!activeStory.askQuestion.isNullOrBlank() && !isMine) {
                    Surface(color = Color.White.copy(alpha = 0.94f), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(activeStory.askQuestion, color = Color.Black, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = answerText,
                                    onValueChange = { answerText = it },
                                    placeholder = { Text("Send answer…") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                Button(onClick = {
                                    vm.submitStoryAnswer(activeStory, answerText)
                                    answerText = ""
                                }) { Text("Send") }
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text("Reply to story…", color = Color.LightGray) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    IconButton(onClick = { vm.toggleStoryLike(activeStory) }) {
                        Icon(
                            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like story",
                            tint = if (liked) FiltromRed else Color.White
                        )
                    }
                    IconButton(onClick = {
                        if (replyText.isNotBlank()) {
                            vm.addStoryComment(activeStory.id, replyText)
                            replyText = ""
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send reply", tint = Color.White)
                    }
                }
            }
        }
    }

    if (showInsights) {
        AlertDialog(
            onDismissRequest = { showInsights = false },
            title = { Text("Story Insights") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Views: ${activeStory.views.size}  ·  Likes: ${activeStory.likes.size}")
                    if (answers.isNotEmpty()) {
                        Text("Question Box Answers:", fontWeight = FontWeight.Bold)
                        answers.forEach { a ->
                            Text("• @${a.authorName}: ${a.text}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInsights = false }) { Text("Close") } }
        )
    }

    if (showHighlightDialog) {
        var newTitle by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showHighlightDialog = false },
            title = { Text("Save to Profile Highlight") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    myHighlights.forEach { hl ->
                        OutlinedButton(
                            onClick = {
                                vm.saveStoryToHighlight(hl.title, activeStory, hl)
                                showHighlightDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(hl.title) }
                    }
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        placeholder = { Text("New highlight title…") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newTitle.isNotBlank()) {
                        vm.saveStoryToHighlight(newTitle, activeStory, null)
                        showHighlightDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showHighlightDialog = false }) { Text("Cancel") } }
        )
    }
}
