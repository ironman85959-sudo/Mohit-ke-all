package com.example.ui.screens

import androidx.compose.ui.focus.focusRequester
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.FiltromUtils
import com.example.data.model.PostItem
import com.example.data.model.StoryItem
import com.example.data.call.CallManager
import kotlinx.coroutines.launch
import com.example.data.call.LiveManager
import com.example.ui.call.GoLiveBubble
import com.example.ui.call.GoLiveDialog
import com.example.ui.call.LiveBubble
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.AvatarBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FiltromNetworkOrDataImage
import com.example.ui.components.FullImageDialog
import com.example.ui.components.LoadingCenter
import com.example.ui.theme.FiltromAmber
import com.example.ui.theme.FiltromEmerald
import com.example.ui.theme.FiltromRed
import com.example.ui.viewmodel.FiltromViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeFeedScreen(
    vm: FiltromViewModel,
    onOpenProfile: (String) -> Unit,
    onOpenHashtag: (String) -> Unit,
    onOpenStoryEditor: () -> Unit,
    onOpenStoryViewer: (List<StoryItem>) -> Unit,
    modifier: Modifier = Modifier,
    openComposer: Boolean = false,
    onComposerOpened: () -> Unit = {},
    onOpenStudio: () -> Unit = {},
    onOpenGames: () -> Unit = {},
    onOpenDreams: () -> Unit = {}
) {
    val feedListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val composerFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Post box sirf tab dikhta hai jab + se "New post" chuna ho
    var composing by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = composing) { composing = false }
    androidx.compose.runtime.LaunchedEffect(openComposer) {
        if (openComposer) {
            composing = true
            kotlinx.coroutines.delay(100)
            feedListState.scrollToItem(3)
            kotlinx.coroutines.delay(250)
            runCatching { composerFocus.requestFocus() }
            onComposerOpened()
        }
    }
    val meState by vm.currentUserState.collectAsStateWithLifecycle()
    val prefsState by vm.privatePrefsState.collectAsStateWithLifecycle()
    val usersState by vm.usersState.collectAsStateWithLifecycle()
    val postsState by vm.postsState.collectAsStateWithLifecycle()
    val storiesState by vm.storiesState.collectAsStateWithLifecycle()
    val localPrefs by vm.localPrefs.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    val me = (meState as? UiState.Success)?.data
    val prefs = (prefsState as? UiState.Success)?.data
    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val allStories = (storiesState as? UiState.Success)?.data ?: emptyList()

    var feedFilter by remember { mutableStateOf("all") }
    var showNoteDialog by remember { mutableStateOf(false) }
    var activeCommentPost by remember { mutableStateOf<PostItem?>(null) }
    var activeSharePost by remember { mutableStateOf<PostItem?>(null) }
    var activeFolderItemKey by remember { mutableStateOf<String?>(null) }
    var activeEditPost by remember { mutableStateOf<PostItem?>(null) }
    var activeReportPost by remember { mutableStateOf<PostItem?>(null) }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }

    // Post composer state
    val draftPrefs = androidx.compose.ui.platform.LocalContext.current
        .getSharedPreferences("post_draft", android.content.Context.MODE_PRIVATE)
    val draftKey = "text_" + vm.currentUserId
    var composerText by remember { mutableStateOf(draftPrefs.getString(draftKey, "") ?: "") }
    androidx.compose.runtime.SideEffect { draftPrefs.edit().putString(draftKey, composerText).apply() }
    val selectedPhotoUris = remember { mutableStateListOf<Uri>() }
    var showPollBuilder by remember { mutableStateOf(false) }
    val pollOptions = remember { mutableStateListOf("", "") }
    var scheduleMinutes by remember { mutableStateOf<Int?>(null) }
    var collabUid by remember { mutableStateOf<String?>(null) }
    var showCollabPicker by remember { mutableStateOf(false) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        selectedPhotoUris.clear()
        selectedPhotoUris.addAll(uris.take(6))
    }

    val blocked = prefs?.blocked?.toSet() ?: emptySet()
    val muted = prefs?.muted?.toSet() ?: emptySet()
    val hidden = localPrefs.hiddenPostIds
    val nowMs = System.currentTimeMillis()

    LazyColumn(
        state = feedListState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { com.example.ui.intro.HomeHub(onOpenStudio, onOpenGames, onOpenDreams) }

        // 1. 24h Notes Strip
        item {
            val activeNotes = users.filter {
                it.userId !in blocked &&
                    !it.noteText.isNullOrBlank() &&
                    (it.noteExpiresAt ?: 0L) > nowMs
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    val myNoteActive = me != null && !me.noteText.isNullOrBlank() && (me.noteExpiresAt ?: 0L) > nowMs
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .clickable { showNoteDialog = true }
                            .testTag("my_note_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AvatarBadge(
                                name = me?.name ?: "Me",
                                colorHex = me?.color ?: "#3B4CCA",
                                photoUrl = me?.photoUrl,
                                size = 32.dp
                            )
                            Column {
                                Text(
                                    text = if (myNoteActive) "Your note" else "Add 24h note",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (myNoteActive) me.noteText.orEmpty() else "Share a quick thought",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                items(activeNotes.filter { it.userId != me?.userId }, key = { "note_${it.userId}" }) { user ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.clickable { onOpenProfile(user.userId) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AvatarBadge(user.name, user.color, user.photoUrl, size = 30.dp)
                            Column {
                                Text("@${user.name}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    user.noteText.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Stories Strip
        item {
            val groupedStories = allStories
                .filter { it.userId !in blocked }
                .groupBy { it.userId }
            val liveCtx = androidx.compose.ui.platform.LocalContext.current
            val liveScope = androidx.compose.runtime.rememberCoroutineScope()
            val allLives by LiveManager.lives.collectAsStateWithLifecycle()
            val livePeople by CallManager.people.collectAsStateWithLifecycle()
            val liveNow = allLives.filter { LiveManager.fresh(it) && it.host != vm.currentUserId && it.host !in blocked }
            var showGoLive by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            if (showGoLive) GoLiveDialog(vm = vm, onDismiss = { showGoLive = false })
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable(onClick = onOpenStoryEditor)
                            .testTag("add_story_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add Story",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Your Story", style = MaterialTheme.typography.labelSmall)
                    }
                }
                item { GoLiveBubble(onClick = { showGoLive = true }) }
                items(liveNow, key = { "live_${it.host}" }) { l ->
                    LiveBubble(l, livePeople[l.host], onClick = {
                        liveScope.launch {
                            LiveManager.watch(l.host)?.let { android.widget.Toast.makeText(liveCtx, it, android.widget.Toast.LENGTH_SHORT).show() }
                        }
                    })
                }
                items(groupedStories.entries.toList(), key = { "story_ring_${it.key}" }) { (ownerId, ownerStories) ->
                    val first = ownerStories.first()
                    val hasCf = ownerStories.any { it.closeFriendsOnly }
                    val allViewed = ownerStories.all { vm.currentUserId in it.views }
                    val ringColor = when {
                        hasCf -> FiltromEmerald
                        allViewed -> MaterialTheme.colorScheme.outline
                        else -> FiltromAmber
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(68.dp)
                            .clickable { onOpenStoryViewer(ownerStories) }
                    ) {
                        AvatarBadge(
                            userId = first.userId,
                            name = first.authorName,
                            colorHex = first.authorColor,
                            photoUrl = first.authorPhoto,
                            size = 62.dp,
                            ringColor = ringColor
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (ownerId == vm.currentUserId) "You" else first.authorName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item { AnnouncementBanner() }

        // 3. Post Composer Card
        if (composing) item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = composerText,
                        onValueChange = { composerText = it },
                        placeholder = { Text(stringResource(R.string.post_placeholder)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(composerFocus)
                            .testTag("post_composer_input"),
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp)
                    )

                    if (selectedPhotoUris.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(selectedPhotoUris) { uri ->
                                Box(modifier = Modifier.size(72.dp)) {
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = "Selected photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    IconButton(
                                        onClick = { selectedPhotoUris.remove(uri) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(22.dp)
                                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Remove photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showPollBuilder) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Poll Options (2–4)", style = MaterialTheme.typography.labelMedium)
                            pollOptions.forEachIndexed { idx, opt ->
                                OutlinedTextField(
                                    value = opt,
                                    onValueChange = { pollOptions[idx] = it },
                                    placeholder = { Text("Option ${idx + 1}") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (pollOptions.size < 4) {
                                    TextButton(onClick = { pollOptions.add("") }) { Text("+ Option") }
                                }
                                if (pollOptions.size > 2) {
                                    TextButton(onClick = { pollOptions.removeAt(pollOptions.lastIndex) }) { Text("Remove") }
                                }
                            }
                        }
                    }

                    if (collabUid != null || scheduleMinutes != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            collabUid?.let { cid ->
                                val cname = users.firstOrNull { it.userId == cid }?.name ?: "friend"
                                FilterChip(
                                    selected = true,
                                    onClick = { collabUid = null },
                                    label = { Text("Collab: @$cname ×") }
                                )
                            }
                            scheduleMinutes?.let { mins ->
                                FilterChip(
                                    selected = true,
                                    onClick = { scheduleMinutes = null },
                                    label = { Text("Scheduled +${mins}m ×") }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row {
                            IconButton(
                                onClick = {
                                    multiPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("composer_pick_photos")
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Add photos")
                            }
                            IconButton(
                                onClick = { showPollBuilder = !showPollBuilder },
                                modifier = Modifier.testTag("composer_toggle_poll")
                            ) {
                                Icon(
                                    Icons.Rounded.Poll,
                                    contentDescription = "Toggle poll",
                                    tint = if (showPollBuilder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showCollabPicker = true },
                                modifier = Modifier.testTag("composer_collab_button")
                            ) {
                                Icon(Icons.Rounded.GroupAdd, contentDescription = "Invite collaborator")
                            }
                            IconButton(
                                onClick = {
                                    scheduleMinutes = when (scheduleMinutes) {
                                        null -> 15
                                        15 -> 60
                                        else -> null
                                    }
                                },
                                modifier = Modifier.testTag("composer_schedule_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Schedule,
                                    contentDescription = "Schedule post",
                                    tint = if (scheduleMinutes != null) FiltromAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val cleanedPoll = if (showPollBuilder) {
                                    pollOptions.map { it.trim() }.filter { it.isNotEmpty() }
                                } else emptyList()
                                val schedAt = scheduleMinutes?.let { nowMs + it * 60_000L }
                                vm.createPost(
                                    text = composerText,
                                    imageUris = selectedPhotoUris.toList(),
                                    pollOptions = cleanedPoll,
                                    scheduledAt = schedAt,
                                    collabUid = collabUid
                                ) {
                                    composerText = ""
                                    selectedPhotoUris.clear()
                                    showPollBuilder = false
                                    pollOptions.clear()
                                    pollOptions.addAll(listOf("", ""))
                                    scheduleMinutes = null
                                    collabUid = null
                                    composing = false
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.testTag("publish_post_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (scheduleMinutes != null) "Schedule" else "Post")
                        }
                    }
                }
            }
        }

        // 4. Filter Chips
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = feedFilter == "all",
                    onClick = { feedFilter = "all" },
                    label = { Text("Everyone") },
                    modifier = Modifier.testTag("feed_filter_all")
                )
                FilterChip(
                    selected = feedFilter == "following",
                    onClick = { feedFilter = "following" },
                    label = { Text("Following") },
                    modifier = Modifier.testTag("feed_filter_following")
                )
            }
        }

        // 5. Feed Posts
        when (val state = postsState) {
            is UiState.Loading -> item { LoadingCenter() }
            is UiState.Error -> item { ErrorStateCard(state.message) }
            is UiState.Success -> {
                val visiblePosts = state.data.filter { post ->
                    if (post.id in hidden) return@filter false
                    if (post.userId in blocked || post.userId in muted) return@filter false
                    val sched = post.scheduledAt ?: 0L
                    if (sched > nowMs && post.userId != vm.currentUserId) return@filter false
                    val author = users.firstOrNull { it.userId == post.userId }
                    if (author?.privateProfile == true &&
                        post.userId != vm.currentUserId &&
                        !vm.isFollowingUser(author)
                    ) return@filter false
                    if (feedFilter == "following") {
                        val followingIds = me?.following.orEmpty()
                        if (post.userId != vm.currentUserId &&
                            post.userId !in followingIds &&
                            author?.approved?.contains(vm.currentUserId) != true
                        ) return@filter false
                    }
                    true
                }

                if (visiblePosts.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.PhotoLibrary,
                            title = stringResource(R.string.empty_feed_title),
                            subtitle = stringResource(R.string.empty_feed_subtitle)
                        )
                    }
                } else {
                    item(key = "feed_ad") { com.example.ui.components.AdBanner() }
                    items(com.example.util.Interests.order("posts", visiblePosts, { it.id }, { it.userId }, { it.text }), key = { it.id }) { post ->
                        val isSaved = "post_${post.id}" in (prefs?.savedKeys ?: emptyList())
                        val isPinned = post.id in (me?.pins ?: emptyList())
                        val collabUser = post.collabUid?.let { cid -> users.firstOrNull { it.userId == cid } }
                        PostCard(
                            post = post,
                            currentUserId = vm.currentUserId,
                            collabName = collabUser?.name,
                            isSaved = isSaved,
                            isPinned = isPinned,
                            onAuthorClick = { onOpenProfile(post.userId) },
                            onHashtagClick = onOpenHashtag,
                            onLike = {
                                if (vm.currentUserId !in post.likes) com.example.util.Interests.learn(post.userId, post.text, 2)
                                vm.togglePostLike(post)
                            },
                            onVotePoll = { idx -> vm.votePostPoll(post, idx) },
                            onOpenComments = {
                                vm.watchPostComments(post.id)
                                activeCommentPost = post
                            },
                            onShare = { activeSharePost = post },
                            onSave = { vm.toggleSaveItem("post_${post.id}") },
                            onSaveToFolder = { activeFolderItemKey = "post_${post.id}" },
                            onAcceptCollab = { vm.acceptPostCollab(post.id) },
                            onPinToggle = { vm.togglePin(post.id) },
                            onEdit = { activeEditPost = post },
                            onArchive = { vm.setPostArchived(post.id, true) },
                            onDelete = { vm.deletePost(post.id) },
                            onHide = { vm.hidePostLocally(post.id) },
                            onMuteAuthor = { vm.togglePrivateList("muted", post.userId) },
                            onBlockAuthor = { vm.togglePrivateList("blocked", post.userId) },
                            onReport = { activeReportPost = post },
                            onPreviewImage = { previewImageUrl = it }
                        )
                    }
                }
            }
        }
    }

    // Dialogs & BottomSheets
    if (showNoteDialog) {
        var noteInput by remember(me?.noteText) { mutableStateOf(me?.noteText.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("24h Note") },
            text = {
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { if (it.length <= 60) noteInput = it },
                    label = { Text("Share a quick status (max 60 chars)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.updateNote(noteInput)
                    showNoteDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (!me?.noteText.isNullOrBlank()) {
                        TextButton(onClick = {
                            vm.updateNote("")
                            showNoteDialog = false
                        }) { Text("Clear") }
                    }
                    TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showCollabPicker) {
        AlertDialog(
            onDismissRequest = { showCollabPicker = false },
            title = { Text("Invite Collaborator") },
            text = {
                LazyColumn(modifier = Modifier.height(240.dp)) {
                    items(users.filter { it.userId != vm.currentUserId && it.userId !in blocked }) { u ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    collabUid = u.userId
                                    showCollabPicker = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AvatarBadge(u.name, u.color, u.photoUrl, size = 34.dp)
                            Text("@${u.name}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCollabPicker = false }) { Text("Close") }
            }
        )
    }

    activeCommentPost?.let { post ->
        val comments by vm.activePostComments.collectAsStateWithLifecycle()
        val restrictedSet = prefs?.restricted?.toSet() ?: emptySet()
        var commentText by remember { mutableStateOf("") }
        var replyToId by remember { mutableStateOf<String?>(null) }
        var replyToAuthor by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(onDismissRequest = { activeCommentPost = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Comments", style = MaterialTheme.typography.titleMedium)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val visibleComments = comments.filter { c ->
                        c.userId == vm.currentUserId ||
                            (c.userId !in blocked && (c.userId !in restrictedSet || post.userId == vm.currentUserId))
                    }
                    if (visibleComments.isEmpty()) {
                        item {
                            Text(
                                "No comments yet. Start the conversation!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(visibleComments, key = { it.id }) { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = if (c.replyToId != null) 24.dp else 0.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AvatarBadge(c.authorName, c.authorColor, null, size = 28.dp, userId = c.userId)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("@${c.authorName}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(FiltromUtils.formatTimeAgo(c.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(c.text, style = MaterialTheme.typography.bodyMedium)
                                TextButton(
                                    onClick = {
                                        replyToId = c.id
                                        replyToAuthor = c.authorName
                                    },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("Reply", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (c.userId == vm.currentUserId || post.userId == vm.currentUserId) {
                                IconButton(
                                    onClick = { vm.deletePostComment(post.id, c.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete comment", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
                if (replyToAuthor != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Replying to @$replyToAuthor", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { replyToId = null; replyToAuthor = null }) { Text("Cancel") }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    OutlinedTextField(
                        value = commentText,
                        onValueChange = { commentText = it },
                        placeholder = { Text("Add a comment...") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    IconButton(
                        onClick = {
                            vm.addPostComment(post, commentText, replyToId)
                            commentText = ""
                            replyToId = null
                            replyToAuthor = null
                        },
                        modifier = Modifier.testTag("send_comment_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send comment")
                    }
                }
            }
        }
    }

    activeSharePost?.let { post ->
        AlertDialog(
            onDismissRequest = { activeSharePost = null },
            title = { Text("Send Post to Friend") },
            text = {
                LazyColumn(modifier = Modifier.height(240.dp)) {
                    items(users.filter { it.userId != vm.currentUserId && it.userId !in blocked }) { u ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.sendDirectMessage(
                                        peerUid = u.userId,
                                        text = "Shared @${post.authorName}'s post: ${post.text.take(80)}",
                                        sharedRef = "post:${post.id}"
                                    )
                                    activeSharePost = null
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AvatarBadge(u.name, u.color, u.photoUrl, size = 34.dp)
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
                            "Check out @${post.authorName}'s post on Filtrom: ${com.example.util.AppLinks.postLink(post.id)}",
                            "Share post"
                        )
                        activeSharePost = null
                    }) { Text("Share link") }
                    TextButton(onClick = { activeSharePost = null }) { Text("Cancel") }
                }
            }
        )
    }

    activeFolderItemKey?.let { key ->
        val folderNames = prefs?.folders?.keys?.toList() ?: emptyList()
        var newFolder by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { activeFolderItemKey = null },
            title = { Text("Save to Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    folderNames.forEach { fname ->
                        val inFolder = key in (prefs?.folders?.get(fname) ?: emptyList())
                        OutlinedButton(
                            onClick = {
                                vm.toggleSaveItem(key, fname)
                                activeFolderItemKey = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (inFolder) "✓ $fname" else fname)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = newFolder,
                            onValueChange = { newFolder = it },
                            placeholder = { Text("New folder name") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(onClick = {
                            vm.createSaveFolder(newFolder)
                            newFolder = ""
                        }) { Text("Add") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeFolderItemKey = null }) { Text("Done") } }
        )
    }

    activeEditPost?.let { post ->
        var edited by remember(post.id) { mutableStateOf(post.text) }
        AlertDialog(
            onDismissRequest = { activeEditPost = null },
            title = { Text("Edit Post") },
            text = {
                OutlinedTextField(value = edited, onValueChange = { edited = it }, maxLines = 5)
            },
            confirmButton = {
                Button(onClick = {
                    vm.editPost(post.id, edited)
                    activeEditPost = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { activeEditPost = null }) { Text("Cancel") } }
        )
    }

    activeReportPost?.let { post ->
        var reason by remember { mutableStateOf("Spam or misleading") }
        AlertDialog(
            onDismissRequest = { activeReportPost = null },
            title = { Text("Report Post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Spam or misleading", "Harassment or hate", "Inappropriate content").forEach { r ->
                        FilterChip(
                            selected = reason == r,
                            onClick = { reason = r },
                            label = { Text(r) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.submitReport("post", post.id, post.userId, post.text, reason)
                    activeReportPost = null
                }) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { activeReportPost = null }) { Text("Cancel") } }
        )
    }

    previewImageUrl?.let { url ->
        FullImageDialog(imageUrl = url, onDismiss = { previewImageUrl = null })
    }
}

@Composable
fun PostCard(
    post: PostItem,
    currentUserId: String,
    collabName: String?,
    isSaved: Boolean,
    isPinned: Boolean,
    onAuthorClick: () -> Unit,
    onHashtagClick: (String) -> Unit,
    onLike: () -> Unit,
    onVotePoll: (Int) -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onSaveToFolder: () -> Unit,
    onAcceptCollab: () -> Unit,
    onPinToggle: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onHide: () -> Unit,
    onMuteAuthor: () -> Unit,
    onBlockAuthor: () -> Unit,
    onReport: () -> Unit,
    onPreviewImage: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val liked = currentUserId in post.likes
    val isMine = post.userId == currentUserId

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("post_card_${post.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onAuthorClick)
                ) {
                    AvatarBadge(post.authorName, post.authorColor, post.authorPhoto, size = 40.dp, userId = post.userId)
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = post.authorName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (collabName != null && post.collabAccepted) {
                                Text(
                                    text = "& $collabName",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (isPinned) {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    contentDescription = "Pinned",
                                    tint = FiltromAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = buildString {
                                append(FiltromUtils.formatTimeAgo(post.createdAt))
                                if (post.edited) append(" · edited")
                                if ((post.scheduledAt ?: 0L) > System.currentTimeMillis()) append(" · scheduled")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "Post options")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Save to folder…") },
                            onClick = { menuExpanded = false; onSaveToFolder() }
                        )
                        if (isMine) {
                            DropdownMenuItem(
                                text = { Text(if (isPinned) "Unpin" else "Pin to profile") },
                                onClick = { menuExpanded = false; onPinToggle() }
                            )
                            DropdownMenuItem(
                                text = { Text("Edit post") },
                                onClick = { menuExpanded = false; onEdit() }
                            )
                            DropdownMenuItem(
                                text = { Text("Archive post") },
                                onClick = { menuExpanded = false; onArchive() }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete post", color = MaterialTheme.colorScheme.error) },
                                onClick = { menuExpanded = false; onDelete() }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Hide post") },
                                onClick = { menuExpanded = false; onHide() }
                            )
                            DropdownMenuItem(
                                text = { Text("Mute @${post.authorName}") },
                                onClick = { menuExpanded = false; onMuteAuthor() }
                            )
                            DropdownMenuItem(
                                text = { Text("Block @${post.authorName}") },
                                onClick = { menuExpanded = false; onBlockAuthor() }
                            )
                            DropdownMenuItem(
                                text = { Text("Report post", color = MaterialTheme.colorScheme.error) },
                                onClick = { menuExpanded = false; onReport() }
                            )
                        }
                    }
                }
            }

            if (post.collabUid == currentUserId && !post.collabAccepted) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Invited you as collaborator", style = MaterialTheme.typography.labelMedium)
                        Button(onClick = onAcceptCollab, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Text("Accept")
                        }
                    }
                }
            }

            if (post.text.isNotBlank()) {
                Text(post.text, style = MaterialTheme.typography.bodyLarge)
                val tags = remember(post.text) { FiltromUtils.extractHashtags(post.text) }
                if (tags.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        tags.forEach { tag ->
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { onHashtagClick(tag) }
                            )
                        }
                    }
                }
            }

            // Photo Carousel
            if (post.imageUrls.isNotEmpty()) {
                val pagerState = rememberPagerState { post.imageUrls.size }
                Box {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(16.dp))
                    ) { idx ->
                        val url = post.imageUrls[idx]
                        com.example.util.DoubleTapLikeBox(
                            liked = liked,
                            onLike = onLike,
                            onTap = { onPreviewImage(url) },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            FiltromNetworkOrDataImage(
                                model = url,
                                contentDescription = "Post photo ${idx + 1}",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    if (post.imageUrls.size > 1) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "${pagerState.currentPage + 1}/${post.imageUrls.size}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Interactive Poll
            if (post.pollOptions.size >= 2) {
                val totalVotes = post.pollVotes.size
                val myVote = (post.pollVotes[currentUserId] as? Number)?.toInt()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    post.pollOptions.forEachIndexed { idx, opt ->
                        val count = post.pollVotes.values.count { (it as? Number)?.toInt() == idx }
                        val pct = if (totalVotes > 0) count.toFloat() / totalVotes else 0f
                        val picked = myVote == idx
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onVotePoll(idx) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (picked) "✓ $opt" else opt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Text(
                                        text = if (totalVotes > 0) "${(pct * 100).toInt()}%" else "0%",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                    Text(
                        "$totalVotes vote${if (totalVotes == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onLike, modifier = Modifier.testTag("like_post_${post.id}")) {
                        Icon(
                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (liked) FiltromRed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("${post.likes.size}", style = MaterialTheme.typography.labelMedium)

                    Spacer(Modifier.width(8.dp))

                    IconButton(onClick = onOpenComments, modifier = Modifier.testTag("comment_post_${post.id}")) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Comments",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("${post.commentsCount}", style = MaterialTheme.typography.labelMedium)

                    Spacer(Modifier.width(8.dp))

                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Share post",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = onSave, modifier = Modifier.testTag("save_post_${post.id}")) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Save post",
                        tint = if (isSaved) FiltromAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
