package com.example.data.model

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<out T>(val data: T) : UiState<T>
    data class Error(val message: String, val cause: Throwable? = null) : UiState<Nothing>
}

enum class OperationType {
    GET, LIST, CREATE, UPDATE, DELETE, WRITE
}

fun handleFirestoreError(
    error: Throwable,
    operation: OperationType,
    path: String
): String {
    Log.e("FiltromFirestore", "Firestore $operation failed at $path: ${error.message}", error)
    return error.localizedMessage ?: "Unable to complete request."
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val bio: String = "",
    val photoUrl: String? = null,
    val color: String = "#3B4CCA",
    val privateProfile: Boolean = false,
    val discoverable: Boolean = true,
    val following: List<String> = emptyList(),
    val requested: List<String> = emptyList(),
    val approved: List<String> = emptyList(),
    val pins: List<String> = emptyList(),
    val noteText: String? = null,
    val noteExpiresAt: Long? = null,
    val streak: Int = 0,
    val streakDay: Int = 0,
    val lastSeen: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
    val suspended: Boolean = false,
    val strikes: Int = 0,
    val strikeAt: Timestamp? = null,
    val reason: String = "",
    val verified: Boolean = false,
    val glow: Boolean = false,
    /** "MM-dd" (saal save nahi hota). */
    val birthday: String = ""
)

