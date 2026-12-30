package com.example.data.repository

import com.example.util.L
import android.content.Context
import com.example.R
import com.example.data.model.FiltromUtils
import com.example.data.model.NotifItem
import com.example.data.model.OperationType
import com.example.data.model.UserPrivatePrefs
import com.example.data.model.UserProfile
import com.example.data.model.handleFirestoreError
import com.example.ui.theme.AvatarPalette
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class SocialGraphRepository(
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

    // Web users ke docs me "discoverable" aur "userId" fields nahi hote, isliye
    // filter ke bina bhi padhte hain (rules deny kare to purani filtered query chalti hai).
    fun observeDiscoverableUsers(): Flow<List<UserProfile>> =
        kotlinx.coroutines.flow.combine(
            db.collection("users").snapshots()
                .map { it.documents }
                .catch { emit(emptyList()) },
            db.collection("users").whereEqualTo("discoverable", true).snapshots()
                .map { it.documents }
                .catch { emit(emptyList()) }
        ) { all, filtered ->
            (all + filtered)
                .distinctBy { it.id }
                .mapNotNull { doc ->
                    val u = doc.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                        ?: return@mapNotNull null
                    if (!u.discoverable) null
                    else u.withDocData(doc)
                }
        }

    fun observeUser(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { doc ->
                if (doc.exists()) doc.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    ?.withDocData(doc)
                else null
            }

    /** uid hamesha document id; web ki photo "photo" field me hoti hai, Android ki "photoUrl" me. */
    private fun UserProfile.withDocData(doc: com.google.firebase.firestore.DocumentSnapshot): UserProfile =
        copy(
            userId = doc.id,
            photoUrl = photoUrl?.takeIf { it.isNotBlank() } ?: (doc.get("photo") as? String)?.takeIf { it.isNotBlank() }
        )

    fun observePrivatePrefs(uid: String): Flow<UserPrivatePrefs?> =
        db.collection("users").document(uid).collection("private").document("prefs")
            .snapshots()
            .map { doc ->
                if (doc.exists()) doc.toObject(UserPrivatePrefs::class.java, ServerTimestampBehavior.ESTIMATE)
                else null
            }

    fun observeNotifs(uid: String): Flow<List<NotifItem>> =
        db.collection("notifs")
            .whereEqualTo("toUserId", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(NotifItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun ensureUserProfile(displayNameHint: String?, photoUrlHint: String?): Result<Unit> =
        runSafe(OperationType.WRITE, "users/init") {
            val uid = requireUid()
            val userRef = db.collection("users").document(uid)
            val prefsRef = userRef.collection("private").document("prefs")

            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                val cleanName = (displayNameHint ?: "user")
                    .lowercase()
                    .replace(Regex("[^a-z0-9._]"), "")
                    .ifBlank { "filtrom${uid.take(5).lowercase()}" }
                    .take(24)
                val color = AvatarPalette[Math.abs(uid.hashCode()) % AvatarPalette.size]
                val profileMap = hashMapOf<String, Any?>(
                    "userId" to uid,
                    "name" to cleanName,
                    "bio" to "",
                    "photoUrl" to photoUrlHint?.takeIf { it.length <= 300000 },
                    "photo" to photoUrlHint?.takeIf { it.length <= 300000 },
                    "color" to color,
                    "privateProfile" to false,
                    "discoverable" to true,
                    "following" to emptyList<String>(),
                    "requested" to emptyList<String>(),
                    "approved" to emptyList<String>(),
                    "pins" to emptyList<String>(),
                    "streak" to 0,
                    "streakDay" to 0,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(profileMap).await()
            } else {
                // web "photo" padhta hai: purane Android users ki photo wahan bhi daalo
                val appPhoto = userSnap.getString("photoUrl")
                if (!appPhoto.isNullOrBlank() && userSnap.getString("photo").isNullOrBlank()) {
                    runCatching { userRef.update("photo", appPhoto).await() }
                }
                userRef.update(
                    mapOf(
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val prefsSnap = prefsRef.get().await()
            if (!prefsSnap.exists()) {
                val prefsMap = mapOf(
                    "userId" to uid,
                    "blocked" to emptyList<String>(),
                    "muted" to emptyList<String>(),
                    "restricted" to emptyList<String>(),
                    "closeFriends" to emptyList<String>(),
                    "savedKeys" to emptyList<String>(),
                    "folders" to emptyMap<String, List<String>>(),
                    "commentFilterWords" to emptyList<String>(),
                    "msgPolicy" to "all",
                    "showOnline" to true,
                    "enableNotif" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                prefsRef.set(prefsMap).await()
            }
        }

    suspend fun updateProfile(
        name: String,
        bio: String,
        photoUrl: String?,
        privateProfile: Boolean,
        birthday: String? = null
    ): Result<Unit> = runSafe(OperationType.UPDATE, "users/profile") {
        val uid = requireUid()
        val cleanName = name.trim().take(30)
        require(cleanName.isNotEmpty()) { "Username cannot be empty." }
        val updates = hashMapOf<String, Any?>(
            "name" to cleanName,
            "bio" to bio.trim().take(220),
            "privateProfile" to privateProfile,
            "birthday" to birthday,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (photoUrl != null) {
            updates["photoUrl"] = photoUrl
            updates["photo"] = photoUrl
        }
        db.collection("users").document(uid).update(updates.filterValues { it != null }).await()
    }

    suspend fun updateNote(noteText: String?): Result<Unit> =
        runSafe(OperationType.UPDATE, "users/note") {
            val uid = requireUid()
            val trimmed = noteText?.trim()?.take(60)
            val updates = if (trimmed.isNullOrEmpty()) {
                mapOf(
                    "noteText" to "",
                    "noteExpiresAt" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "noteText" to trimmed,
                    "noteExpiresAt" to (System.currentTimeMillis() + 86_400_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            db.collection("users").document(uid).update(updates).await()
        }

    suspend fun togglePinPost(currentPins: List<String>, postId: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "users/pins") {
            val uid = requireUid()
            val next = if (postId in currentPins) {
                currentPins - postId
            } else {
                require(currentPins.size < 3) { "You can pin up to 3 posts." }
                currentPins + postId
            }
            db.collection("users").document(uid).update(
                mapOf("pins" to next, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun toggleFollow(me: UserProfile, target: UserProfile): Result<Unit> =
        runSafe(OperationType.UPDATE, "users/follow") {
            val uid = requireUid()
            require(target.userId != uid) { "You cannot follow yourself." }
            val isAlreadyFollowing = target.userId in me.following || uid in target.approved
            if (isAlreadyFollowing) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "following" to FieldValue.arrayRemove(target.userId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return@runSafe
            }
            if (target.privateProfile) {
                if (uid in target.requested) {
                    db.collection("users").document(target.userId).update(
                        mapOf(
                            "requested" to FieldValue.arrayRemove(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    db.collection("users").document(target.userId).update(
                        mapOf(
                            "requested" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    sendNotifInternal(target.userId, me, "req", "pending")
                }
            } else {
                db.collection("users").document(uid).update(
                    mapOf(
                        "following" to FieldValue.arrayUnion(target.userId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                sendNotifInternal(target.userId, me, "follow", "info")
            }
        }

    suspend fun acceptFollowRequest(me: UserProfile, notif: NotifItem): Result<Unit> =
        runSafe(OperationType.UPDATE, "users/acceptReq") {
            val uid = requireUid()
            db.collection("users").document(uid).update(
                mapOf(
                    "requested" to FieldValue.arrayRemove(notif.fromUserId),
                    "approved" to FieldValue.arrayUnion(notif.fromUserId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("notifs").document(notif.id).update(
                mapOf("status" to "accepted", "seen" to true)
            ).await()
            sendNotifInternal(notif.fromUserId, me, "req_acc", "info")
        }

    suspend fun declineFollowRequest(notif: NotifItem): Result<Unit> =
        runSafe(OperationType.UPDATE, "users/declineReq") {
            val uid = requireUid()
            db.collection("users").document(uid).update(
                mapOf(
                    "requested" to FieldValue.arrayRemove(notif.fromUserId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("notifs").document(notif.id).update(
                mapOf("status" to "declined", "seen" to true)
            ).await()
        }

    suspend fun syncApprovedFollowing(me: UserProfile, allUsers: List<UserProfile>): Result<Unit> =
        runSafe(OperationType.UPDATE, "users/syncApproved") {
            val uid = requireUid()
            val shouldFollow = allUsers
                .filter { uid in it.approved && it.userId !in me.following }
                .map { it.userId }
            if (shouldFollow.isNotEmpty()) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "following" to (me.following + shouldFollow).distinct().take(2000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

    suspend fun updatePrivatePrefs(updates: Map<String, Any>): Result<Unit> =
        runSafe(OperationType.UPDATE, "users/private") {
            val uid = requireUid()
            val payload = updates.toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(uid).collection("private").document("prefs")
                .update(payload).await()
        }

    suspend fun updateStreakIfNewDay(me: UserProfile): Result<Int> =
        runSafe(OperationType.UPDATE, "users/streak") {
            val uid = requireUid()
            val today = FiltromUtils.currentIstDay()
            if (me.streakDay == today) return@runSafe me.streak
            val nextStreak = if (me.streakDay == today - 1) me.streak + 1 else 1
            db.collection("users").document(uid).update(
                mapOf(
                    "streak" to nextStreak,
                    "streakDay" to today,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            nextStreak
        }

    suspend fun markAllNotifsSeen(notifs: List<NotifItem>): Result<Unit> =
        runSafe(OperationType.UPDATE, "notifs/seen") {
            val unseen = notifs.filter { !it.seen }
            if (unseen.isEmpty()) return@runSafe
            val batch = db.batch()
            unseen.take(50).forEach { n ->
                batch.update(db.collection("notifs").document(n.id), mapOf("seen" to true))
            }
            batch.commit().await()
        }

    suspend fun sendNotif(toUserId: String, me: UserProfile, type: String, status: String = "info"): Result<Unit> =
        runSafe(OperationType.CREATE, "notifs") {
            if (toUserId == me.userId) return@runSafe
            sendNotifInternal(toUserId, me, type, status)
        }

    private suspend fun sendNotifInternal(toUserId: String, me: UserProfile, type: String, status: String) {
        val id = randomId("ntf")
        db.collection("notifs").document(id).set(
            mapOf(
                "toUserId" to toUserId,
                "fromUserId" to me.userId,
                "fromName" to me.name.ifBlank { "user" }.take(40),
                "fromColor" to me.color.ifBlank { "#3B4CCA" },
                "type" to type.take(32),
                "status" to status,
                "seen" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun submitReport(
        kind: String,
        targetId: String,
        targetUserId: String,
        snippet: String,
        reason: String
    ): Result<Unit> = runSafe(OperationType.CREATE, "reports") {
        val uid = requireUid()
        val id = randomId("rep")
        db.collection("reports").document(id).set(
            mapOf(
                "reporterId" to uid,
                "kind" to kind.take(24),
                "targetId" to targetId.take(128),
                "targetUserId" to targetUserId.take(128),
                "snippet" to snippet.take(200),
                "reason" to reason.take(120),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun deleteAccountDocuments(): Result<Unit> =
        runSafe(OperationType.DELETE, "users/deleteAll") {
            val uid = requireUid()
            val me = db.collection("users").document(uid).get().await()
            check(me.getBoolean("suspended") != true && (me.getLong("strikes") ?: 0L) < 2) {
                L("A suspended account cannot be deleted.", "Suspended account delete nahi ho sakta.")
            }
            var failed = 0
            // Keep going after a failure, so one blocked document does not stop the rest
            suspend fun attempt(block: suspend () -> Unit) {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
                    failed++
                }
            }

            suspend fun deleteAll(query: com.google.firebase.firestore.Query) = attempt {
                query.get().await().documents.forEach { doc -> attempt { doc.reference.delete().await() } }
            }

            // Own content, with what sits under it (comments, updates) removed first
            val children = mapOf(
                "posts" to "comments", "reels" to "comments", "stories" to "comments",
                "dreams" to "updates", "highlights" to null
            )
            for ((name, child) in children) {
                attempt {
                    db.collection(name).whereEqualTo("userId", uid).get().await().documents.forEach { doc ->
                        if (child != null) {
                            val key = if (child == "updates") "dreamId" else "parentDocId"
                            deleteAll(doc.reference.collection(child).whereEqualTo(key, doc.id))
                        }
                        if (name == "stories") {
                            deleteAll(doc.reference.collection("answers").whereEqualTo("storyOwnerId", uid))
                        }
                        attempt { doc.reference.delete().await() }
                    }
                }
            }

            // Messages rehte hain; sirf groups se naam hata do
            attempt {
                db.collection("groups").whereArrayContains("members", uid).get().await().documents.forEach { room ->
                    attempt {
                        val members = room.get("members") as? List<*> ?: emptyList<Any>()
                        if (members.size > 1) {
                            room.reference.update(
                                mapOf(
                                    "members" to FieldValue.arrayRemove(uid),
                                    "admins" to FieldValue.arrayRemove(uid),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        } else if (room.getString("ownerId") == uid) {
                            room.reference.delete().await()
                        }
                    }
                }
            }

            deleteAll(db.collection("notifs").whereEqualTo("toUserId", uid))

            // The profile goes last, and only if everything above worked, so the user can retry
            if (failed > 0) error("$failed items could not be deleted")
            db.collection("users").document(uid).collection("private").document("prefs").delete().await()
            db.collection("users").document(uid).delete().await()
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
