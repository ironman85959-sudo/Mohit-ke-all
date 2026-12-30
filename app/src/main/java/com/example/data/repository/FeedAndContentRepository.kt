package com.example.data.repository

import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import com.google.firebase.Timestamp
import android.content.Context
import com.example.R
import com.example.data.model.CommentItem
import com.example.data.model.DreamItem
import com.example.data.model.DreamUpdate
import com.example.data.model.HighlightItem
import com.example.data.model.OperationType
import com.example.data.model.PostItem
import com.example.data.model.ReelItem
import com.example.data.model.StoryAnswer
import com.example.data.model.StoryItem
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

class FeedAndContentRepository(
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

    private fun photoOf(u: Map<String, Any>): String? =
        (u["photoUrl"] as? String)?.takeIf { it.isNotBlank() } ?: (u["photo"] as? String)?.takeIf { it.isNotBlank() }

    // --- POSTS ---

    // Web app (filtrom-dd311) ke posts padhta hai: uid/img/imgs/time/poll/votes/collab/cok
    fun observeActivePosts(): Flow<List<PostItem>> =
        combine(
            db.collection("posts")
                .orderBy("time", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(200)
                .snapshots(),
            // Purane Android posts me "time" nahi tha, unme sirf "createdAt" hai
            db.collection("posts")
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(200)
                .snapshots(),
            db.collection("users").snapshots()
        ) { webSnap, androidSnap, usersSnap ->
            val users = usersSnap.documents.associate { it.id to it.data.orEmpty() }
            (webSnap.documents + androidSnap.documents)
                .distinctBy { it.id }
                .mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    webPostToItem(doc.id, data, users)
                }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    @Suppress("UNCHECKED_CAST")
    private fun webPostToItem(
        id: String,
        d: Map<String, Any>,
        users: Map<String, Map<String, Any>>
    ): PostItem? {
        val uid = (d["uid"] as? String) ?: (d["userId"] as? String) ?: return null
        val u = users[uid].orEmpty()
        val imgs = ((d["imgs"] ?: d["imageUrls"]) as? List<*>)?.filterIsInstance<String>().orEmpty()
        val one = (d["img"] as? String)?.takeIf { it.isNotBlank() }
        val sched = ((d["sched"] ?: d["scheduledAt"]) as? Number)?.toLong()
        if (sched != null && sched > System.currentTimeMillis()) return null
        return PostItem(
            id = id,
            userId = uid,
            authorName = u["name"] as? String ?: "user",
            authorColor = u["color"] as? String ?: "#3B4CCA",
            authorPhoto = photoOf(u),
            text = d["text"] as? String ?: "",
            imageUrls = if (imgs.isNotEmpty()) imgs else listOfNotNull(one),
            pollOptions = ((d["poll"] ?: d["pollOptions"]) as? List<*>)?.filterIsInstance<String>().orEmpty(),
            pollVotes = ((d["votes"] ?: d["pollVotes"]) as? Map<String, Any>).orEmpty(),
            likes = (d["likes"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            commentsCount = (d["comments"] as? List<*>)?.size ?: (d["commentsCount"] as? Number)?.toInt() ?: 0,
            collabUid = (d["collab"] ?: d["collabUid"]) as? String,
            collabAccepted = (d["cok"] ?: d["collabAccepted"]) as? Boolean ?: false,
            scheduledAt = sched,
            createdAt = (d["time"] ?: d["createdAt"]) as? Timestamp
        )
    }

    fun observeArchivedPosts(uid: String): Flow<List<PostItem>> =
        db.collection("posts")
            .whereEqualTo("userId", uid)
            .whereEqualTo("archived", true)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(PostItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observePostComments(postId: String): Flow<List<CommentItem>> =
        db.collection("posts").document(postId).collection("comments")
            .whereEqualTo("parentDocId", postId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(CommentItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun createPost(
        me: UserProfile,
        text: String,
        imageUrls: List<String>,
        pollOptions: List<String>,
        scheduledAt: Long?,
        collabUid: String?
    ): Result<String> = runSafe(OperationType.CREATE, "posts") {
        val uid = requireUid()
        val id = randomId("pst")
        val payload = hashMapOf<String, Any?>(
            // web schema (feed/profile/order inhi par chalte hain)
            "uid" to uid,
            "img" to imageUrls.firstOrNull(),
            "imgs" to imageUrls.take(6).takeIf { it.size > 1 },
            "poll" to pollOptions.take(4).takeIf { it.isNotEmpty() },
            "votes" to emptyMap<String, Any>(),
            "comments" to emptyList<Any>(),
            "collab" to collabUid?.takeIf { it.isNotBlank() },
            "cok" to false,
            "sched" to scheduledAt,
            "time" to FieldValue.serverTimestamp(),
            // Android schema
            "userId" to uid,
            "authorName" to me.name.ifBlank { "user" }.take(40),
            "authorColor" to me.color.ifBlank { "#3B4CCA" },
            "authorPhoto" to me.photoUrl?.takeIf { it.length <= 300000 },
            "text" to text.trim().take(2000),
            "imageUrls" to imageUrls.take(6),
            "pollOptions" to pollOptions.take(4),
            "pollVotes" to emptyMap<String, Any>(),
            "likes" to emptyList<String>(),
            "commentsCount" to 0,
            "collabUid" to collabUid?.takeIf { it.isNotBlank() },
            "collabAccepted" to false,
            "archived" to false,
            "scheduledAt" to scheduledAt,
            "edited" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        db.collection("posts").document(id).set(payload).await()
        id
    }

    suspend fun togglePostLike(post: PostItem): Result<Unit> =
        runSafe(OperationType.UPDATE, "posts/${post.id}/like") {
            val uid = requireUid()
            val updateVal = if (uid in post.likes) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            db.collection("posts").document(post.id).update(
                mapOf("likes" to updateVal, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun votePostPoll(post: PostItem, optionIndex: Int): Result<Unit> =
        runSafe(OperationType.UPDATE, "posts/${post.id}/vote") {
            val uid = requireUid()
            val nextVotes = post.pollVotes.toMutableMap()
            nextVotes[uid] = optionIndex
            db.collection("posts").document(post.id).update(
                mapOf("pollVotes" to nextVotes, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun editPost(postId: String, newText: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "posts/$postId/edit") {
            db.collection("posts").document(postId).update(
                mapOf(
                    "text" to newText.trim().take(2000),
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun setPostArchived(postId: String, archived: Boolean): Result<Unit> =
        runSafe(OperationType.UPDATE, "posts/$postId/archive") {
            db.collection("posts").document(postId).update(
                mapOf("archived" to archived, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun acceptPostCollab(postId: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "posts/$postId/collab") {
            db.collection("posts").document(postId).update(
                mapOf("collabAccepted" to true, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun deletePost(postId: String): Result<Unit> =
        runSafe(OperationType.DELETE, "posts/$postId") {
            db.collection("posts").document(postId).delete().await()
        }

    suspend fun addPostComment(
        postId: String,
        me: UserProfile,
        text: String,
        replyToId: String?
    ): Result<Unit> = runSafe(OperationType.CREATE, "posts/$postId/comments") {
        val uid = requireUid()
        val cid = randomId("cmt")
        val commentPayload = hashMapOf<String, Any?>(
            "parentDocId" to postId,
            "userId" to uid,
            "authorName" to me.name.ifBlank { "user" }.take(40),
            "authorColor" to me.color.ifBlank { "#3B4CCA" },
            "text" to text.trim().take(500),
            "replyToId" to replyToId?.takeIf { it.isNotBlank() },
            "likes" to emptyList<String>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        val batch = db.batch()
        batch.set(
            db.collection("posts").document(postId).collection("comments").document(cid),
            commentPayload
        )
        batch.update(
            db.collection("posts").document(postId),
            mapOf(
                "commentsCount" to FieldValue.increment(1),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    suspend fun deletePostComment(postId: String, commentId: String): Result<Unit> =
        runSafe(OperationType.DELETE, "posts/$postId/comments/$commentId") {
            db.collection("posts").document(postId).collection("comments").document(commentId).delete().await()
        }

    // --- STORIES & HIGHLIGHTS ---

    fun observePublicStories(): Flow<List<StoryItem>> =
        db.collection("stories")
            .whereEqualTo("closeFriendsOnly", false)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(StoryItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }
            }

    fun observeCloseFriendStories(uid: String): Flow<List<StoryItem>> =
        db.collection("stories")
            .whereArrayContains("allowedViewers", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(StoryItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }
            }

    fun observeMyStories(uid: String): Flow<List<StoryItem>> =
        db.collection("stories")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(StoryItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }
            }

    fun observeStoryAnswers(storyId: String, storyOwnerId: String): Flow<List<StoryAnswer>> =
        db.collection("stories").document(storyId).collection("answers")
            .whereEqualTo("storyOwnerId", storyOwnerId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(StoryAnswer::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeStoryComments(storyId: String): Flow<List<CommentItem>> =
        db.collection("stories").document(storyId).collection("comments")
            .whereEqualTo("parentDocId", storyId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(CommentItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeHighlights(): Flow<List<HighlightItem>> =
        db.collection("highlights")
            .whereEqualTo("visible", true)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(HighlightItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun createStory(
        me: UserProfile,
        imageUrl: String?,
        videoUrl: String?,
        transition: String,
        soundName: String?,
        closeFriendsOnly: Boolean,
        closeFriendsList: List<String>,
        pollQuestion: String?,
        pollOptionA: String?,
        pollOptionB: String?,
        askQuestion: String?
    ): Result<String> = runSafe(OperationType.CREATE, "stories") {
        val uid = requireUid()
        val id = randomId("str")
        val viewers = if (closeFriendsOnly) {
            (closeFriendsList + uid).distinct().take(500)
        } else {
            emptyList()
        }
        val payload = hashMapOf<String, Any?>(
            "userId" to uid,
            "authorName" to me.name.ifBlank { "user" }.take(40),
            "authorColor" to me.color.ifBlank { "#3B4CCA" },
            "authorPhoto" to me.photoUrl?.takeIf { it.length <= 300000 },
            "imageUrl" to imageUrl?.takeIf { it.isNotBlank() },
            "videoUrl" to videoUrl?.takeIf { it.isNotBlank() },
            "transition" to transition.take(32),
            "soundName" to soundName?.takeIf { it.isNotBlank() }?.take(80),
            "closeFriendsOnly" to closeFriendsOnly,
            "allowedViewers" to viewers,
            "pollQuestion" to pollQuestion?.takeIf { it.isNotBlank() }?.take(120),
            "pollOptionA" to pollOptionA?.takeIf { it.isNotBlank() }?.take(40),
            "pollOptionB" to pollOptionB?.takeIf { it.isNotBlank() }?.take(40),
            "pollVotes" to emptyMap<String, Any>(),
            "askQuestion" to askQuestion?.takeIf { it.isNotBlank() }?.take(120),
            "views" to emptyList<String>(),
            "likes" to emptyList<String>(),
            "expiresAtMs" to (System.currentTimeMillis() + 86_400_000L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        db.collection("stories").document(id).set(payload).await()
        id
    }

    suspend fun markStoryViewed(story: StoryItem): Result<Unit> =
        runSafe(OperationType.UPDATE, "stories/${story.id}/view") {
            val uid = requireUid()
            if (uid in story.views) return@runSafe
            db.collection("stories").document(story.id).update(
                mapOf(
                    "views" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun toggleStoryLike(story: StoryItem): Result<Unit> =
        runSafe(OperationType.UPDATE, "stories/${story.id}/like") {
            val uid = requireUid()
            val updateVal = if (uid in story.likes) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            db.collection("stories").document(story.id).update(
                mapOf("likes" to updateVal, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun voteStoryPoll(story: StoryItem, optionIndex: Int): Result<Unit> =
        runSafe(OperationType.UPDATE, "stories/${story.id}/vote") {
            val uid = requireUid()
            val next = story.pollVotes.toMutableMap()
            next[uid] = optionIndex
            db.collection("stories").document(story.id).update(
                mapOf("pollVotes" to next, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun submitStoryAnswer(story: StoryItem, me: UserProfile, text: String): Result<Unit> =
        runSafe(OperationType.CREATE, "stories/${story.id}/answers") {
            val uid = requireUid()
            val id = randomId("ans")
            db.collection("stories").document(story.id).collection("answers").document(id).set(
                mapOf(
                    "storyId" to story.id,
                    "storyOwnerId" to story.userId,
                    "userId" to uid,
                    "authorName" to me.name.ifBlank { "user" }.take(40),
                    "text" to text.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun addStoryComment(storyId: String, me: UserProfile, text: String): Result<Unit> =
        runSafe(OperationType.CREATE, "stories/$storyId/comments") {
            val uid = requireUid()
            val id = randomId("scmt")
            db.collection("stories").document(storyId).collection("comments").document(id).set(
                mapOf(
                    "parentDocId" to storyId,
                    "userId" to uid,
                    "authorName" to me.name.ifBlank { "user" }.take(40),
                    "authorColor" to me.color.ifBlank { "#3B4CCA" },
                    "text" to text.trim().take(500),
                    "likes" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun deleteStory(storyId: String): Result<Unit> =
        runSafe(OperationType.DELETE, "stories/$storyId") {
            db.collection("stories").document(storyId).delete().await()
        }

    suspend fun saveStoryToHighlight(title: String, story: StoryItem, existing: HighlightItem?): Result<Unit> =
        runSafe(OperationType.WRITE, "highlights") {
            val uid = requireUid()
            val itemMap = hashMapOf<String, Any>(
                "storyId" to story.id,
                "imageUrl" to (story.imageUrl ?: ""),
                "videoUrl" to (story.videoUrl ?: ""),
                "savedAtMs" to System.currentTimeMillis()
            )
            if (existing != null) {
                val nextItems = (existing.items + itemMap).take(30)
                db.collection("highlights").document(existing.id).update(
                    mapOf("items" to nextItems, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            } else {
                val id = randomId("hl")
                db.collection("highlights").document(id).set(
                    mapOf(
                        "userId" to uid,
                        "title" to title.trim().ifBlank { "Highlights" }.take(40),
                        "visible" to true,
                        "items" to listOf(itemMap),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

    suspend fun deleteHighlight(highlightId: String): Result<Unit> =
        runSafe(OperationType.DELETE, "highlights/$highlightId") {
            db.collection("highlights").document(highlightId).delete().await()
        }

    // --- REELS ---

    // Ek query ko rules deny kare to baaki queries chalti rahein
    private fun safeDocs(q: com.google.firebase.firestore.Query):
        Flow<List<com.google.firebase.firestore.DocumentSnapshot>> =
        q.snapshots()
            .map { it.documents }
            .catch { emit(emptyList()) }

    fun observeReels(): Flow<List<ReelItem>> =
        combine(
            safeDocs(
                db.collection("reels")
                    .orderBy("time", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(200)
            ),
            safeDocs(
                db.collection("reels")
                    .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(200)
            ),
            // Purani strict rules ke liye: sirf published reels
            safeDocs(db.collection("reels").whereEqualTo("published", true).limit(200)),
            db.collection("users").snapshots()
        ) { webDocs, androidDocs, publishedDocs, usersSnap ->
            val users = usersSnap.documents.associate { it.id to it.data.orEmpty() }
            (webDocs + androidDocs + publishedDocs)
                .distinctBy { it.id }
                .mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    webReelToItem(doc.id, data, users)
                }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    @Suppress("UNCHECKED_CAST")
    private fun webReelToItem(
        id: String,
        d: Map<String, Any>,
        users: Map<String, Map<String, Any>>
    ): ReelItem? {
        if (d["published"] == false) return null
        val uid = (d["uid"] as? String) ?: (d["userId"] as? String) ?: return null
        val video = ((d["video"] ?: d["videoUrl"]) as? String)?.takeIf { it.isNotBlank() } ?: return null
        val u = users[uid].orEmpty()
        val snd = d["sound"] as? Map<String, Any>
        return ReelItem(
            id = id,
            userId = uid,
            authorName = u["name"] as? String ?: (d["authorName"] as? String) ?: "user",
            authorColor = u["color"] as? String ?: (d["authorColor"] as? String) ?: "#3B4CCA",
            authorPhoto = photoOf(u) ?: d["authorPhoto"] as? String,
            videoUrl = video,
            thumbUrl = (d["thumb"] ?: d["thumbUrl"]) as? String,
            caption = d["caption"] as? String ?: "",
            description = d["description"] as? String ?: "",
            filterName = d["filterName"] as? String,
            overlaySummary = d["overlaySummary"] as? String,
            soundName = (snd?.get("name") as? String) ?: d["soundName"] as? String,
            soundUrl = (snd?.get("url") as? String) ?: d["soundUrl"] as? String,
            published = true,
            likes = (d["likes"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            views = (d["views"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            commentsCount = (d["comments"] as? List<*>)?.size ?: (d["commentsCount"] as? Number)?.toInt() ?: 0,
            createdAt = (d["time"] ?: d["createdAt"]) as? Timestamp,
            updatedAt = d["updatedAt"] as? Timestamp
        )
    }

    fun observeReelComments(reelId: String): Flow<List<CommentItem>> =
        db.collection("reels").document(reelId).collection("comments")
            .whereEqualTo("parentDocId", reelId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(CommentItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun createReel(
        me: UserProfile,
        videoUrl: String,
        thumbUrl: String?,
        caption: String,
        filterName: String?,
        overlaySummary: String?,
        soundName: String?,
        soundUrl: String?,
        description: String = "",
        reelId: String? = null
    ): Result<String> = runSafe(OperationType.CREATE, "reels") {
        val uid = requireUid()
        val id = reelId ?: randomId("rl")
        // upload retry par wahi reel dobara na bane (likes/views reset ho jate)
        if (reelId != null && db.collection("reels").document(id).get().await().exists()) return@runSafe id
        val payload = hashMapOf<String, Any?>(
            // web schema
            "uid" to uid,
            "video" to videoUrl.take(2048),
            "thumb" to thumbUrl?.takeIf { it.length <= 300000 },
            "time" to FieldValue.serverTimestamp(),
            "comments" to emptyList<Any>(),
            "sound" to soundName?.let { n ->
                hashMapOf<String, Any?>("name" to n.take(80), "url" to (soundUrl?.take(2048) ?: ""))
            },
            // Android schema
            "userId" to uid,
            "authorName" to me.name.ifBlank { "user" }.take(40),
            "authorColor" to me.color.ifBlank { "#3B4CCA" },
            "authorPhoto" to me.photoUrl?.takeIf { it.length <= 300000 },
            "videoUrl" to videoUrl.take(2048),
            "thumbUrl" to thumbUrl?.takeIf { it.length <= 300000 },
            "caption" to caption.trim().take(500),
            "description" to description.trim().take(2000),
            "filterName" to filterName?.take(40),
            "overlaySummary" to overlaySummary?.take(300),
            "soundName" to soundName?.take(80),
            "soundUrl" to soundUrl?.take(2048),
            "published" to true,
            "likes" to emptyList<String>(),
            "views" to emptyList<String>(),
            "commentsCount" to 0,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        db.collection("reels").document(id).set(payload).await()
        id
    }

    suspend fun toggleReelLike(reel: ReelItem): Result<Unit> =
        runSafe(OperationType.UPDATE, "reels/${reel.id}/like") {
            val uid = requireUid()
            val op = if (uid in reel.likes) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            db.collection("reels").document(reel.id).update(
                mapOf("likes" to op, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun markReelViewed(reel: ReelItem): Result<Unit> =
        runSafe(OperationType.UPDATE, "reels/${reel.id}/view") {
            val uid = requireUid()
            if (uid in reel.views) return@runSafe
            db.collection("reels").document(reel.id).update(
                mapOf(
                    "views" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun addReelComment(reelId: String, me: UserProfile, text: String): Result<Unit> =
        runSafe(OperationType.CREATE, "reels/$reelId/comments") {
            val uid = requireUid()
            val cid = randomId("rcmt")
            val batch = db.batch()
            batch.set(
                db.collection("reels").document(reelId).collection("comments").document(cid),
                mapOf(
                    "parentDocId" to reelId,
                    "userId" to uid,
                    "authorName" to me.name.ifBlank { "user" }.take(40),
                    "authorColor" to me.color.ifBlank { "#3B4CCA" },
                    "text" to text.trim().take(500),
                    "likes" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("reels").document(reelId),
                mapOf(
                    "commentsCount" to FieldValue.increment(1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }

    suspend fun updateReel(reelId: String, caption: String, description: String): Result<Unit> =
        runSafe(OperationType.UPDATE, "reels/$reelId") {
            db.collection("reels").document(reelId).update(
                mapOf(
                    "caption" to caption.trim().take(500),
                    "description" to description.trim().take(2000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun deleteReel(reelId: String): Result<Unit> =
        runSafe(OperationType.DELETE, "reels/$reelId") {
            db.collection("reels").document(reelId).delete().await()
        }

    // --- DREAMS ---

    fun observeDreams(): Flow<List<DreamItem>> =
        db.collection("dreams")
            .whereEqualTo("published", true)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(DreamItem::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeDreamUpdates(dreamId: String): Flow<List<DreamUpdate>> =
        db.collection("dreams").document(dreamId).collection("updates")
            .whereEqualTo("dreamId", dreamId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(DreamUpdate::class.java, ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun createDream(me: UserProfile, text: String, note: String?): Result<String> =
        runSafe(OperationType.CREATE, "dreams") {
            val uid = requireUid()
            val id = randomId("drm")
            val payload = hashMapOf<String, Any?>(
                "userId" to uid,
                "authorName" to me.name.ifBlank { "user" }.take(40),
                "authorColor" to me.color.ifBlank { "#3B4CCA" },
                "authorPhoto" to me.photoUrl?.takeIf { it.length <= 300000 },
                "text" to text.trim().take(300),
                "note" to note?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "updatesCount" to 0,
                "supports" to emptyList<String>(),
                "achieved" to false,
                "published" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("dreams").document(id).set(payload).await()
            id
        }

    suspend fun toggleDreamSupport(dream: DreamItem): Result<Unit> =
        runSafe(OperationType.UPDATE, "dreams/${dream.id}/support") {
            val uid = requireUid()
            val op = if (uid in dream.supports) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            db.collection("dreams").document(dream.id).update(
                mapOf("supports" to op, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun toggleDreamAchieved(dream: DreamItem): Result<Unit> =
        runSafe(OperationType.UPDATE, "dreams/${dream.id}/achieved") {
            db.collection("dreams").document(dream.id).update(
                mapOf("achieved" to !dream.achieved, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    suspend fun addDreamUpdate(
        dreamId: String,
        me: UserProfile,
        text: String,
        imageUrl: String?
    ): Result<Unit> = runSafe(OperationType.CREATE, "dreams/$dreamId/updates") {
        val uid = requireUid()
        val id = randomId("dup")
        val payload = hashMapOf<String, Any?>(
            "dreamId" to dreamId,
            "userId" to uid,
            "authorName" to me.name.ifBlank { "user" }.take(40),
            "text" to text.trim().take(500),
            "imageUrl" to imageUrl?.takeIf { it.isNotBlank() },
            "cheers" to emptyList<String>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        val batch = db.batch()
        batch.set(
            db.collection("dreams").document(dreamId).collection("updates").document(id),
            payload
        )
        batch.update(
            db.collection("dreams").document(dreamId),
            mapOf(
                "updatesCount" to FieldValue.increment(1),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    suspend fun toggleDreamUpdateCheer(dreamId: String, update: DreamUpdate): Result<Unit> =
        runSafe(OperationType.UPDATE, "dreams/$dreamId/updates/${update.id}/cheer") {
            val uid = requireUid()
            val op = if (uid in update.cheers) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            db.collection("dreams").document(dreamId).collection("updates").document(update.id)
                .update(mapOf("cheers" to op, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        }

    suspend fun deleteDream(dreamId: String): Result<Unit> =
        runSafe(OperationType.DELETE, "dreams/$dreamId") {
            db.collection("dreams").document(dreamId).delete().await()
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
