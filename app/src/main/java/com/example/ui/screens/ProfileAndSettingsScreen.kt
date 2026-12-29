package com.example.ui.screens

import com.example.util.L
import com.example.util.AppLang
import com.example.util.tr
import androidx.compose.animation.core.animateFloat
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.HighlightItem
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GlowName
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.rememberAvatarGlow
import com.example.ui.components.rememberGlowModifier
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FiltromNetworkOrDataImage
import com.example.ui.components.FullImageDialog
import com.example.ui.components.InviteQrPattern
import com.example.ui.components.LoadingCenter
import com.example.ui.theme.FiltromAmber
import com.example.ui.theme.FiltromRed
import com.example.ui.viewmodel.FiltromViewModel

@Composable
fun ProfileScreen(
    vm: FiltromViewModel,
    targetUserId: String,
    isOtherUserView: Boolean,
    onBack: () -> Unit,
    onMessageUser: (String) -> Unit,
    onOpenGames: () -> Unit,
    onOpenReels: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isOtherUserView) {
        BackHandler(onBack = onBack)
    }

    val meState by vm.currentUserState.collectAsStateWithLifecycle()
    val usersState by vm.usersState.collectAsStateWithLifecycle()
    val postsState by vm.postsState.collectAsStateWithLifecycle()
    val reelsState by vm.reelsState.collectAsStateWithLifecycle()
    val highlightsState by vm.highlightsState.collectAsStateWithLifecycle()
    val prefsState by vm.privatePrefsState.collectAsStateWithLifecycle()

    val me = (meState as? UiState.Success)?.data
    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val prefs = (prefsState as? UiState.Success)?.data
    val allPosts = (postsState as? UiState.Success)?.data ?: emptyList()
    val allReels = (reelsState as? UiState.Success)?.data ?: emptyList()
    val allHighlights = (highlightsState as? UiState.Success)?.data ?: emptyList()

    val isMe = targetUserId == vm.currentUserId
    val profile = if (isMe) me else users.firstOrNull { it.userId == targetUserId }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showInsightsDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var activeHighlight by remember { mutableStateOf<HighlightItem?>(null) }
    var activeMenu by remember { mutableStateOf(false) }
    var previewImg by remember { mutableStateOf<String?>(null) }
    var selectedFolderFilter by remember { mutableStateOf<String?>(null) }

    if (profile == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingCenter()
        }
        return
    }

    val userPosts = allPosts
        .filter { it.userId == profile.userId || (it.collabUid == profile.userId && it.collabAccepted) }
        .sortedByDescending { it.id in profile.pins }
    val userReels = allReels.filter { it.userId == profile.userId }
    val userHighlights = allHighlights.filter { it.userId == profile.userId }
    val followerCount = users.count { profile.userId in it.following || it.userId in profile.approved }
    val followingCount = profile.following.size

    val canViewContent = isMe || !profile.privateProfile || vm.isFollowingUser(profile)

    // Coin store: banner / theme / badges
    val eco = remember { com.example.data.repository.EconomyRepository() }
    val style by remember(profile.userId) { eco.observeStyle(profile.userId) }
        .collectAsStateWithLifecycle(initialValue = com.example.data.model.ProfileStyle())
    val storeItems by remember { eco.observeStore() }
        .collectAsStateWithLifecycle(initialValue = emptyList<com.example.data.model.StoreItem>())
    val bannerItem = storeItems.firstOrNull { it.id == style.bannerId && it.type == "banner" }
    val themeItem = storeItems.firstOrNull { it.id == style.themeId && it.type == "theme" }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isOtherUserView) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text("@${profile.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Header Card
        item {
            val cardGlow = rememberGlowModifier(profile.glow, 22.dp, 14.dp)
            val btnGlow = rememberGlowModifier(profile.glow, 20.dp, 7.dp)
            val avGlow = rememberAvatarGlow(profile.glow)
            val themeBg = if (themeItem != null) Modifier.background(themeBrush(themeItem), RoundedCornerShape(22.dp)) else Modifier
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = if (themeItem != null) Color.Transparent else MaterialTheme.colorScheme.surface,
                contentColor = if (themeItem != null) Color.White else MaterialTheme.colorScheme.onSurface,
                tonalElevation = if (themeItem != null) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth().then(cardGlow).then(themeBg)
            ) {
                Box {
                if (bannerItem != null) {
                    // Banner poora card me ghul jaata hai: edge-to-edge, neeche transparent fade, halka slow zoom
                    val zoomAnim = androidx.compose.animation.core.rememberInfiniteTransition(label = "bannerZoom")
                    val zoom by zoomAnim.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.1f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            animation = androidx.compose.animation.core.tween(
                                durationMillis = 14000,
                                easing = androidx.compose.animation.core.LinearEasing
                            ),
                            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
                        ),
                        label = "bannerZoomValue"
                    )
                    // Banner par chalti hui chamak
                    val shine by zoomAnim.animateFloat(
                        initialValue = -0.6f,
                        targetValue = 1.8f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            animation = androidx.compose.animation.core.tween(
                                durationMillis = 3800,
                                easing = androidx.compose.animation.core.LinearEasing
                            )
                        ),
                        label = "bannerShine"
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(210.dp)
                            .graphicsLayer {
                                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                            }
                            .drawWithContent {
                                drawContent()
                                val x = size.width * shine
                                drawRect(
                                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                        listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent),
                                        start = androidx.compose.ui.geometry.Offset(x, 0f),
                                        end = androidx.compose.ui.geometry.Offset(x + size.width * 0.35f, size.height * 0.6f)
                                    )
                                )
                                drawRect(
                                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                        0f to Color.Black,
                                        0.38f to Color.Black,
                                        0.72f to Color.Black.copy(alpha = 0.45f),
                                        1f to Color.Transparent
                                    ),
                                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                                )
                            }
                    ) {
                        coil.compose.AsyncImage(
                            model = bannerItem.imageUrl, contentDescription = bannerItem.name,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom }
                        )
                        Box(
                            Modifier.fillMaxSize().background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(Color(0x66000000), Color.Transparent)
                                )
                            )
                        )
                    }
                }
                Column(
                    modifier = Modifier.padding(
                        start = 16.dp, end = 16.dp, bottom = 16.dp,
                        top = if (bannerItem != null) 136.dp else 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f).then(btnGlow)
                        ) {
                            AvatarBadge(profile.name, profile.color, profile.photoUrl, size = 68.dp, modifier = avGlow)
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GlowName(profile.name, profile.glow)
                                    if (profile.verified) VerifiedBadge(20.dp)
                                    if (profile.privateProfile) {
                                        Icon(Icons.Rounded.Lock, contentDescription = "Private", modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (profile.bio.isNotBlank()) {
                                    Text(profile.bio, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (style.premium || style.badges.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (style.premium) {
                                            Text(tr("💎 Premium"), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                                modifier = Modifier.background(Color(0x33FFD740), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
                                        }
                                        style.badges.forEach { b ->
                                            Text(b, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                                modifier = Modifier.background(Color(0x33FFFFFF), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                if (profile.streak > 0) {
                                    Text("🔥 ${profile.streak} day dream streak", style = MaterialTheme.typography.labelSmall, color = FiltromAmber)
                                }
                            }
                        }

                        if (!isMe) {
                            Box {
                                IconButton(onClick = { activeMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "User options")
                                }
                                DropdownMenu(expanded = activeMenu, onDismissRequest = { activeMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (vm.isMutedUser(profile.userId)) "Unmute" else "Mute") },
                                        onClick = { activeMenu = false; vm.togglePrivateList("muted", profile.userId) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("Restrict comments")) },
                                        onClick = { activeMenu = false; vm.togglePrivateList("restricted", profile.userId) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (vm.isBlockedUser(profile.userId)) "Unblock" else "Block", color = MaterialTheme.colorScheme.error) },
                                        onClick = { activeMenu = false; vm.togglePrivateList("blocked", profile.userId) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("Report user"), color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            activeMenu = false
                                            vm.submitReport("user", profile.userId, profile.userId, profile.name, "Profile report")
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Metrics row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        MetricStat("${userPosts.size}", "Posts")
                        MetricStat("$followerCount", "Followers")
                        MetricStat("$followingCount", "Following")
                    }

                    // Action Buttons
                    if (isMe) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showEditDialog = true },
                                modifier = Modifier.weight(1f).then(btnGlow).testTag("edit_profile_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("Edit"))
                            }
                            OutlinedButton(
                                onClick = { showInsightsDialog = true },
                                modifier = Modifier.weight(1f).then(btnGlow).testTag("insights_button")
                            ) {
                                Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("Insights"))
                            }
                            OutlinedButton(
                                onClick = { showInviteDialog = true },
                                modifier = Modifier.weight(1f).then(btnGlow).testTag("invite_qr_button")
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("QR"))
                            }
                        }
                        Button(
                            onClick = onOpenGames,
                            modifier = Modifier.fillMaxWidth().then(btnGlow).testTag("open_arcade_games_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = FiltromAmber, contentColor = Color(0xFF1B2340))
                        ) {
                            Icon(Icons.Rounded.SportsEsports, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Play Offline Arcade Games"), fontWeight = FontWeight.Bold)
                        }
                    } else {
                        val following = vm.isFollowingUser(profile)
                        val requested = vm.currentUserId in profile.requested
                        GiftButton(profile.userId)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { vm.toggleFollow(profile) },
                                modifier = Modifier.weight(1f).then(btnGlow)
                            ) {
                                Text(
                                    when {
                                        following -> "Following"
                                        requested -> "Requested"
                                        else -> "Follow"
                                    }
                                )
                            }
                            OutlinedButton(
                                onClick = { onMessageUser(profile.userId) },
                                modifier = Modifier.weight(1f).then(btnGlow)
                            ) {
                                Text(tr("Message"))
                            }
                        }
                    }
                }
                }
            }
        }

        // Story Highlights
        if (userHighlights.isNotEmpty() && canViewContent) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(userHighlights, key = { it.id }) { hl ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { activeHighlight = hl }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Star, contentDescription = hl.title, tint = FiltromAmber)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(hl.title, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        if (!canViewContent) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Lock,
                    title = tr("This account is private"),
                    subtitle = "Follow @${profile.name} to see their posts, highlights, and reels."
                )
            }
        } else {
            item {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Posts (${userPosts.size})") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Reels (${userReels.size})") })
                    if (isMe) {
                        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(tr("Saved")) })
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    if (userPosts.isEmpty()) {
                        item {
                            EmptyStateCard(Icons.Rounded.Edit, "No posts yet", "Posts shared by @${profile.name} show up here.")
                        }
                    } else {
                        items(userPosts, key = { "prof_${it.id}" }) { post ->
                            val isSaved = "post_${post.id}" in (prefs?.savedKeys ?: emptyList())
                            val isPinned = post.id in profile.pins
                            PostCard(
                                post = post,
                                currentUserId = vm.currentUserId,
                                collabName = null,
                                isSaved = isSaved,
                                isPinned = isPinned,
                                onAuthorClick = {},
                                onHashtagClick = {},
                                onLike = { vm.togglePostLike(post) },
                                onVotePoll = { vm.votePostPoll(post, it) },
                                onOpenComments = {},
                                onShare = {},
                                onSave = { vm.toggleSaveItem("post_${post.id}") },
                                onSaveToFolder = {},
                                onAcceptCollab = { vm.acceptPostCollab(post.id) },
                                onPinToggle = { vm.togglePin(post.id) },
                                onEdit = {},
                                onArchive = { vm.setPostArchived(post.id, true) },
                                onDelete = { vm.deletePost(post.id) },
                                onHide = { vm.hidePostLocally(post.id) },
                                onMuteAuthor = { vm.togglePrivateList("muted", post.userId) },
                                onBlockAuthor = { vm.togglePrivateList("blocked", post.userId) },
                                onReport = {},
                                onPreviewImage = { previewImg = it }
                            )
                        }
                    }
                }
                1 -> {
                    if (userReels.isEmpty()) {
                        item { EmptyStateCard(Icons.Rounded.BarChart, "No reels yet", "Reels published by @${profile.name} appear here.") }
                    } else {
                        items(userReels, key = { "preel_${it.id}" }) { reel ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenReels)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(reel.caption.ifBlank { "Untitled Reel" }, fontWeight = FontWeight.Bold)
                                        Text("${reel.views.size} views · ♥ ${reel.likes.size}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (isMe) {
                                        IconButton(onClick = { vm.deleteReel(reel.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reel")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val folderNames = prefs?.folders?.keys?.toList() ?: emptyList()
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = selectedFolderFilter == null,
                                onClick = { selectedFolderFilter = null },
                                label = { Text(tr("All Saved")) }
                            )
                            folderNames.forEach { fname ->
                                FilterChip(
                                    selected = selectedFolderFilter == fname,
                                    onClick = { selectedFolderFilter = fname },
                                    label = { Text(fname) }
                                )
                            }
                        }
                    }
                    val keys = if (selectedFolderFilter == null) {
                        prefs?.savedKeys ?: emptyList()
                    } else {
                        prefs?.folders?.get(selectedFolderFilter) ?: emptyList()
                    }
                    val savedPosts = allPosts.filter { "post_${it.id}" in keys }
                    val savedReels = allReels.filter { "reel_${it.id}" in keys }
                    items(savedReels.size) { i ->
                        val r = savedReels[i]
                        val opener = androidx.compose.ui.platform.LocalUriHandler.current
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { opener.openUri(r.videoUrl) }, modifier = Modifier.weight(1f)) {
                                Text("Reel by ${r.authorName}: ${r.caption.take(40)}")
                            }
                            IconButton(onClick = { vm.toggleSaveItem("reel_${r.id}") }) {
                                Icon(Icons.Rounded.Bookmark, contentDescription = "Unsave")
                            }
                        }
                    }
                    if (savedPosts.isEmpty() && savedReels.isEmpty()) {
                        item {
                            EmptyStateCard(Icons.Rounded.Bookmark, "Nothing saved here", "Bookmark posts or reels to organize them into folders.")
                        }
                    } else {
                        items(savedPosts, key = { "sav_${it.id}" }) { p ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("@${p.authorName}", fontWeight = FontWeight.Bold)
                                        Text(p.text.ifBlank { "Photo post" }, style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = { vm.toggleSaveItem("post_${p.id}") }) {
                                        Icon(Icons.Rounded.Bookmark, contentDescription = "Unsave", tint = FiltromAmber)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog && me != null) {
        var nameInput by remember(me.name) { mutableStateOf(me.name) }
        var bioInput by remember(me.bio) { mutableStateOf(me.bio) }
        var privateInput by remember(me.privateProfile) { mutableStateOf(me.privateProfile) }
        var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
        // Screen par DD-MM, database me MM-DD
        var birthdayInput by remember(me.birthday) {
            mutableStateOf(me.birthday.split("-").reversed().joinToString("-"))
        }
        val birthdayMatch = Regex("(\\d{1,2})-(\\d{1,2})").matchEntire(birthdayInput.trim())
        val birthdayValue = birthdayMatch?.let {
            val day = it.groupValues[1].toInt()
            val month = it.groupValues[2].toInt()
            val maxDay = listOf(31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31).getOrNull(month - 1) ?: 0
            if (day in 1..maxDay) String.format(java.util.Locale.US, "%02d-%02d", month, day) else null
        } ?: if (birthdayInput.isBlank()) "" else null
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) pickedPhotoUri = uri
        }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(tr("Edit Profile")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text(if (pickedPhotoUri != null) "New Avatar Ready" else "Change Avatar Photo")
                    }
                    OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text(tr("Username")) }, singleLine = true)
                    OutlinedTextField(value = bioInput, onValueChange = { bioInput = it }, label = { Text(tr("Bio")) }, maxLines = 3)
                    OutlinedTextField(
                        value = birthdayInput,
                        onValueChange = { birthdayInput = it.take(5) },
                        label = { Text(tr("Birthday (DD-MM)")) },
                        isError = birthdayValue == null,
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("Private Account"))
                        Switch(checked = privateInput, onCheckedChange = { privateInput = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.updateProfile(nameInput, bioInput, pickedPhotoUri, privateInput, birthdayValue)
                    showEditDialog = false
                }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text(tr("Cancel")) } }
        )
    }

    if (showInsightsDialog) {
        val totalLikes = userPosts.sumOf { it.likes.size } + userReels.sumOf { it.likes.size }
        val totalViews = userReels.sumOf { it.views.size }
        val primaryBarColor = MaterialTheme.colorScheme.primary
        val barValues = remember(userPosts, userReels) {
            listOf(
                (totalLikes / 3).coerceAtLeast(2),
                (totalLikes / 2).coerceAtLeast(3),
                (userPosts.size * 2).coerceAtLeast(2),
                (totalViews / 2).coerceAtLeast(4),
                (followerCount + 2),
                (totalLikes + 1),
                (totalLikes + userPosts.size + 3)
            )
        }
        AlertDialog(
            onDismissRequest = { showInsightsDialog = false },
            title = { Text(tr("Creator Insights")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Posts: ${userPosts.size}  ·  Reels: ${userReels.size}")
                    Text("Total Likes: $totalLikes  ·  Reel Views: $totalViews")
                    Text(tr("7-Day Engagement Trend"), style = MaterialTheme.typography.labelLarge)
                    Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                        val maxVal = (barValues.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
                        val slot = size.width / barValues.size
                        barValues.forEachIndexed { idx, v ->
                            val bh = (v / maxVal) * (size.height - 16f)
                            drawRoundRect(
                                color = primaryBarColor,
                                topLeft = Offset(idx * slot + slot * 0.2f, size.height - bh),
                                size = Size(slot * 0.6f, bh),
                                cornerRadius = CornerRadius(10f, 10f)
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInsightsDialog = false }) { Text(tr("Done")) } }
        )
    }

    if (showInviteDialog) {
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current
        val inviteLink = com.example.util.AppLinks.userLink(profile.userId)
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text(tr("Invite to Filtrom")) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InviteQrPattern(inviteText = inviteLink)
                    Text("@${profile.name}", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            clipboard.setText(AnnotatedString(inviteLink))
                            vm.emitToast("Invite link copied!")
                        }) { Text(tr("Copy Link")) }
                        Button(onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, "Join me on Filtrom! $inviteLink")
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Filtrom Invite"))
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("Share"))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInviteDialog = false }) { Text(tr("Close")) } }
        )
    }

    activeHighlight?.let { hl ->
        AlertDialog(
            onDismissRequest = { activeHighlight = null },
            title = { Text(hl.title) },
            text = {
                val firstImg = hl.items.firstOrNull()?.get("imageUrl")?.toString()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${hl.items.size} saved story slide(s)")
                    if (!firstImg.isNullOrBlank()) {
                        FiltromNetworkOrDataImage(
                            model = firstImg,
                            contentDescription = hl.title,
                            modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp))
                        )
                    }
                }
            },
            confirmButton = {
                Row {
                    if (isMe) {
                        TextButton(onClick = {
                            vm.deleteHighlight(hl.id)
                            activeHighlight = null
                        }) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { activeHighlight = null }) { Text(tr("Close")) }
                }
            }
        )
    }

    previewImg?.let { FullImageDialog(imageUrl = it, onDismiss = { previewImg = null }) }
}

