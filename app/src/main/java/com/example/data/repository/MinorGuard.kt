package com.example.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** 18 se kam wale ko sirf wahi message ya call kar sakta hai jise wo khud follow karta hai. */
object MinorGuard {
    val MESSAGE: String get() = com.example.util.L("Only people this user follows can contact them.", "Is user ko sirf wahi contact kar sakte hain jinhe wo follow karta hai.")

    suspend fun blocked(me: String, peer: String): Boolean {
        val doc = FirebaseFirestore.getInstance().collection("users").document(peer).get().await()
        if (doc.getBoolean("minor") != true) return false
        return me !in ((doc.get("following") as? List<*>) ?: emptyList<Any>())
    }
}
