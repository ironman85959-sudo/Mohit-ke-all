package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ChatThread
import com.example.data.model.DirectMessage
import com.example.data.model.FiltromUtils
import com.example.data.model.GroupChat
import com.example.data.model.GroupMessage
import com.example.data.model.OperationType
import com.example.data.model.UserProfile
import com.example.data.model.handleFirestoreError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id)),
        FirebaseAuth.getInstance()
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in first.")

    private fun randomId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    // --- 1-ON-1 CHATS ---

    fun observeChats(uid: String): Flow<List<ChatThread>> =
        db.collection("chats")
            .whereArrayContains("members", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(ChatThread::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }

    fun observeDirectMessages(chatId: String, uid: String): Flow<List<DirectMessage>> =
        db.collection("chats").document(chatId).collection("messages")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                val now = System.currentTimeMillis()
                snap.documents.mapNotNull { doc ->
                    doc.toObject(DirectMessage::class.java, ServerTimestampBehavior.ESTIMATE)
                }.filter { msg ->
                    val exp = msg.expiresAtMs ?: 0L
                    exp == 0L || exp > now
                }.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun sendDirectMessage(
        peerUid: String,
        me: UserProfile,
        text: String,
        imageUrl: String? = null,
        audioUrl: String? = null,
        audioDurationSec: Int? = null,
        viewOnce: Boolean = false,
        sharedRef: String? = null,
        replyToAuthor: String? = null,
        replyToText: String? = null,
        ttlSeconds: Int = 0,
        forwarded: Boolean = false
    ): Result<String> = runSafe(OperationType.WRITE, "chats/send") {
        val uid = requireUid()
        check(!MinorGuard.blocked(uid, peerUid)) { MinorGuard.MESSAGE }
        val chatId = FiltromUtils.dmChatId(uid, peerUid)
        val chatRef = db.collection("chats").document(chatId)
        val snap = chatRef.get().await()
        val preview = when {
            viewOnce -> "View-once photo"
            !imageUrl.isNullOrBlank() -> "Photo"
            !audioUrl.isNullOrBlank() -> "Voice message"
            !sharedRef.isNullOrBlank() -> "Shared post"
            else -> text.trim().take(120)
        }
        val members = listOf(uid, peerUid).sorted()

        if (!snap.exists()) {
            chatRef.set(
                mapOf(
                    "members" to members,
                    "lastMessage" to preview,
                    "lastSenderId" to uid,
                    "ttlSeconds" to ttlSeconds.coerceIn(0, 604800),
                    "readState" to mapOf(uid to System.currentTimeMillis()),
                    "typingState" to emptyMap<String, Any>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val existingRead = (snap.get("readState") as? Map<*, *>)
                ?.entries?.associate { it.key.toString() to (it.value ?: 0L) }?.toMutableMap()
                ?: mutableMapOf()
            existingRead[uid] = System.currentTimeMillis()
            chatRef.update(
                mapOf(
                    "lastMessage" to preview,
                    "lastSenderId" to uid,
                    "readState" to existingRead,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        val mid = randomId("msg")
        val expiresAt = if (ttlSeconds > 0) System.currentTimeMillis() + ttlSeconds * 1000L else null
        val msgPayload = hashMapOf<String, Any?>(
            "chatId" to chatId,
            "memberUids" to members,
            "senderId" to uid,
            "senderName" to me.name.ifBlank { "user" }.take(40),
            "text" to text.trim().take(1500),
            "imageUrl" to imageUrl?.takeIf { it.isNotBlank() },
            "audioUrl" to audioUrl?.takeIf { it.isNotBlank() },
            "audioDurationSec" to audioDurationSec,
            "viewOnce" to viewOnce,
            "viewOnceOpened" to false,
            "sharedRef" to sharedRef?.takeIf { it.isNotBlank() },
            "replyToAuthor" to replyToAuthor?.take(40),
            "replyToText" to replyToText?.take(200),
            "forwarded" to (if (forwarded) true else null),
            "reactions" to emptyMap<String, Any>(),
            "expiresAtMs" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        chatRef.collection("messages").document(mid).set(msgPayload).await()
        chatId
    }

    suspend fun setTyping(chatId: String, typing: Boolean) {
        val uid = requireUid()
        db.collection("chats").document(chatId)
            .update("typing.$uid", if (typing) System.currentTimeMillis() else 0L)
            .await()
    }

    suspend fun toggleDirectReaction(chatId: String, msg: DirectMessage, emoji: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "chats/$chatId/react") {
            val uid = requireUid()
            val next = msg.reactions.toMutableMap()
            if (next[uid] == emoji) next.remove(uid) else next[uid] = emoji
            db.collection("chats").document(chatId).collection("messages").document(msg.id)
                .update(mapOf("reactions" to next)).await()
        }

    suspend fun markViewOnceOpened(chatId: String, msgId: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "chats/$chatId/viewOnce") {
            db.collection("chats").document(chatId).collection("messages").document(msgId)
                .update(mapOf("viewOnceOpened" to true)).await()
        }

    suspend fun deleteDirectMessage(chatId: String, msgId: String): Result<Unit> =
        runSafe(OperationType.DELETE, "chats/$chatId/messages/$msgId") {
            db.collection("chats").document(chatId).collection("messages").document(msgId).delete().await()
        }

    suspend fun setDisappearingTtl(chat: ChatThread, ttlSeconds: Int): Result<Unit> =
        runSafe(OperationType.UPDATE, "chats/${chat.id}/ttl") {
            db.collection("chats").document(chat.id).update(
                mapOf(
                    "ttlSeconds" to ttlSeconds.coerceIn(0, 604800),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun markChatRead(chat: ChatThread): Result<Unit> =
        runSafe(OperationType.UPDATE, "chats/${chat.id}/read") {
            val uid = requireUid()
            val next = chat.readState.toMutableMap()
            next[uid] = System.currentTimeMillis()
            db.collection("chats").document(chat.id).update(
                mapOf("readState" to next, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    // --- GROUPS ---

    fun observeGroups(uid: String): Flow<List<GroupChat>> =
        db.collection("groups")
            .whereArrayContains("members", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(GroupChat::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }

    fun observeGroupMessages(groupId: String, uid: String): Flow<List<GroupMessage>> =
        db.collection("groups").document(groupId).collection("messages")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(GroupMessage::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun createGroup(name: String, me: UserProfile, initialMemberUids: List<String>): Result<String> =
        runSafe(OperationType.CREATE, "groups") {
            val uid = requireUid()
            val members = (listOf(uid) + initialMemberUids).distinct().take(12)
            val id = randomId("grp")
            db.collection("groups").document(id).set(
                mapOf(
                    "name" to name.trim().ifBlank { "Group Chat" }.take(50),
                    "ownerId" to uid,
                    "admins" to listOf(uid),
                    "members" to members,
                    "lastMessage" to "${me.name} created the group",
                    "lastSenderId" to uid,
                    "callActive" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            id
        }

    suspend fun sendGroupMessage(
        group: GroupChat,
        me: UserProfile,
        text: String,
        imageUrl: String? = null,
        systemMessage: Boolean = false,
        replyToAuthor: String? = null,
        replyToText: String? = null
    ): Result<Unit> = runSafe(OperationType.CREATE, "groups/${group.id}/messages") {
        val uid = requireUid()
        val mid = randomId("gm")
        val preview = if (!imageUrl.isNullOrBlank()) "Photo" else text.trim().take(120)
        val payload = hashMapOf<String, Any?>(
            "groupId" to group.id,
            "memberUids" to group.members,
            "senderId" to uid,
            "senderName" to me.name.ifBlank { "user" }.take(40),
            "text" to text.trim().take(1500),
            "imageUrl" to imageUrl?.takeIf { it.isNotBlank() },
            "systemMessage" to systemMessage,
            "replyToAuthor" to replyToAuthor?.take(40),
            "replyToText" to replyToText?.take(200),
            "reactions" to emptyMap<String, Any>(),
            "createdAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        val batch = db.batch()
        batch.set(db.collection("groups").document(group.id).collection("messages").document(mid), payload)
        batch.update(
            db.collection("groups").document(group.id),
            mapOf(
                "lastMessage" to preview,
                "lastSenderId" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    suspend fun toggleGroupReaction(groupId: String, msg: GroupMessage, emoji: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "groups/$groupId/react") {
            val uid = requireUid()
            val next = msg.reactions.toMutableMap()
            if (next[uid] == emoji) next.remove(uid) else next[uid] = emoji
            db.collection("groups").document(groupId).collection("messages").document(msg.id)
                .update(mapOf("reactions" to next)).await()
        }

    suspend fun updateGroupCall(groupId: String, active: Boolean, kind: String?): Result<Unit> =
        runSafe(OperationType.UPDATE, "groups/$groupId/call") {
            val updates = hashMapOf<String, Any?>(
                "callActive" to active,
                "callKind" to kind,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("groups").document(groupId).update(updates).await()
        }

    suspend fun renameGroup(groupId: String, newName: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "groups/$groupId/rename") {
            db.collection("groups").document(groupId).update(
                mapOf(
                    "name" to newName.trim().take(50),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun updateGroupMembers(
        groupId: String,
        newMembers: List<String>,
        newAdmins: List<String>,
        lastMessage: String
    ): Result<Unit> = runSafe(OperationType.UPDATE, "groups/$groupId/members") {
        val uid = requireUid()
        db.collection("groups").document(groupId).update(
            mapOf(
                "members" to newMembers.take(12),
                "admins" to newAdmins.take(12),
                "lastMessage" to lastMessage.take(120),
                "lastSenderId" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun deleteGroup(groupId: String): Result<Unit> =
        runSafe(OperationType.DELETE, "groups/$groupId") {
            db.collection("groups").document(groupId).delete().await()
        }

    private suspend inline fun <T> runSafe(
        op: OperationType,
        path: String,
        crossinline block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }
}
