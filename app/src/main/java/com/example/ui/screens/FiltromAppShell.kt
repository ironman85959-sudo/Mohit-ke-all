package com.example.ui.screens

import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import com.example.util.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.AppPreferences
import com.example.data.local.LocalPrefsState
import com.example.data.model.StoryItem
import com.example.data.model.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.CredentialAuthHelper
import com.example.ui.components.FiltromWordmark
import com.example.ui.theme.FiltromTheme
import com.example.ui.viewmodel.FiltromViewModel
import com.google.firebase.auth.FirebaseAuth

private data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val NAV_TABS = listOf(
    NavTabItem("Feed", Icons.Rounded.Home, Icons.Outlined.Home, "nav_feed"),
    NavTabItem("Reels", Icons.Rounded.Videocam, Icons.Outlined.Videocam, "nav_reels"),
    NavTabItem("Dreams", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_dreams"),
    NavTabItem("Chat", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_chat"),
    NavTabItem("Explore", Icons.Rounded.Explore, Icons.Outlined.Explore, "nav_explore"),
    NavTabItem("Profile", Icons.Rounded.Person, Icons.Outlined.PersonOutline, "nav_profile")
)

@Composable
fun FiltromRootApp() {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val appPrefs = remember(context) { AppPreferences(context.applicationContext) }
    val localPrefs by appPrefs.stateFlow.collectAsStateWithLifecycle(initialValue = LocalPrefsState())

    var currentUid by remember { mutableStateOf(auth.currentUser?.uid) }
    var silentAttempted by remember { mutableStateOf(false) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUid = firebaseAuth.currentUser?.uid
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null && !silentAttempted) {
            silentAttempted = true
            CredentialAuthHelper(context).attemptSilentSignIn()
        }
    }

    FiltromTheme(darkThemeMode = localPrefs.darkMode) {
        val uid = currentUid
        if (uid == null) {
            AuthScreen(
                onSignedIn = { currentUid = auth.currentUser?.uid }
            )
        } else {
            key(uid) {
                com.example.ui.auth.SuspendGate(uid) {
                    val vm: FiltromViewModel = viewModel(
                        key = uid,
                        factory = FiltromViewModel.Factory(uid, context)
                    )
                    ShopTheme(uid) {
                        com.example.util.AppControl.Gate(vm.isAdmin()) {
                            FiltromMainScaffold(
                                vm = vm,
                                onSignedOut = { currentUid = auth.currentUser?.uid }
                            )
                        }
                    }
                }
            }
            com.example.ui.components.UpdateGate()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FiltromMainScaffold(
    vm: FiltromViewModel,
    onSignedOut: () -> Unit
) {
    val notifsState by vm.notifsState.collectAsStateWithLifecycle()
    val chatsState by vm.chatsState.collectAsStateWithLifecycle()

    val unseenNotifs = (notifsState as? UiState.Success)?.data?.count { !it.seen } ?: 0
    val unreadChats = (chatsState as? UiState.Success)?.data?.count { ch ->
        val myRead = (ch.readState[vm.currentUserId] as? Number)?.toLong() ?: 0L
        val upd = ch.updatedAt?.toDate()?.time ?: 0L
        ch.lastSenderId != vm.currentUserId && upd > myRead
    } ?: 0

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.toast.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    if (tabHidden(selectedTab)) selectedTab = 0
    var showUploadSheet by remember { mutableStateOf(false) }
    var showUploadStudio by remember { mutableStateOf(false) }
    var openComposer by remember { mutableStateOf(false) }
    var otherProfileUid by remember { mutableStateOf<String?>(null) }
    var showNotifs by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showGames by remember { mutableStateOf(false) }
    if (showGames && com.example.util.AppControl.blocked("games")) showGames = false
    var exploreQuery by remember { mutableStateOf("") }
    var chatInitialPeerUid by remember { mutableStateOf<String?>(null) }

    var showStoryEditor by remember { mutableStateOf(false) }
    var viewerStories by remember { mutableStateOf<List<StoryItem>?>(null) }

    fun clearOverlays() {
        otherProfileUid = null
        showNotifs = false
        showSettings = false
        showGames = false
    }

    // Deep links: ?user=ID / ?post=ID / filtrom://user/ID
    val pendingLink by com.example.util.AppLinks.pending.collectAsStateWithLifecycle()
    val linkPostsState by vm.postsState.collectAsStateWithLifecycle()
    LaunchedEffect(pendingLink, linkPostsState) {
        when (val t = pendingLink) {
            is com.example.util.AppLinks.Target.User -> {
                clearOverlays()
                if (t.id == vm.currentUserId) selectedTab = 5 else otherProfileUid = t.id
                com.example.util.AppLinks.consume()
            }
            is com.example.util.AppLinks.Target.Post -> {
                val loaded = linkPostsState as? UiState.Success
                if (loaded != null) {
                    val post = loaded.data.firstOrNull { it.id == t.id }
                    clearOverlays()
                    if (post == null) {
                        vm.emitToast("Post not found.")
                    } else {
                        vm.emitToast("Opening @${post.authorName}'s profile")
                        if (post.userId == vm.currentUserId) selectedTab = 5 else otherProfileUid = post.userId
                    }
                    com.example.util.AppLinks.consume()
                }
            }
            null -> Unit
        }
    }

    if (showNotifs) {
        BackHandler { showNotifs = false }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (showUploadSheet) {
            androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showUploadSheet = false }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UploadChoice(androidx.compose.material.icons.Icons.Rounded.Movie, tr("Upload reel"), Modifier.weight(1f)) {
                        showUploadSheet = false
                        clearOverlays()
                        selectedTab = 0
                        showUploadStudio = true
                    }
                    UploadChoice(androidx.compose.material.icons.Icons.Rounded.PostAdd, tr("New post"), Modifier.weight(1f)) {
                        showUploadSheet = false
                        clearOverlays()
                        selectedTab = 0
                        openComposer = true
                    }
                }
            }
        }
        if (showUploadStudio) {
            ReelStudioDialog(vm = vm, presetSound = null, onDismiss = { showUploadStudio = false })
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                Column {
                    val uploads by vm.reelUploadStatus.collectAsStateWithLifecycle()
                    if (uploads.active > 0 || uploads.failedId != null) {
                        UploadStatusBar(vm, uploads)
                    }
                    SnackbarHost(snackbarHostState)
                }
            },
            topBar = {
                if (selectedTab != 1 && !showSettings && !showGames && otherProfileUid == null) {
                    TopAppBar(
                        title = { Row(verticalAlignment = Alignment.CenterVertically) { FiltromWordmark(); AirdropBox() } },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        actions = {
                            CoinChip(vm = vm, modifier = Modifier.padding(end = 4.dp))
                            DiamondChip(vm = vm)
                            StoreIconButton(vm = vm)
                            IconButton(
                                onClick = {
                                    clearOverlays()
                                    showNotifs = true
                                },
                                modifier = Modifier.testTag("top_notifs_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unseenNotifs > 0) {
                                            Badge { Text("$unseenNotifs") }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                                }
                            }
                            IconButton(
                                onClick = {
                                    clearOverlays()
                                    showSettings = true
                                },
                                modifier = Modifier.testTag("top_settings_button")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (!useRail && !showSettings && !showGames && !showNotifs && otherProfileUid == null) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        NAV_TABS.forEachIndexed { idx, tab ->
                            if (tabHidden(idx)) return@forEachIndexed
                            val selected = selectedTab == idx
                            // Beech wala + button (upload)
                            if (idx == 3) {
                                NavigationBarItem(
                                    selected = false,
                                    onClick = { showUploadSheet = true },
                                    icon = { UploadPlusIcon() },
                                    modifier = Modifier.testTag("nav_upload")
                                )
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    clearOverlays()
                                    selectedTab = idx
                                },
                                icon = {
                                    val iconVec = if (selected) tab.selectedIcon else tab.unselectedIcon
                                    if (idx == 3 && unreadChats > 0) {
                                        BadgedBox(badge = { Badge { Text("$unreadChats") } }) {
                                            Icon(iconVec, contentDescription = tr(tab.label))
                                        }
                                    } else {
                                        Icon(iconVec, contentDescription = tr(tab.label))
                                    }
                                },
                                label = { Text(tr(tab.label), maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !showSettings && !showGames && !showNotifs && otherProfileUid == null) {
                    NavigationRail {
                        IconButton(onClick = { showUploadSheet = true }) { UploadPlusIcon() }
                        NAV_TABS.forEachIndexed { idx, tab ->
                            if (tabHidden(idx)) return@forEachIndexed
                            val selected = selectedTab == idx
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    clearOverlays()
                                    selectedTab = idx
                                },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tr(tab.label)
                                    )
                                },
                                label = { Text(tr(tab.label)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = if (selectedTab == 1 && !showSettings && !showGames && !showNotifs && otherProfileUid == null) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxSize().widthIn(max = 720.dp)
                    }

                    when {
                        showGames -> OfflineGamesScreen(
                            vm = vm,
                            onBack = { showGames = false },
                            modifier = contentModifier
                        )
                        showSettings -> SettingsScreen(
                            vm = vm,
                            onBack = { showSettings = false },
                            onOpenGames = {
                                showSettings = false
                                showGames = true
                            },
                            onSignedOut = onSignedOut,
                            modifier = contentModifier
                        )
                        showNotifs -> NotificationsScreen(
                            vm = vm,
                            onOpenProfile = { uid ->
                                showNotifs = false
                                if (uid == vm.currentUserId) selectedTab = 5 else otherProfileUid = uid
                            },
                            modifier = contentModifier
                        )
                        otherProfileUid != null -> ProfileScreen(
                            vm = vm,
                            targetUserId = otherProfileUid!!,
                            isOtherUserView = true,
                            onBack = { otherProfileUid = null },
                            onMessageUser = { peerUid ->
                                otherProfileUid = null
                                chatInitialPeerUid = peerUid
                                selectedTab = 3
                            },
                            onOpenGames = {
                                otherProfileUid = null
                                showGames = true
                            },
                            onOpenReels = {
                                otherProfileUid = null
                                selectedTab = 1
                            },
                            modifier = contentModifier
                        )
                        else -> when (selectedTab) {
                            0 -> HomeFeedScreen(
                                vm = vm,
                                openComposer = openComposer,
                                onComposerOpened = { openComposer = false },
                                onOpenProfile = { uid ->
                                    if (uid == vm.currentUserId) selectedTab = 5 else otherProfileUid = uid
                                },
                                onOpenHashtag = { tag ->
                                    exploreQuery = tag
                                    selectedTab = 4
                                },
                                onOpenStoryEditor = { showStoryEditor = true },
                                onOpenStoryViewer = { list -> viewerStories = list },
                                onOpenStudio = { showUploadStudio = true },
                                onOpenGames = { showGames = true },
                                onOpenDreams = { selectedTab = 2 },
                                modifier = contentModifier
                            )
                            1 -> ReelsScreen(
                                vm = vm,
                                onOpenProfile = { uid ->
                                    if (uid == vm.currentUserId) selectedTab = 5 else otherProfileUid = uid
                                },
                                modifier = contentModifier
                            )
                            2 -> DreamsScreen(
                                vm = vm,
                                onOpenProfile = { uid ->
                                    if (uid == vm.currentUserId) selectedTab = 5 else otherProfileUid = uid
                                },
                                modifier = contentModifier
                            )
                            3 -> ChatScreen(
                                vm = vm,
                                initialPeerUid = chatInitialPeerUid,
                                onClearInitialPeer = { chatInitialPeerUid = null },
                                onOpenProfile = { uid ->
                                    if (uid == vm.currentUserId) selectedTab = 5 else otherProfileUid = uid
                                },
                                modifier = contentModifier
                            )
                            4 -> ExploreScreen(
                                vm = vm,
                                initialQuery = exploreQuery,
                                onOpenProfile = { uid ->
                                    if (uid == vm.currentUserId) selectedTab = 5 else otherProfileUid = uid
                                },
                                onOpenReels = { selectedTab = 1 },
                                modifier = contentModifier
                            )
                            5 -> ProfileScreen(
                                vm = vm,
                                targetUserId = vm.currentUserId,
                                isOtherUserView = false,
                                onBack = {},
                                onMessageUser = {},
                                onOpenGames = { showGames = true },
                                onOpenReels = { selectedTab = 1 },
                                modifier = contentModifier
                            )
                        }
                    }
                }
            }
        }
    }

    // har jagah profile photo ke liye
    val photoUsers by vm.usersState.collectAsStateWithLifecycle()
    val myProfile by vm.currentUserState.collectAsStateWithLifecycle()
    LaunchedEffect(photoUsers, myProfile) {
        val all = (photoUsers as? UiState.Success)?.data.orEmpty() +
            listOfNotNull((myProfile as? UiState.Success)?.data)
        com.example.ui.components.UserPhotos.map = all.mapNotNull { u -> u.photoUrl?.let { u.userId to it } }.toMap()
    }

    // Batch E: calls + live
    val callCtx = androidx.compose.ui.platform.LocalContext.current
    val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(vm.currentUserId) {
        com.example.service.CallNotifications.ensureChannels(callCtx)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        com.example.data.call.CallManager.attach(callCtx, vm.currentUserId)
        com.example.data.call.LiveManager.attach(callCtx, vm.currentUserId)
        if (com.example.service.CallPrefs.listenerOn(callCtx)) com.example.service.CallListenerService.start(callCtx)
    }
    com.example.ui.call.CallHost(vm)

    if (showStoryEditor) {
        StoryEditorDialog(vm = vm, onDismiss = { showStoryEditor = false })
    }

    viewerStories?.let { stories ->
        StoryViewerDialog(
            vm = vm,
            stories = stories,
            onDismiss = { viewerStories = null },
            onOpenProfile = { uid ->
                if (uid == vm.currentUserId) selectedTab = 5 else otherProfileUid = uid
            }
        )
    }
}

@Composable
private fun UploadPlusIcon() {
    Box(
        modifier = Modifier
            .size(width = 46.dp, height = 32.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF00E5FF), Color(0xFF7C4DFF), Color(0xFFFF4081)))),
        contentAlignment = Alignment.Center
    ) {
        // apna banaya hua + icon
        Box(Modifier.size(width = 18.dp, height = 3.5.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
        Box(Modifier.size(width = 3.5.dp, height = 18.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
    }
}

@Composable
private fun UploadChoice(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun UploadStatusBar(vm: FiltromViewModel, status: com.example.data.upload.ReelUploader.Status) {
    androidx.compose.material3.Surface(
        tonalElevation = 6.dp,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val failedId = status.failedId
            if (failedId == null) {
                Text(tr("Uploading reel in background…"), style = MaterialTheme.typography.labelLarge)
                androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Text(tr("Reel upload failed"), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Button(onClick = { vm.retryReelUpload(failedId) }) { Text(tr("Retry")) }
                    androidx.compose.material3.TextButton(onClick = { vm.discardReelUpload(failedId) }) { Text(tr("Close")) }
                }
            }
        }
    }
}

private fun tabHidden(index: Int) =
    (index == 1 && com.example.util.AppControl.blocked("hide_reels")) ||
        (index == 2 && com.example.util.AppControl.blocked("hide_dreams"))
