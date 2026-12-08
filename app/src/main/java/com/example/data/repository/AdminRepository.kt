package com.example.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** Web jaisa strikes + admin actions (users/{uid}: strikes, strikeAt, suspended, reason, suspendedAt; reports collection). */
class AdminRepository(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    data class AdminReport(
        val id: String,
        val by: String,
        val kind: String,
        val tid: String,
        val tuid: String,
        val reason: String,
        val txt: String,
        val time: Timestamp?
    )

    fun observeReports(): Flow<List<AdminReport>> =
        db.collection("reports")
            .orderBy("time", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.documents.map { d ->
                    AdminReport(
                        id = d.id,
                        by = d.getString("by").orEmpty(),
                        kind = d.getString("kind").orEmpty(),
                        tid = d.getString("tid").orEmpty(),
                        tuid = d.getString("tuid").orEmpty(),
                        reason = d.getString("reason").orEmpty(),
                        txt = d.getString("txt").orEmpty(),
                        time = d.getTimestamp("time")
                    )
                }
            }
            .catch { emit(emptyList()) }

    /** verifyRequests/{uid} me jo pending hain unke uids. */
    fun observeVerifyRequests(): Flow<Set<String>> =
        db.collection("verifyRequests")
            .snapshots()
            .map { snap -> snap.documents.map { it.id }.toSet() }
            .catch { emit(emptySet()) }

    /** field = "verified" ya "glow". Verified dene par request hata dete hain. */
    suspend fun setFlag(uid: String, field: String, value: Boolean) {
        db.collection("users").document(uid).update(field, value).await()
        if (field == "verified") {
            runCatching { db.collection("verifyRequests").document(uid).delete().await() }
        }
    }

    suspend fun rejectVerify(uid: String) {
        db.collection("verifyRequests").document(uid).delete().await()
    }

    suspend fun suspendUser(uid: String, reason: String) {
        db.collection("users").document(uid).update(
            mapOf(
                "suspended" to true,
                "reason" to reason.take(120),
                "suspendedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun unsuspendUser(uid: String) {
        db.collection("users").document(uid).update(
            mapOf(
                "suspended" to false,
                "reason" to "",
                "suspendedAt" to FieldValue.delete(),
                "strikeAt" to FieldValue.delete()
            )
        ).await()
    }

    /** 1 strike = warning, 2 = 24 ghante suspend, 3 = permanent (web jaisa). Naya count return karta hai. */
    suspend fun addStrike(uid: String, currentStrikes: Int): Int {
        val n = currentStrikes + 1
        val updates = hashMapOf<String, Any>(
            "strikes" to n,
            "strikeAt" to FieldValue.serverTimestamp()
        )
        if (n >= 3) {
            updates["suspended"] = true
            updates["reason"] = "Permanently suspended after 3 strikes for abusive language in chat. Contact support to appeal."
            updates["suspendedAt"] = FieldValue.serverTimestamp()
        }
        db.collection("users").document(uid).update(updates).await()
        return n
    }

    suspend fun removeStrike(uid: String, had: Int, suspended: Boolean, all: Boolean) {
        val n = if (all) 0 else maxOf(0, had - 1)
        val updates = hashMapOf<String, Any>(
            "strikes" to n,
            "strikeAt" to FieldValue.delete()
        )
        if (had >= 3 && suspended) {
            updates["suspended"] = false
            updates["reason"] = ""
            updates["suspendedAt"] = FieldValue.delete()
        }
        db.collection("users").document(uid).update(updates).await()
    }

    suspend fun dismissReport(id: String) {
        db.collection("reports").document(id).delete().await()
    }
}
