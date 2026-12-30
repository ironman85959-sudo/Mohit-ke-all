package com.example.ui.viewmodel

import com.example.util.L
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferences
import com.example.data.local.LocalPrefsState
import com.example.data.model.ChatThread
import com.example.data.model.CommentItem
import com.example.data.model.DirectMessage
import com.example.data.model.DreamItem
import com.example.data.model.DreamUpdate
import com.example.data.model.FiltromUtils
import com.example.data.model.GroupChat
import com.example.data.model.GroupMessage
import com.example.data.model.HighlightItem
import com.example.data.model.NotifItem
import com.example.data.model.PostItem
import com.example.data.model.ReelItem
import com.example.data.model.StoryAnswer
import com.example.data.model.StoryItem
import com.example.data.model.UiState
import com.example.data.model.UserPrivatePrefs
import com.example.data.model.UserProfile
import com.example.data.repository.ChatRepository
import com.example.data.repository.FeedAndContentRepository
import com.example.data.repository.MediaUploadRepository
import com.example.data.repository.SocialGraphRepository
import com.example.ui.auth.CredentialAuthHelper
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import com.example.data.upload.ReelUploader
import com.example.data.video.ReelExporter

class FiltromViewModel(
    val currentUserId: String,
    private val context: Context,
    private val socialRepo: SocialGraphRepository,
    private val feedRepo: FeedAndContentRepository,
    private val chatRepo: ChatRepository,
    private val mediaRepo: MediaUploadRepository,
    private val appPrefs: AppPreferences
) : ViewModel() {

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast = _toast.asSharedFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val localPrefs: StateFlow<LocalPrefsState> = appPrefs.stateFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalPrefsState())

    val currentUserState: StateFlow<UiState<UserProfile?>> =
        socialRepo.observeUser(currentUserId)
            .toUiStateFlow()

    val privatePrefsState: StateFlow<UiState<UserPrivatePrefs?>> =
        socialRepo.observePrivatePrefs(currentUserId)
            .toUiStateFlow()

    val usersState: StateFlow<UiState<List<UserProfile>>> =
        socialRepo.observeDiscoverableUsers()
            .toUiStateFlow()

    val postsState: StateFlow<UiState<List<PostItem>>> =
        feedRepo.observeActivePosts()
            .toUiStateFlow()

    val archivedPostsState: StateFlow<UiState<List<PostItem>>> =
        feedRepo.observeArchivedPosts(currentUserId)
            .toUiStateFlow()

    val storiesState: StateFlow<UiState<List<StoryItem>>> =
        combine(
            feedRepo.observePublicStories(),
            feedRepo.observeCloseFriendStories(currentUserId),
            feedRepo.observeMyStories(currentUserId)
        ) { pub, cf, mine ->
            val now = System.currentTimeMillis()
            (pub + cf + mine)
                .distinctBy { it.id }
                .filter { it.expiresAtMs == 0L || it.expiresAtMs > now }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }.toUiStateFlow()

    val highlightsState: StateFlow<UiState<List<HighlightItem>>> =
        feedRepo.observeHighlights()
            .toUiStateFlow()

    fun setTyping(chatId: String, on: Boolean) {
        viewModelScope.launch { runCatching { chatRepo.setTyping(chatId, on) } }
    }

    // ---- @mention: caption / comment me @username ho to us user ko notification ----
    private fun notifyMentions(text: String) {
        val me = currentProfile() ?: return
        val names = Regex("@([A-Za-z0-9._]{2,24})").findAll(text)
            .map { it.groupValues[1].lowercase() }.toSet()
        if (names.isEmpty()) return
        val users = (usersState.value as? UiState.Success)?.data.orEmpty()
        val targets = names.mapNotNull { n ->
            users.firstOrNull { it.name.lowercase() == n && it.id != currentUserId }
        }.take(5)
        if (targets.isEmpty()) return
        viewModelScope.launch {
            targets.forEach { u -> runCatching { socialRepo.sendNotif(u.id, me, "mention") } }
        }
    }

    // ---- Strikes + Admin panel (web jaisa) ----
    private val adminRepo = com.example.data.repository.AdminRepository()

    val adminReports: StateFlow<List<com.example.data.repository.AdminRepository.AdminReport>> =
        adminRepo.observeReports()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val verifyRequests: StateFlow<Set<String>> =
        adminRepo.observeVerifyRequests()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun adminSetFlag(uid: String, field: String, value: Boolean) {
        if (!isAdmin()) return
        viewModelScope.launch {
            runCatching { adminRepo.setFlag(uid, field, value) }.onFailure { emitToast(it.message ?: "Update failed.") }
        }
    }

    fun adminRejectVerify(uid: String) {
        if (!isAdmin()) return
        viewModelScope.launch {
            runCatching { adminRepo.rejectVerify(uid) }.onFailure { emitToast(it.message ?: "Reject failed.") }
        }
    }

    /** DM / group chat ke liye: gaali mile to strike lagta hai (admin ko sirf block). */
    private fun checkChatSafety(text: String): Boolean {
        if (!FiltromUtils.containsAbusiveWord(text, emptyList())) return true
        if (isAdmin()) {
            emitToast("Message not sent: abusive language.")
            return false
        }
        val had = currentProfile()?.strikes ?: 0
        viewModelScope.launch {
            val n = runCatching { adminRepo.addStrike(currentUserId, had) }.getOrNull()
            emitToast(
                when (n) {
                    null -> "Message not sent: abusive language."
                    1 -> "Warning (strike 1 of 3): your message was not sent because it contains abusive language. Next time your account is suspended for 24 hours."
                    2 -> "Strike 2 of 3: your account is suspended for 24 hours. One more strike is permanent."
                    else -> "Your account has been permanently suspended."
                }
            )
        }
        return false
    }

    /** Live chat / title ke liye: gaali ho to false (aur strike). */
    fun moderateText(text: String): Boolean = checkChatSafety(text)

    fun adminSuspend(uid: String, reason: String) {
        if (!isAdmin() || uid == currentUserId) return
        viewModelScope.launch {
            runCatching { adminRepo.suspendUser(uid, reason) }.onFailure { emitToast(it.message ?: "Suspend failed.") }
        }
    }

    fun adminUnsuspend(uid: String) {
        if (!isAdmin()) return
        viewModelScope.launch {
            runCatching { adminRepo.unsuspendUser(uid) }.onFailure { emitToast(it.message ?: "Unsuspend failed.") }
        }
    }

    fun adminRemoveStrike(user: UserProfile, all: Boolean) {
        if (!isAdmin()) return
        viewModelScope.launch {
            runCatching { adminRepo.removeStrike(user.id, user.strikes, user.suspended, all) }
                .onFailure { emitToast(it.message ?: "Failed.") }
        }
    }

    fun adminDismissReport(id: String) {
        if (!isAdmin()) return
        viewModelScope.launch { runCatching { adminRepo.dismissReport(id) } }
    }

    // ---- Admin storage (web jaisa): sirf admin gmail + verified email ----
    val storageConfig = mediaRepo.config

    fun isAdmin(): Boolean {
        val u = FirebaseAuth.getInstance().currentUser
        return u?.isEmailVerified == true &&
            u.email?.trim()?.lowercase() == "kuttabhai1222@gmail.com"
    }

    fun saveSupabaseProjects(list: List<MediaUploadRepository.SupaProject>, active: Int) {
        if (!isAdmin()) return
        viewModelScope.launch { runCatching { mediaRepo.saveSupabase(list, active) } }
    }

    fun saveSoundsUrl(url: String) {
        if (!isAdmin()) return
        viewModelScope.launch { runCatching { mediaRepo.saveSoundsUrl(url) } }
    }

    suspend fun loadSounds(): List<MediaUploadRepository.SoundItem> = mediaRepo.loadSounds()

    fun saveCloudinaryAccounts(list: List<MediaUploadRepository.CldAccount>, active: Int) {
        if (!isAdmin()) return
        viewModelScope.launch { runCatching { mediaRepo.saveCloudinary(list, active) } }
    }

    /** Coins / store / tasks / promotions (reelsState se pehle declare hona zaroori hai). */
    val eco = com.example.data.repository.EconomyRepository()

    /** Promote hui reels feed me har 3rd jagah upar aati hain. */
    private fun promoOrder(list: List<ReelItem>, ids: Set<String>): List<ReelItem> {
        if (ids.isEmpty()) return list
        val promo = list.filter { it.id in ids }
        if (promo.isEmpty()) return list
        val rest = list.filter { it.id !in ids }
        val out = ArrayList<ReelItem>(list.size)
        var pi = 0
        rest.forEachIndexed { i, r ->
            if (i % 3 == 0 && pi < promo.size) out.add(promo[pi++])
            out.add(r)
        }
        while (pi < promo.size) out.add(promo[pi++])
        return out
    }

    val reelsState: StateFlow<UiState<List<ReelItem>>> =
        kotlinx.coroutines.flow.combine(feedRepo.observeReels(), eco.observeActivePromoReelIds()) { reels, ids ->
            promoOrder(reels, ids)
        }.toUiStateFlow()

    val dreamsState: StateFlow<UiState<List<DreamItem>>> =
        feedRepo.observeDreams()
            .toUiStateFlow()

    val chatsState: StateFlow<UiState<List<ChatThread>>> =
        chatRepo.observeChats(currentUserId)
            .toUiStateFlow()

    val groupsState: StateFlow<UiState<List<GroupChat>>> =
        chatRepo.observeGroups(currentUserId)
            .toUiStateFlow()

    val notifsState: StateFlow<UiState<List<NotifItem>>> =
        socialRepo.observeNotifs(currentUserId)
            .toUiStateFlow()

    // Active subcollection streams (comments, answers, dream updates, chat messages)
    private var subJob: Job? = null
    private val _activePostComments = MutableStateFlow<List<CommentItem>>(emptyList())
    val activePostComments: StateFlow<List<CommentItem>> = _activePostComments.asStateFlow()

    private val _activeReelComments = MutableStateFlow<List<CommentItem>>(emptyList())
    val activeReelComments: StateFlow<List<CommentItem>> = _activeReelComments.asStateFlow()

    private val _activeStoryAnswers = MutableStateFlow<List<StoryAnswer>>(emptyList())
    val activeStoryAnswers: StateFlow<List<StoryAnswer>> = _activeStoryAnswers.asStateFlow()

    private val _activeStoryComments = MutableStateFlow<List<CommentItem>>(emptyList())
    val activeStoryComments: StateFlow<List<CommentItem>> = _activeStoryComments.asStateFlow()

    private val _activeDreamUpdates = MutableStateFlow<List<DreamUpdate>>(emptyList())
    val activeDreamUpdates: StateFlow<List<DreamUpdate>> = _activeDreamUpdates.asStateFlow()

    private var chatSubJob: Job? = null
    private val _activeDirectMessages = MutableStateFlow<List<DirectMessage>>(emptyList())
    val activeDirectMessages: StateFlow<List<DirectMessage>> = _activeDirectMessages.asStateFlow()

    private val _activeGroupMessages = MutableStateFlow<List<GroupMessage>>(emptyList())
    val activeGroupMessages: StateFlow<List<GroupMessage>> = _activeGroupMessages.asStateFlow()

    init {
        viewModelScope.launch {
            val firebaseUser = FirebaseAuth.getInstance().currentUser
            socialRepo.ensureUserProfile(
                displayNameHint = firebaseUser?.displayName ?: firebaseUser?.email?.substringBefore("@"),
                photoUrlHint = firebaseUser?.photoUrl?.toString()
            ).onFailure {
                emitToast(it.message ?: "Profile setup error.")
            }
        }

        // Sync approved follow requests from private accounts automatically
        viewModelScope.launch {
            combine(currentUserState, usersState) { meState, allState ->
                val me = (meState as? UiState.Success)?.data
                val all = (allState as? UiState.Success)?.data
                me to all
            }.collect { (me, all) ->
                if (me != null && all != null) {
                    socialRepo.syncApprovedFollowing(me, all)
                }
            }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { err ->
                val firestoreErr = generateSequence(err) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreErr == null && err is CancellationException) throw err
                val msg = (firestoreErr ?: err).localizedMessage ?: "Data sync failed"
                emit(UiState.Error(msg, firestoreErr ?: err))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun emitToast(message: String) {
        _toast.tryEmit(com.example.util.tr(message))
    }

    fun currentProfile(): UserProfile? = (currentUserState.value as? UiState.Success)?.data
    fun currentPrefs(): UserPrivatePrefs? = (privatePrefsState.value as? UiState.Success)?.data
    fun allUsers(): List<UserProfile> = (usersState.value as? UiState.Success)?.data ?: emptyList()

    fun isFollowingUser(target: UserProfile): Boolean {
        val me = currentProfile() ?: return false
        return target.userId in me.following || me.userId in target.approved
    }

    fun isBlockedUser(targetUid: String): Boolean {
        val blocked = currentPrefs()?.blocked ?: emptyList()
        return targetUid in blocked
    }

    fun isMutedUser(targetUid: String): Boolean {
        val muted = currentPrefs()?.muted ?: emptyList()
        return targetUid in muted
    }

    private fun checkSafety(text: String): Boolean {
        val custom = currentPrefs()?.commentFilterWords ?: emptyList()
        if (FiltromUtils.containsAbusiveWord(text, custom)) {
            emitToast("Content blocked by Filtrom safety filter.")
            return false
        }
        return true
    }

    // --- ACTIVE DETAIL STREAMS ---

    fun watchPostComments(postId: String) {
        subJob?.cancel()
        _activePostComments.value = emptyList()
        subJob = viewModelScope.launch {
            feedRepo.observePostComments(postId)
                .catch { e -> if (e !is CancellationException) emitToast("Could not load comments.") }
                .collect { _activePostComments.value = it }
        }
    }

    fun watchReelComments(reelId: String) {
        subJob?.cancel()
        _activeReelComments.value = emptyList()
        subJob = viewModelScope.launch {
            feedRepo.observeReelComments(reelId)
                .catch { e -> if (e !is CancellationException) emitToast("Could not load reel comments.") }
                .collect { _activeReelComments.value = it }
        }
    }

    fun watchStoryDetails(story: StoryItem) {
        subJob?.cancel()
        _activeStoryAnswers.value = emptyList()
        _activeStoryComments.value = emptyList()
        subJob = viewModelScope.launch {
            launch {
                feedRepo.observeStoryComments(story.id)
                    .catch { }
                    .collect { _activeStoryComments.value = it }
            }
            if (story.userId == currentUserId) {
                launch {
                    feedRepo.observeStoryAnswers(story.id, story.userId)
                        .catch { }
                        .collect { _activeStoryAnswers.value = it }
                }
            }
        }
    }

    fun watchDreamUpdates(dreamId: String) {
        subJob?.cancel()
        _activeDreamUpdates.value = emptyList()
        subJob = viewModelScope.launch {
            feedRepo.observeDreamUpdates(dreamId)
                .catch { }
                .collect { _activeDreamUpdates.value = it }
        }
    }

    fun watchDirectChat(chatId: String) {
        chatSubJob?.cancel()
        _activeDirectMessages.value = emptyList()
        chatSubJob = viewModelScope.launch {
            chatRepo.observeDirectMessages(chatId, currentUserId)
                .catch { e -> if (e !is CancellationException) emitToast("Could not load messages.") }
                .collect { _activeDirectMessages.value = it }
        }
    }

    fun watchGroupChat(groupId: String) {
        chatSubJob?.cancel()
        _activeGroupMessages.value = emptyList()
        chatSubJob = viewModelScope.launch {
            chatRepo.observeGroupMessages(groupId, currentUserId)
                .catch { e -> if (e !is CancellationException) emitToast("Could not load group messages.") }
                .collect { _activeGroupMessages.value = it }
        }
    }

    // --- PROFILE & SOCIAL ACTIONS ---

    fun updateNote(text: String?) {
        if (!text.isNullOrBlank() && !checkSafety(text)) return
        viewModelScope.launch {
            socialRepo.updateNote(text)
                .onSuccess { emitToast(if (text.isNullOrBlank()) "Note cleared." else "Note posted for 24h.") }
                .onFailure { emitToast(it.message ?: "Failed to update note.") }
        }
    }

    fun updateProfile(name: String, bio: String, photoUri: Uri?, privateProfile: Boolean, birthday: String? = null) {
        if (!checkSafety(name) || !checkSafety(bio)) return
        viewModelScope.launch {
            _busy.value = true
            val photoUrl = if (photoUri != null) {
                mediaRepo.uploadImageUri(photoUri, localPrefs.value.dataSaver).getOrNull()
            } else null
            socialRepo.updateProfile(name, bio, photoUrl, privateProfile, birthday)
                .onSuccess { emitToast("Profile updated.") }
                .onFailure { emitToast(it.message ?: "Update failed.") }
            _busy.value = false
        }
    }

    fun toggleFollow(target: UserProfile) {
        val me = currentProfile() ?: return
        val wasFollowing = isFollowingUser(target)
        viewModelScope.launch {
            socialRepo.toggleFollow(me, target)
                .onSuccess { if (!wasFollowing) bumpTask("follows") }
                .onFailure { emitToast(it.message ?: "Action failed.") }
        }
    }

    fun acceptFollowRequest(notif: NotifItem) {
        val me = currentProfile() ?: return
        viewModelScope.launch {
            socialRepo.acceptFollowRequest(me, notif)
                .onSuccess { emitToast("Follow request accepted.") }
                .onFailure { emitToast(it.message ?: "Failed.") }
        }
    }

    fun declineFollowRequest(notif: NotifItem) {
        viewModelScope.launch {
            socialRepo.declineFollowRequest(notif)
                .onSuccess { emitToast("Request declined.") }
                .onFailure { emitToast(it.message ?: "Failed.") }
        }
    }

    fun markAllNotifsSeen() {
        val notifs = (notifsState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch { socialRepo.markAllNotifsSeen(notifs) }
    }

    fun togglePin(postId: String) {
        val me = currentProfile() ?: return
        viewModelScope.launch {
            socialRepo.togglePinPost(me.pins, postId)
                .onSuccess { emitToast(if (postId in me.pins) "Unpinned." else "Pinned to profile.") }
                .onFailure { emitToast(it.message ?: "Limit reached.") }
        }
    }

    fun togglePrivateList(field: String, targetUid: String) {
        val prefs = currentPrefs() ?: return
        val current = when (field) {
            "blocked" -> prefs.blocked
            "muted" -> prefs.muted
            "restricted" -> prefs.restricted
            "closeFriends" -> prefs.closeFriends
            else -> emptyList()
        }
        val next = if (targetUid in current) current - targetUid else current + targetUid
        viewModelScope.launch {
            socialRepo.updatePrivatePrefs(mapOf(field to next))
                .onSuccess { emitToast("Updated.") }
                .onFailure { emitToast(it.message ?: "Update failed.") }
        }
    }

    fun toggleSaveItem(itemKey: String, folderName: String? = null) {
        val prefs = currentPrefs() ?: return
        val saved = prefs.savedKeys.toMutableList()
        val folders = prefs.folders.mapValues { it.value.toMutableList() }.toMutableMap()

        if (folderName != null) {
            if (itemKey !in saved) saved.add(itemKey)
            val list = folders.getOrPut(folderName) { mutableListOf() }
            if (itemKey in list) list.remove(itemKey) else list.add(itemKey)
        } else {
            if (itemKey in saved) {
                saved.remove(itemKey)
                folders.values.forEach { it.remove(itemKey) }
            } else {
                saved.add(itemKey)
            }
        }
        viewModelScope.launch {
            socialRepo.updatePrivatePrefs(mapOf("savedKeys" to saved, "folders" to folders))
                .onSuccess { emitToast(if (itemKey in saved) "Saved." else "Removed from Saved.") }
        }
    }

    fun createSaveFolder(name: String) {
        val clean = name.trim().take(32)
        if (clean.isEmpty()) return
        val prefs = currentPrefs() ?: return
        if (clean in prefs.folders) return
        val next = prefs.folders.toMutableMap()
        next[clean] = emptyList()
        viewModelScope.launch {
            socialRepo.updatePrivatePrefs(mapOf("folders" to next))
                .onSuccess { emitToast("Folder \"$clean\" created.") }
        }
    }

    fun addCommentFilterWord(word: String) {
        val clean = word.trim().lowercase()
        if (clean.isEmpty()) return
        val prefs = currentPrefs() ?: return
        if (clean in prefs.commentFilterWords) return
        viewModelScope.launch {
            socialRepo.updatePrivatePrefs(
                mapOf("commentFilterWords" to (prefs.commentFilterWords + clean).take(100))
            )
        }
    }

    fun removeCommentFilterWord(word: String) {
        val prefs = currentPrefs() ?: return
        viewModelScope.launch {
            socialRepo.updatePrivatePrefs(
                mapOf("commentFilterWords" to (prefs.commentFilterWords - word))
            )
        }
    }

    fun updateMessagingSettings(policy: String, showOnline: Boolean, enableNotif: Boolean) {
        viewModelScope.launch {
            socialRepo.updatePrivatePrefs(
                mapOf("msgPolicy" to policy, "showOnline" to showOnline, "enableNotif" to enableNotif)
            ).onSuccess { emitToast("Settings saved.") }
        }
    }

    fun submitReport(kind: String, targetId: String, targetUid: String, snippet: String, reason: String) {
        viewModelScope.launch {
            socialRepo.submitReport(kind, targetId, targetUid, snippet, reason)
                .onSuccess { emitToast("Report submitted. Thank you.") }
                .onFailure { emitToast(it.message ?: "Could not submit report.") }
        }
    }

    // --- POSTS ---

    fun createPost(
        text: String,
        imageUris: List<Uri>,
        pollOptions: List<String>,
        scheduledAt: Long?,
        collabUid: String?,
        onDone: () -> Unit
    ) {
        if (com.example.util.AppControl.blocked("posts")) { emitToast(com.example.util.AppControl.PAUSED); return }
        val me = currentProfile() ?: return
        com.example.util.AppControl.textError(text, isPost = true)?.let { emitToast(it); return }
        if (com.example.util.AppControl.tooNew(me.createdAt)) { emitToast(L("New accounts can post after 24 hours.", "Naye account 24 ghante baad post kar sakte hain.")); return }
        if (text.isBlank() && imageUris.isEmpty() && pollOptions.size < 2) {
            emitToast("Write something, add photos, or add a poll.")
            return
        }
        if (text.isNotBlank() && !checkSafety(text)) return
        if (pollOptions.any { !checkSafety(it) }) return

        viewModelScope.launch {
            _busy.value = true
            val urls = mutableListOf<String>()
            for (uri in imageUris.take(6)) {
                mediaRepo.uploadImageUri(uri, localPrefs.value.dataSaver)
                    .onSuccess { urls.add(it) }
            }
            feedRepo.createPost(me, text, urls, pollOptions, scheduledAt, collabUid)
                .onSuccess { postId ->
                    if (!collabUid.isNullOrBlank()) {
                        socialRepo.sendNotif(collabUid, me, "collab_inv", "info")
                    }
                    notifyMentions(text)
                    emitToast(if (scheduledAt != null) "Post scheduled." else "Posted!")
                    onDone()
                }
                .onFailure { emitToast(it.message ?: "Could not post.") }
            _busy.value = false
        }
    }

    fun togglePostLike(post: PostItem) {
        val me = currentProfile() ?: return
        val wasLiked = currentUserId in post.likes
        viewModelScope.launch {
            feedRepo.togglePostLike(post).onSuccess {
                if (!wasLiked && post.userId != currentUserId) {
                    socialRepo.sendNotif(post.userId, me, "like")
                }
            }
        }
    }

    fun votePostPoll(post: PostItem, idx: Int) {
        viewModelScope.launch { feedRepo.votePostPoll(post, idx) }
    }

    fun addPostComment(post: PostItem, text: String, replyToId: String?) {
        if (com.example.util.AppControl.blocked("comments")) { emitToast(com.example.util.AppControl.PAUSED); return }
        com.example.util.AppControl.textError(text)?.let { emitToast(it); return }
        val me = currentProfile() ?: return
        if (text.isBlank() || !checkSafety(text)) return
        viewModelScope.launch {
            feedRepo.addPostComment(post.id, me, text, replyToId)
                .onSuccess {
                    notifyMentions(text)
                    if (post.userId != currentUserId) {
                        socialRepo.sendNotif(post.userId, me, "comment")
                    }
                }
                .onFailure { emitToast(it.message ?: "Comment failed.") }
        }
    }

    fun deletePostComment(postId: String, commentId: String) {
        viewModelScope.launch { feedRepo.deletePostComment(postId, commentId) }
    }

    fun editPost(postId: String, newText: String) {
        if (newText.isBlank() || !checkSafety(newText)) return
        viewModelScope.launch {
            feedRepo.editPost(postId, newText)
                .onSuccess { emitToast("Post updated.") }
                .onFailure { emitToast(it.message ?: "Edit failed.") }
        }
    }

    fun setPostArchived(postId: String, archived: Boolean) {
        viewModelScope.launch {
            feedRepo.setPostArchived(postId, archived)
                .onSuccess { emitToast(if (archived) "Post archived." else "Restored to feed.") }
        }
    }

    fun acceptPostCollab(postId: String) {
        viewModelScope.launch {
            feedRepo.acceptPostCollab(postId)
                .onSuccess { emitToast("Collaboration accepted!") }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            feedRepo.deletePost(postId)
                .onSuccess { emitToast("Post deleted.") }
        }
    }

    fun hidePostLocally(postId: String) {
        viewModelScope.launch {
            appPrefs.hidePost(postId)
            emitToast("Post hidden.")
        }
    }

    // --- STORIES & HIGHLIGHTS ---

    fun publishStoryFromBitmap(
        bitmap: Bitmap,
        transition: String,
        soundName: String?,
        closeFriendsOnly: Boolean,
        pollQuestion: String?,
        pollOptionA: String?,
        pollOptionB: String?,
        askQuestion: String?,
        onDone: () -> Unit
    ) {
        if (com.example.util.AppControl.blocked("stories")) { emitToast(com.example.util.AppControl.PAUSED); return }
        val me = currentProfile() ?: return
        viewModelScope.launch {
            _busy.value = true
            val urlRes = mediaRepo.uploadBitmap(bitmap, localPrefs.value.dataSaver)
            val url = urlRes.getOrNull()
            if (url == null) {
                emitToast("Could not prepare story image.")
                _busy.value = false
                return@launch
            }
            val cf = currentPrefs()?.closeFriends ?: emptyList()
            feedRepo.createStory(
                me = me,
                imageUrl = url,
                videoUrl = null,
                transition = transition,
                soundName = soundName,
                closeFriendsOnly = closeFriendsOnly,
                closeFriendsList = cf,
                pollQuestion = pollQuestion,
                pollOptionA = pollOptionA,
                pollOptionB = pollOptionB,
                askQuestion = askQuestion
            ).onSuccess {
                emitToast("Story published!")
                onDone()
            }.onFailure { emitToast(it.message ?: "Story failed.") }
            _busy.value = false
        }
    }

    fun markStoryViewed(story: StoryItem) {
        viewModelScope.launch { feedRepo.markStoryViewed(story) }
    }

    fun toggleStoryLike(story: StoryItem) {
        val me = currentProfile() ?: return
        val liked = currentUserId in story.likes
        viewModelScope.launch {
            feedRepo.toggleStoryLike(story).onSuccess {
                if (!liked && story.userId != currentUserId) {
                    socialRepo.sendNotif(story.userId, me, "story_like")
                }
            }
        }
    }

    fun voteStoryPoll(story: StoryItem, optionIdx: Int) {
        viewModelScope.launch { feedRepo.voteStoryPoll(story, optionIdx) }
    }

    fun submitStoryAnswer(story: StoryItem, text: String) {
        val me = currentProfile() ?: return
        if (text.isBlank() || !checkSafety(text)) return
        viewModelScope.launch {
            feedRepo.submitStoryAnswer(story, me, text)
                .onSuccess { emitToast("Reply sent!") }
        }
    }

    fun addStoryComment(storyId: String, text: String) {
        if (com.example.util.AppControl.blocked("comments")) { emitToast(com.example.util.AppControl.PAUSED); return }
        com.example.util.AppControl.textError(text)?.let { emitToast(it); return }
        val me = currentProfile() ?: return
        if (text.isBlank() || !checkSafety(text)) return
        viewModelScope.launch {
            feedRepo.addStoryComment(storyId, me, text)
                .onSuccess { emitToast("Sent!") }
        }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            feedRepo.deleteStory(storyId).onSuccess { emitToast("Story deleted.") }
        }
    }

    fun saveStoryToHighlight(title: String, story: StoryItem, existing: HighlightItem?) {
        viewModelScope.launch {
            feedRepo.saveStoryToHighlight(title, story, existing)
                .onSuccess { emitToast("Saved to Highlight!") }
        }
    }

    fun deleteHighlight(id: String) {
        viewModelScope.launch {
            feedRepo.deleteHighlight(id).onSuccess { emitToast("Highlight deleted.") }
        }
    }

    // --- REELS ---

    /** Background me chal rahe reel uploads (studio/app band ho to bhi chalte hain). */
    val reelUploadStatus: StateFlow<ReelUploader.Status> = ReelUploader.status(context)
        .stateIn(viewModelScope, SharingStarted.Eagerly, ReelUploader.Status())

    fun retryReelUpload(id: String) = ReelUploader.start(context, id)

    fun discardReelUpload(id: String) = ReelUploader.discard(context, id)

    fun publishReel(
        videoUri: Uri,
        edit: ReelExporter.Request?,
        thumbSec: Float,
        caption: String,
        description: String,
        filterName: String?,
        overlaySummary: String?,
        soundName: String?,
        soundUrl: String?,
        draftId: String?,
        onQueued: () -> Unit,
        onError: () -> Unit
    ) {
        if (com.example.util.AppControl.blocked("reels")) { emitToast(com.example.util.AppControl.PAUSED); return }
        val me = currentProfile()
        val text = "$caption $description"
        if (me == null || (text.isNotBlank() && !checkSafety(text))) {
            onError()
            return
        }
        val users = (usersState.value as? UiState.Success)?.data.orEmpty()
        val mentions = Regex("@([A-Za-z0-9._]{2,24})").findAll(text)
            .mapNotNull { m -> users.firstOrNull { it.name.equals(m.groupValues[1], true) && it.id != currentUserId }?.id }
            .distinct().take(5).toList()
        val job = org.json.JSONObject()
            .put("uid", currentUserId)
            .put("name", me.name)
            .put("color", me.color)
            .put("photo", me.photoUrl ?: "")
            .put("caption", caption)
            .put("description", description)
            .put("filterName", filterName ?: "")
            .put("overlaySummary", overlaySummary ?: "")
            .put("soundName", soundName ?: "")
            .put("soundUrl", soundUrl ?: "")
            .put("thumbSec", thumbSec.toDouble())
            .put("draftId", draftId ?: "")
            .put("mentions", org.json.JSONArray(mentions))
        viewModelScope.launch {
            try {
                ReelUploader.enqueue(context, job, videoUri, edit)
                emitToast(L("Reel is uploading in the background.", "Reel background me upload ho rahi hai."))
                onQueued()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
                emitToast(e.message ?: L("Upload did not start.", "Upload shuru nahi hui."))
                onError()
            }
        }
    }

    fun toggleReelLike(reel: ReelItem) {
        val me = currentProfile() ?: return
        val wasLiked = currentUserId in reel.likes
        viewModelScope.launch {
            feedRepo.toggleReelLike(reel).onSuccess {
                if (!wasLiked && reel.userId != currentUserId) {
                    socialRepo.sendNotif(reel.userId, me, "reel_like")
                }
            }
        }
    }

    fun markReelViewed(reel: ReelItem) {
        com.example.data.local.WatchHistory.add(context, reel.id, reel.authorName, reel.videoUrl)
        com.example.data.local.WatchHistory.add(context, reel.id, reel.authorName, reel.videoUrl)
        viewModelScope.launch { feedRepo.markReelViewed(reel) }
        if (reel.userId != currentUserId) bumpTask("reels")
    }

    fun addReelToStory(reel: ReelItem) {
        if (com.example.util.AppControl.blocked("stories")) { emitToast(com.example.util.AppControl.PAUSED); return }
        val me = currentProfile() ?: return
        // private account ki reel kisi aur ki story se sabko na dikhe
        val owner = allUsers().firstOrNull { it.userId == reel.userId }
        if (reel.userId != currentUserId && (owner == null || owner.privateProfile)) {
            emitToast(L("This reel cannot be added to a story.", "Ye reel story par nahi lag sakti."))
            return
        }
        viewModelScope.launch {
            feedRepo.createStory(
                me = me,
                imageUrl = null,
                videoUrl = reel.videoUrl,
                transition = "None",
                soundName = reel.soundName,
                closeFriendsOnly = false,
                closeFriendsList = emptyList(),
                pollQuestion = null,
                pollOptionA = null,
                pollOptionB = null,
                askQuestion = null
            )
                .onSuccess { emitToast(L("Added to your story.", "Story par lag gayi.")) }
                .onFailure { emitToast(it.message ?: L("Could not add to story.", "Story par nahi lagi.")) }
        }
    }

    fun addReelComment(reel: ReelItem, text: String) {
        if (com.example.util.AppControl.blocked("comments")) { emitToast(com.example.util.AppControl.PAUSED); return }
        com.example.util.AppControl.textError(text)?.let { emitToast(it); return }
        val me = currentProfile() ?: return
        if (text.isBlank() || !checkSafety(text)) return
        viewModelScope.launch {
            feedRepo.addReelComment(reel.id, me, text)
                .onSuccess {
                    notifyMentions(text)
                    if (reel.userId != currentUserId) {
                        socialRepo.sendNotif(reel.userId, me, "reel_comment")
                    }
                }
        }
    }

    fun editReel(reelId: String, caption: String, description: String) {
        if (!checkSafety("$caption $description")) return
        viewModelScope.launch {
            feedRepo.updateReel(reelId, caption, description)
                .onSuccess { emitToast("Reel updated.") }
                .onFailure { emitToast(it.message ?: "Reel update failed.") }
        }
    }

    fun deleteReel(reelId: String) {
        viewModelScope.launch {
            feedRepo.deleteReel(reelId).onSuccess { emitToast("Reel deleted.") }
        }
    }

    // --- DREAMS ---

    fun createDream(text: String, note: String?) {
        val me = currentProfile() ?: return
        if (text.isBlank() || !checkSafety(text)) return
        if (!note.isNullOrBlank() && !checkSafety(note)) return
        viewModelScope.launch {
            feedRepo.createDream(me, text, note)
                .onSuccess { emitToast("Dream added!") }
                .onFailure { emitToast(it.message ?: "Failed to add dream.") }
        }
    }

    fun toggleDreamSupport(dream: DreamItem) {
        val me = currentProfile() ?: return
        val supported = currentUserId in dream.supports
        viewModelScope.launch {
            feedRepo.toggleDreamSupport(dream).onSuccess {
                if (!supported && dream.userId != currentUserId) {
                    socialRepo.sendNotif(dream.userId, me, "support")
                }
            }
        }
    }

    fun toggleDreamAchieved(dream: DreamItem) {
        viewModelScope.launch {
            feedRepo.toggleDreamAchieved(dream)
                .onSuccess { emitToast(if (!dream.achieved) "Dream marked achieved!" else "Reopened dream.") }
        }
    }

    fun tickDreamStreakToday() {
        val me = currentProfile() ?: return
        viewModelScope.launch {
            socialRepo.updateStreakIfNewDay(me)
                .onSuccess { emitToast("Streak updated: $it days!") }
        }
    }

    fun addDreamUpdate(dream: DreamItem, text: String, photoUri: Uri?) {
        val me = currentProfile() ?: return
        if (text.isBlank() && photoUri == null) return
        if (text.isNotBlank() && !checkSafety(text)) return
        viewModelScope.launch {
            _busy.value = true
            val url = photoUri?.let { mediaRepo.uploadImageUri(it, localPrefs.value.dataSaver).getOrNull() }
            feedRepo.addDreamUpdate(dream.id, me, text.ifBlank { "Progress update" }, url)
                .onSuccess {
                    socialRepo.updateStreakIfNewDay(me)
                    emitToast("Progress update added!")
                }
                .onFailure { emitToast(it.message ?: "Update failed.") }
            _busy.value = false
        }
    }

    fun toggleDreamUpdateCheer(dreamId: String, update: DreamUpdate) {
        viewModelScope.launch { feedRepo.toggleDreamUpdateCheer(dreamId, update) }
    }

    fun deleteDream(dreamId: String) {
        viewModelScope.launch {
            feedRepo.deleteDream(dreamId).onSuccess { emitToast("Dream deleted.") }
        }
    }

    // --- CHATS & GROUPS ---

    fun forwardDirectMessage(peerUid: String, msg: DirectMessage) {
        if (com.example.util.AppControl.blocked("chat")) { emitToast(com.example.util.AppControl.PAUSED); return }
        val me = currentProfile() ?: return
        if (msg.viewOnce) { emitToast("View-once photo can't be forwarded."); return }
        viewModelScope.launch {
            chatRepo.sendDirectMessage(
                peerUid = peerUid,
                me = me,
                text = msg.text,
                imageUrl = msg.imageUrl,
                audioUrl = msg.audioUrl,
                audioDurationSec = msg.audioDurationSec,
                sharedRef = msg.sharedRef,
                forwarded = true
            ).onSuccess {
                socialRepo.sendNotif(peerUid, me, "dm")
                emitToast("Forwarded.")
            }
        }
    }

    fun sendDirectMessage(
        peerUid: String,
        text: String,
        photoUri: Uri? = null,
        viewOnce: Boolean = false,
        sharedRef: String? = null,
        replyToAuthor: String? = null,
        replyToText: String? = null,
        ttlSeconds: Int = 0
    ) {
        if (com.example.util.AppControl.blocked("chat")) { emitToast(com.example.util.AppControl.PAUSED); return }
        val me = currentProfile() ?: return
        com.example.util.AppControl.textError(text)?.let { emitToast(it); return }
        if (text.isBlank() && photoUri == null && sharedRef == null) return
        if (text.isNotBlank() && !checkChatSafety(text)) return
        viewModelScope.launch {
            _busy.value = true
            val photoUrl = photoUri?.let { mediaRepo.uploadImageUri(it, localPrefs.value.dataSaver).getOrNull() }
            chatRepo.sendDirectMessage(
                peerUid = peerUid,
                me = me,
                text = text,
                imageUrl = photoUrl,
                viewOnce = viewOnce,
                sharedRef = sharedRef,
                replyToAuthor = replyToAuthor,
                replyToText = replyToText,
                ttlSeconds = ttlSeconds
            ).onSuccess {
                socialRepo.sendNotif(peerUid, me, "dm")
            }.onFailure { emitToast(it.message ?: "Failed to send.") }
            _busy.value = false
        }
    }

    fun sendVoiceMessage(peerUid: String, audioFile: File, durationSec: Int, ttlSeconds: Int = 0) {
        if (com.example.util.AppControl.blocked("chat")) { emitToast(com.example.util.AppControl.PAUSED); return }
        val me = currentProfile() ?: return
        viewModelScope.launch {
            _busy.value = true
            mediaRepo.uploadVideoOrAudioFile(audioFile, "audio/mp4")
                .onSuccess { url ->
                    chatRepo.sendDirectMessage(
                        peerUid = peerUid,
                        me = me,
                        text = "",
                        audioUrl = url,
                        audioDurationSec = durationSec,
                        ttlSeconds = ttlSeconds
                    )
                    socialRepo.sendNotif(peerUid, me, "dm")
                }
                .onFailure { emitToast("Voice upload failed.") }
            audioFile.delete()
            _busy.value = false
        }
    }

    fun toggleDirectReaction(chatId: String, msg: DirectMessage, emoji: String) {
        viewModelScope.launch { chatRepo.toggleDirectReaction(chatId, msg, emoji) }
    }

    fun openViewOnce(chatId: String, msgId: String) {
        viewModelScope.launch { chatRepo.markViewOnceOpened(chatId, msgId) }
    }

    fun deleteDirectMessage(chatId: String, msgId: String) {
        viewModelScope.launch { chatRepo.deleteDirectMessage(chatId, msgId) }
    }

    fun setDisappearingTtl(chat: ChatThread, ttlSeconds: Int) {
        viewModelScope.launch {
            chatRepo.setDisappearingTtl(chat, ttlSeconds)
                .onSuccess { emitToast("Disappearing messages timer updated.") }
        }
    }

    fun markChatRead(chat: ChatThread) {
        viewModelScope.launch { chatRepo.markChatRead(chat) }
    }

    fun createGroup(name: String, memberUids: List<String>, onCreated: (String) -> Unit) {
        val me = currentProfile() ?: return
        if (name.isBlank() || !checkSafety(name)) return
        viewModelScope.launch {
            chatRepo.createGroup(name, me, memberUids)
                .onSuccess { id ->
                    emitToast("Group created!")
                    onCreated(id)
                }
                .onFailure { emitToast(it.message ?: "Could not create group.") }
        }
    }

    fun sendGroupMessage(
        group: GroupChat,
        text: String,
        photoUri: Uri? = null,
        replyToAuthor: String? = null,
        replyToText: String? = null
    ) {
        if (com.example.util.AppControl.blocked("chat")) { emitToast(com.example.util.AppControl.PAUSED); return }
        val me = currentProfile() ?: return
        com.example.util.AppControl.textError(text)?.let { emitToast(it); return }
        if (text.isBlank() && photoUri == null) return
        if (text.isNotBlank() && !checkChatSafety(text)) return
        viewModelScope.launch {
            _busy.value = true
            val photoUrl = photoUri?.let { mediaRepo.uploadImageUri(it, localPrefs.value.dataSaver).getOrNull() }
            chatRepo.sendGroupMessage(group, me, text, photoUrl, false, replyToAuthor, replyToText)
                .onFailure { emitToast(it.message ?: "Send failed.") }
            _busy.value = false
        }
    }

    fun toggleGroupReaction(groupId: String, msg: GroupMessage, emoji: String) {
        viewModelScope.launch { chatRepo.toggleGroupReaction(groupId, msg, emoji) }
    }

    fun toggleGroupCall(group: GroupChat, active: Boolean, kind: String?) {
        viewModelScope.launch { chatRepo.updateGroupCall(group.id, active, kind) }
    }

    fun renameGroup(group: GroupChat, newName: String) {
        if (newName.isBlank() || !checkSafety(newName)) return
        viewModelScope.launch {
            chatRepo.renameGroup(group.id, newName)
                .onSuccess { emitToast("Group renamed.") }
        }
    }

    fun toggleGroupMember(group: GroupChat, targetUid: String) {
        val nextMembers = if (targetUid in group.members) {
            group.members - targetUid
        } else {
            if (group.members.size >= 12) {
                emitToast("Max 12 members per group.")
                return
            }
            group.members + targetUid
        }
        val nextAdmins = group.admins.filter { it in nextMembers }
        viewModelScope.launch {
            chatRepo.updateGroupMembers(group.id, nextMembers, nextAdmins, "Updated group members")
        }
    }

    fun toggleGroupAdmin(group: GroupChat, targetUid: String) {
        val nextAdmins = if (targetUid in group.admins) group.admins - targetUid else group.admins + targetUid
        viewModelScope.launch {
            chatRepo.updateGroupMembers(group.id, group.members, nextAdmins, "Updated group admins")
        }
    }

    fun deleteGroup(groupId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            chatRepo.deleteGroup(groupId).onSuccess {
                emitToast("Group deleted.")
                onDone()
            }
        }
    }

    // --- PREFS & OFFLINE GAMES ---

    fun setDarkMode(mode: String) = viewModelScope.launch { appPrefs.setDarkMode(mode) }
    fun setDataSaver(enabled: Boolean) = viewModelScope.launch { appPrefs.setDataSaver(enabled) }
    fun addRecentSearch(q: String) = viewModelScope.launch { appPrefs.addRecentSearch(q) }
    fun clearRecentSearches() = viewModelScope.launch { appPrefs.clearRecentSearches() }
    /** Coin task progress (reels / game / posted / follows). */
    fun bumpTask(key: String) {
        if (currentUserId.isBlank()) return
        viewModelScope.launch { eco.bumpTask(currentUserId, key) }
    }

    /** Kisi bhi game ka score: monthly leaderboard + "play a game" task. */
    fun submitGameScore(game: String, gameName: String, score: Int) {
        val me = currentProfile() ?: return
        bumpTask("game")
        if (score <= 0) return
        viewModelScope.launch { runCatching { eco.submitScore(currentUserId, me.name, game, gameName, score.toLong()) } }
    }

    fun saveFlappyScore(s: Int) = viewModelScope.launch {
        val best = localPrefs.value.flappyBest
        appPrefs.updateFlappyBest(s)
        submitGameScore("flappy", "Flappy", if (s >= best) s else 0)
    }
    fun saveSnakeScore(s: Int) = viewModelScope.launch {
        val best = localPrefs.value.snakeBest
        appPrefs.updateSnakeBest(s)
        submitGameScore("snake", "Snake", if (s >= best) s else 0)
    }
    fun saveJetScore(s: Int) = viewModelScope.launch {
        val best = localPrefs.value.jetBest
        appPrefs.updateJetBest(s)
        submitGameScore("jet", "Fighter Jet", if (s >= best) s else 0)
    }
    fun saveHamsterProgress(coins: Int, tapLevel: Int, autoLevel: Int) =
        viewModelScope.launch { appPrefs.saveHamsterProgress(coins, tapLevel, autoLevel) }

    fun signOut(onDone: () -> Unit) {
        viewModelScope.launch {
            val helper = CredentialAuthHelper(context)
            helper.signOutSafely {
                subJob?.cancel()
                chatSubJob?.cancel()
            }
            onDone()
        }
    }

    fun deleteAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            val user = FirebaseAuth.getInstance().currentUser ?: return@launch
            // Firebase only deletes a sign-in that is recent, so check before removing any data
            val signedInAt = user.metadata?.lastSignInTimestamp ?: 0L
            if (System.currentTimeMillis() - signedInAt > 4 * 60 * 1000L) {
                emitToast("For safety, sign out, sign in again, then delete your account.")
                return@launch
            }
            _busy.value = true
            if (socialRepo.deleteAccountDocuments().isFailure) {
                _busy.value = false
                emitToast("Some data could not be deleted. Try again or email NeolabTechnologies1@gmail.com")
                return@launch
            }
            val removed = runCatching { user.delete().await() }.isSuccess
            if (!removed) emitToast("Data deleted. Email NeolabTechnologies1@gmail.com to remove your sign-in.")
            val helper = CredentialAuthHelper(context)
            helper.signOutSafely {
                subJob?.cancel()
                chatSubJob?.cancel()
            }
            _busy.value = false
            onDone()
        }
    }

    override fun onCleared() {
        subJob?.cancel()
        chatSubJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val uid: String,
        private val context: Context
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            return FiltromViewModel(
                currentUserId = uid,
                context = appCtx,
                socialRepo = SocialGraphRepository(appCtx),
                feedRepo = FeedAndContentRepository(appCtx),
                chatRepo = ChatRepository(appCtx),
                mediaRepo = MediaUploadRepository(appCtx),
                appPrefs = AppPreferences(appCtx)
            ) as T
        }
    }
}