@Composable
private fun MetricStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SettingsScreen(
    vm: FiltromViewModel,
    onBack: () -> Unit,
    onOpenGames: () -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val meState by vm.currentUserState.collectAsStateWithLifecycle()
    val prefsState by vm.privatePrefsState.collectAsStateWithLifecycle()
    val usersState by vm.usersState.collectAsStateWithLifecycle()
    val archivedState by vm.archivedPostsState.collectAsStateWithLifecycle()
    val localPrefs by vm.localPrefs.collectAsStateWithLifecycle()

    val me = (meState as? UiState.Success)?.data
    val prefs = (prefsState as? UiState.Success)?.data
    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val archived = (archivedState as? UiState.Success)?.data ?: emptyList()

    var activeListManager by remember { mutableStateOf<String?>(null) }
    var showWordFilterDialog by remember { mutableStateOf(false) }
    var showArchiveDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(tr("Settings"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        // Language
        val langContext = androidx.compose.ui.platform.LocalContext.current
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Language"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                AppLang.options.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (code, name) ->
                            FilterChip(
                                selected = AppLang.code == code,
                                onClick = { AppLang.set(langContext, code) },
                                label = { Text(name) }
                            )
                        }
                    }
                }
            }
        }

        // App lock
        val lockContext = androidx.compose.ui.platform.LocalContext.current
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("🔒 App lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Switch(
                    checked = com.example.util.AppLock.enabled,
                    onCheckedChange = {
                        if (!com.example.util.AppLock.set(lockContext, it)) {
                            android.widget.Toast.makeText(lockContext, "Pehle phone me screen lock lagao.", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                )
            }
        }

        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("💬 Chat lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Switch(
                    checked = com.example.util.AppLock.chatEnabled,
                    onCheckedChange = {
                        if (!com.example.util.AppLock.setChat(lockContext, it)) {
                            android.widget.Toast.makeText(lockContext, "Pehle phone me screen lock lagao.", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                )
            }
        }

        // Appearance & Data
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Appearance & Data"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (mode, label) ->
                        FilterChip(
                            selected = localPrefs.darkMode == mode,
                            onClick = { vm.setDarkMode(mode) },
                            label = { Text(tr(label)) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(tr("Data Saver Mode"), style = MaterialTheme.typography.bodyMedium)
                        Text(tr("Lower upload photo quality"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = localPrefs.dataSaver, onCheckedChange = { vm.setDataSaver(it) })
                }
            }
        }

        // Privacy & Safety
        if (prefs != null && me != null) {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Privacy & Messaging"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("Private Account"))
                        Switch(
                            checked = me.privateProfile,
                            onCheckedChange = { vm.updateProfile(me.name, me.bio, null, it) }
                        )
                    }
                    Text(tr("Who can message me:"), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("all" to "Everyone", "fol" to "Following", "none" to "Nobody").forEach { (k, label) ->
                            FilterChip(
                                selected = prefs.msgPolicy == k,
                                onClick = { vm.updateMessagingSettings(k, prefs.showOnline, prefs.enableNotif) },
                                label = { Text(tr(label)) }
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Show Active Online Status"))
                        Switch(checked = prefs.showOnline, onCheckedChange = { vm.updateMessagingSettings(prefs.msgPolicy, it, prefs.enableNotif) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Enable Activity Alerts"))
                        Switch(checked = prefs.enableNotif, onCheckedChange = { vm.updateMessagingSettings(prefs.msgPolicy, prefs.showOnline, it) })
                    }
                }
            }

            // Audience & Lists
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Safety & Lists"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { activeListManager = "closeFriends" }, modifier = Modifier.fillMaxWidth()) {
                        Text("Close Friends (${prefs.closeFriends.size})")
                    }
                    OutlinedButton(onClick = { activeListManager = "blocked" }, modifier = Modifier.fillMaxWidth()) {
                        Text("Blocked Users (${prefs.blocked.size})")
                    }
                    OutlinedButton(onClick = { activeListManager = "muted" }, modifier = Modifier.fillMaxWidth()) {
                        Text("Muted Users (${prefs.muted.size})")
                    }
                    OutlinedButton(onClick = { activeListManager = "restricted" }, modifier = Modifier.fillMaxWidth()) {
                        Text("Restricted Users (${prefs.restricted.size})")
                    }
                    OutlinedButton(onClick = { showWordFilterDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Comment Word Filter (${prefs.commentFilterWords.size})")
                    }
                    OutlinedButton(onClick = { showArchiveDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Archived Posts (${archived.size})")
                    }
                }
            }
        }

        if (vm.isAdmin()) {
            var showAdminPanel by remember { mutableStateOf(false) }
            androidx.compose.material3.Button(
                onClick = { showAdminPanel = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                val pending = pendingPayments()
                Text(if (pending > 0) "Open Admin Panel  ·  🔔 $pending payment" else "Open Admin Panel")
            }
            if (showAdminPanel) AdminPanelDialog(vm = vm, onDismiss = { showAdminPanel = false })
            AdminStorageCard(vm = vm, modifier = Modifier.fillMaxWidth())
        }

        AccountSecurityCard(modifier = Modifier.fillMaxWidth())

        CallSettingsCard(modifier = Modifier.fillMaxWidth())

        VerifyRequestCard(vm = vm, modifier = Modifier.fillMaxWidth())

        CoinStoreButton(vm = vm, modifier = Modifier.fillMaxWidth())
        StoreButton(vm = vm)

        // Offline Arcade & Account
        Button(onClick = onOpenGames, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.SportsEsports, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(tr("Offline Arcade Games"))
        }

        OutlinedButton(
            onClick = { vm.signOut(onSignedOut) },
            modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
        ) {
            Text(tr("Log Out"))
        }

        val statsReels by vm.reelsState.collectAsStateWithLifecycle()
        val statsPosts by vm.postsState.collectAsStateWithLifecycle()
        val myReels = (statsReels as? UiState.Success)?.data.orEmpty().filter { it.userId == vm.currentUserId }
        val myPosts = (statsPosts as? UiState.Success)?.data.orEmpty().filter { it.userId == vm.currentUserId }
        var showStats by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        TextButton(onClick = { showStats = true }) { Text("Creator Stats") }
        if (showStats) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showStats = false },
                title = { Text("Creator Stats") },
                text = {
                    Text(
                        "Reels: ${myReels.size}\n" +
                            "Reel views: ${myReels.sumOf { it.views.size }}\n" +
                            "Reel likes: ${myReels.sumOf { it.likes.size }}\n" +
                            "Posts: ${myPosts.size}"
                    )
                },
                confirmButton = { TextButton(onClick = { showStats = false }) { Text("Close") } }
            )
        }
        FontPickerButton()
        InviteButton()
        val historyContext = androidx.compose.ui.platform.LocalContext.current
        var showHistory by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        TextButton(onClick = { showHistory = true }) { Text("Recently Watched") }
        if (showHistory) {
            val items = com.example.data.local.WatchHistory.list(historyContext)
            val opener = androidx.compose.ui.platform.LocalUriHandler.current
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showHistory = false },
                title = { Text("Recently Watched") },
                text = {
                    androidx.compose.foundation.lazy.LazyColumn {
                        if (items.isEmpty()) item { Text(L("Nothing watched yet.", "Abhi kuch nahi dekha.")) }
                        items(items.size) { i ->
                            TextButton(onClick = { opener.openUri(items[i].url) }) {
                                Text("${i + 1}. Reel by ${items[i].author}")
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showHistory = false }) { Text("Close") } },
                dismissButton = {
                    TextButton(onClick = {
                        com.example.data.local.WatchHistory.clear(historyContext)
                        showHistory = false
                    }) { Text("Clear") }
                }
            )
        }
        val legalLinks = androidx.compose.ui.platform.LocalUriHandler.current
        TextButton(onClick = { legalLinks.openUri("https://filtrom-dd311.web.app/privacy.html") }) {
            Text("Privacy Policy")
        }
        TextButton(onClick = { legalLinks.openUri("https://filtrom-dd311.web.app/terms.html") }) {
            Text("Terms & Support")
        }

        TextButton(
            onClick = { showDeleteConfirm = true },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text(tr("Delete Account"), color = MaterialTheme.colorScheme.error)
        }
    }

    activeListManager?.let { field ->
        val currentList = when (field) {
            "closeFriends" -> prefs?.closeFriends ?: emptyList()
            "blocked" -> prefs?.blocked ?: emptyList()
            "muted" -> prefs?.muted ?: emptyList()
            else -> prefs?.restricted ?: emptyList()
        }
        AlertDialog(
            onDismissRequest = { activeListManager = null },
            title = { Text("Manage $field") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(users.filter { it.userId != vm.currentUserId }) { u ->
                        val active = u.userId in currentList
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("@${u.name}")
                            TextButton(onClick = { vm.togglePrivateList(field, u.userId) }) {
                                Text(if (active) "Remove" else "Add")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeListManager = null }) { Text(tr("Done")) } }
        )
    }

    if (showWordFilterDialog && prefs != null) {
        var newWord by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWordFilterDialog = false },
            title = { Text(tr("Hidden Comment Words")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = newWord, onValueChange = { newWord = it }, placeholder = { Text(tr("Word to block")) }, modifier = Modifier.weight(1f), singleLine = true)
                        Button(onClick = {
                            vm.addCommentFilterWord(newWord)
                            newWord = ""
                        }) { Text(tr("Add")) }
                    }
                    prefs.commentFilterWords.forEach { w ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(w)
                            TextButton(onClick = { vm.removeCommentFilterWord(w) }) { Text(tr("Remove")) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showWordFilterDialog = false }) { Text(tr("Done")) } }
        )
    }

    if (showArchiveDialog) {
        AlertDialog(
            onDismissRequest = { showArchiveDialog = false },
            title = { Text(tr("Archived Posts")) },
            text = {
                LazyColumn(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (archived.isEmpty()) {
                        item { Text(tr("No archived posts.")) }
                    } else {
                        items(archived, key = { it.id }) { p ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(p.text.ifBlank { "Photo post" }, modifier = Modifier.weight(1f))
                                TextButton(onClick = { vm.setPostArchived(p.id, false) }) { Text(tr("Restore")) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showArchiveDialog = false }) { Text(tr("Close")) } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tr("Delete Account?")) },
            text = { Text(tr("This deletes your Filtrom profile and signs you out.")) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        vm.deleteAccount(onSignedOut)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FiltromRed)
                ) { Text(tr("Delete")) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(tr("Cancel")) } }
        )
    }
}