@Keep
@IgnoreExtraProperties
data class UserPrivatePrefs(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blocked: List<String> = emptyList(),
    val muted: List<String> = emptyList(),
    val restricted: List<String> = emptyList(),
    val closeFriends: List<String> = emptyList(),
    val savedKeys: List<String> = emptyList(),
    val folders: Map<String, List<String>> = emptyMap(),
    val commentFilterWords: List<String> = emptyList(),
    val msgPolicy: String = "all",
    val showOnline: Boolean = true,
    val enableNotif: Boolean = true,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorColor: String = "#3B4CCA",
    val authorPhoto: String? = null,
    val text: String = "",
    val imageUrls: List<String> = emptyList(),
    val pollOptions: List<String> = emptyList(),
    val pollVotes: Map<String, Any> = emptyMap(),
    val likes: List<String> = emptyList(),
    val commentsCount: Int = 0,
    val collabUid: String? = null,
    val collabAccepted: Boolean = false,
    val archived: Boolean = false,
    val scheduledAt: Long? = null,
    val edited: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommentItem(
    @DocumentId val id: String = "",
    val parentDocId: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorColor: String = "#3B4CCA",
    val text: String = "",
    val replyToId: String? = null,
    val likes: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorColor: String = "#3B4CCA",
    val authorPhoto: String? = null,
    val imageUrl: String? = null,
    val videoUrl: String? = null,
    val transition: String? = null,
    val soundName: String? = null,
    val closeFriendsOnly: Boolean = false,
    val allowedViewers: List<String> = emptyList(),
    val pollQuestion: String? = null,
    val pollOptionA: String? = null,
    val pollOptionB: String? = null,
    val pollVotes: Map<String, Any> = emptyMap(),
    val askQuestion: String? = null,
    val views: List<String> = emptyList(),
    val likes: List<String> = emptyList(),
    val expiresAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryAnswer(
    @DocumentId val id: String = "",
    val storyId: String = "",
    val storyOwnerId: String = "",
    val userId: String = "",
    val authorName: String = "",
    val text: String = "",
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HighlightItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val visible: Boolean = true,
    val items: List<Map<String, Any>> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReelItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorColor: String = "#3B4CCA",
    val authorPhoto: String? = null,
    val videoUrl: String = "",
    val thumbUrl: String? = null,
    val caption: String = "",
    val filterName: String? = null,
    val overlaySummary: String? = null,
    val soundName: String? = null,
    val soundUrl: String? = null,
    val published: Boolean = true,
    val description: String = "",
    val likes: List<String> = emptyList(),
    val views: List<String> = emptyList(),
    val commentsCount: Int = 0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DreamItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorColor: String = "#3B4CCA",
    val authorPhoto: String? = null,
    val text: String = "",
    val note: String? = null,
    val updatesCount: Int = 0,
    val supports: List<String> = emptyList(),
    val achieved: Boolean = false,
    val published: Boolean = true,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DreamUpdate(
    @DocumentId val id: String = "",
    val dreamId: String = "",
    val userId: String = "",
    val authorName: String = "",
    val text: String = "",
    val imageUrl: String? = null,
    val cheers: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val members: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastSenderId: String = "",
    val ttlSeconds: Int = 0,
    val readState: Map<String, Any> = emptyMap(),
    val typingState: Map<String, Any> = emptyMap(),
    val typing: Map<String, Any> = emptyMap(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val imageUrl: String? = null,
    val audioUrl: String? = null,
    val audioDurationSec: Int? = null,
    val viewOnce: Boolean = false,
    val viewOnceOpened: Boolean = false,
    val sharedRef: String? = null,
    val replyToAuthor: String? = null,
    val replyToText: String? = null,
    val forwarded: Boolean = false,
    val reactions: Map<String, Any> = emptyMap(),
    val expiresAtMs: Long? = null,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupChat(
    @DocumentId val id: String = "",
    val name: String = "",
    val ownerId: String = "",
    val admins: List<String> = emptyList(),
    val members: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastSenderId: String = "",
    val callActive: Boolean = false,
    val callKind: String? = null,
    val call: Map<String, Any>? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupMessage(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val imageUrl: String? = null,
    val systemMessage: Boolean = false,
    val replyToAuthor: String? = null,
    val replyToText: String? = null,
    val reactions: Map<String, Any> = emptyMap(),
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotifItem(
    @DocumentId val id: String = "",
    val toUserId: String = "",
    val fromUserId: String = "",
    val fromName: String = "",
    val fromColor: String = "#3B4CCA",
    val type: String = "",
    val status: String = "info",
    val seen: Boolean = false,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReportItem(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val kind: String = "",
    val targetId: String = "",
    val targetUserId: String = "",
    val snippet: String = "",
    val reason: String = "",
    val createdAt: Timestamp? = null
)

object FiltromUtils {
    private val badWords = listOf(
        "fuck", "shit", "bitch", "asshole", "bastard", "dick", "pussy", "cunt",
        "slut", "whore", "faggot", "nigger", "nigga", "chutiya", "madarchod",
        "bhenchod", "bhosdike", "mc", "bc", "randi", "harami", "kamina",
        "gandu", "lodu", "chodu", "rape", "porn", "nude", "nudes", "sex",
        "kys", "kill yourself"
    )

    fun containsAbusiveWord(raw: String, customWords: List<String> = emptyList()): Boolean {
        val normalized = raw.lowercase(Locale.ROOT)
        val collapsed = normalized
            .replace("@", "a")
            .replace("0", "o")
            .replace("1", "i")
            .replace("3", "e")
            .replace("$", "s")
            .replace(Regex("[^a-z\\s]"), "")
        val tokens = normalized.split(Regex("\\s+")).toSet()
        for (w in badWords) {
            if (w.length <= 2) {
                if (w in tokens) return true
            } else {
                if (Regex("\\b${Regex.escape(w)}\\b").containsMatchIn(normalized) ||
                    Regex("\\b${Regex.escape(w)}\\b").containsMatchIn(collapsed)
                ) return true
            }
        }
        for (cw in customWords) {
            val clean = cw.trim().lowercase(Locale.ROOT)
            if (clean.isNotEmpty() && clean in normalized) return true
        }
        return false
    }

    fun currentIstDay(): Int {
        // IST UTC+5:30 = 19,800,000 ms
        return ((System.currentTimeMillis() + 19_800_000L) / 86_400_000L).toInt()
    }

    fun formatTimeAgo(ts: Timestamp?): String {
        if (ts == null) return "Just now"
        val diffMs = (System.currentTimeMillis() - ts.toDate().time).coerceAtLeast(0L)
        val min = diffMs / 60_000L
        return when {
            min < 1 -> "Just now"
            min < 60 -> "${min}m"
            min < 1440 -> "${min / 60}h"
            else -> "${min / 1440}d"
        }
    }

    fun extractHashtags(text: String): List<String> {
        return Regex("#[a-zA-Z0-9_]+")
            .findAll(text)
            .map { it.value.lowercase(Locale.ROOT) }
            .distinct()
            .toList()
    }

    fun dmChatId(uidA: String, uidB: String): String {
        return if (uidA < uidB) "${uidA}_${uidB}" else "${uidB}_${uidA}"
    }
}
