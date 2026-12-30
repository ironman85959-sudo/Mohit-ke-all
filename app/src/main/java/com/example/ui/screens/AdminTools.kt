package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.example.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.UserProfile
import com.example.data.repository.EconomyRepository
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val store get() = FirebaseFirestore.getInstance()

/** 400 ke batch me likhta hai (Firestore ek batch me 500 tak leta hai). */
private suspend fun deleteAll(refs: List<DocumentReference>): String {
    refs.chunked(400).forEach { part ->
        val b = store.batch()
        part.forEach { b.delete(it) }
        b.commit().await()
    }
    return com.example.util.L("${refs.size} deleted", "${refs.size} delete ho gaye")
}

private suspend fun giveAll(users: List<UserProfile>, collection: String, field: String, amount: Long): String {
    users.chunked(400).forEach { part ->
        val b = store.batch()
        part.forEach { u ->
            b.set(store.collection(collection).document(u.id), mapOf(field to FieldValue.increment(amount)), SetOptions.merge())
        }
        b.commit().await()
    }
    return com.example.util.L("+$amount $field to ${users.size} users", "${users.size} users ko +$amount $field")
}

private suspend fun userInfo(u: UserProfile, users: List<UserProfile>): String {
    val w = store.collection("wallets").document(u.id).get().await()
    val d = store.collection("dwallets").document(u.id).get().await()
    val posts = store.collection("posts").whereEqualTo("userId", u.id).get().await().size()
    val reels = store.collection("reels").whereEqualTo("userId", u.id).get().await().size()
    val followers = users.count { u.id in it.following }
    return "@${u.name}\nID: ${u.id}\nCoins: ${w.getLong("coins") ?: 0}\nDiamonds: ${d.getLong("diamonds") ?: 0}\n" +
        "Owned items: ${((w.get("owned") as? List<*>)?.size ?: 0) + ((d.get("owned") as? List<*>)?.size ?: 0)}\n" +
        "Followers: $followers · Following: ${u.following.size}\nPosts: $posts · Reels: $reels\n" +
        "Verified: ${u.verified} · Strikes: ${u.strikes} · Suspended: ${u.suspended}"
}

private suspend fun richest(users: List<UserProfile>, collection: String, field: String): String {
    val names = users.associate { it.id to it.name }
    val docs = store.collection(collection).get().await().documents
    return docs.sortedByDescending { it.getLong(field) ?: 0L }.take(20)
        .mapIndexed { i, d -> "${i + 1}. ${names[d.id] ?: d.id.take(6)}: ${d.getLong(field) ?: 0}" }
        .joinToString("\n").ifBlank { com.example.util.L("No data", "Koi data nahi") }
}

private suspend fun contentRefs(uid: String): List<DocumentReference> =
    listOf("posts", "reels").flatMap { c ->
        (store.collection(c).whereEqualTo("userId", uid).get().await().documents +
            store.collection(c).whereEqualTo("uid", uid).get().await().documents).map { it.reference }
    }.distinctBy { it.path }

private suspend fun paymentSummary(): String {
    val docs = store.collection("purchases").get().await().documents
    val rupees = docs.filter { it.getString("status") == "approved" }
        .sumOf { d -> PACKS.find { it.id == d.getString("pack") }?.rupees ?: 0 }
    val count = docs.groupingBy { it.getString("status") ?: "?" }.eachCount()
    return com.example.util.L("Approved: ${count["approved"] ?: 0}\nPending: ${count["pending"] ?: 0}\nRejected: ${count["rejected"] ?: 0}\nApproved earnings (at current pack prices): ₹$rupees", "Approved: ${count["approved"] ?: 0}\nPending: ${count["pending"] ?: 0}\nRejected: ${count["rejected"] ?: 0}\nApproved kamai (aaj ke pack price se): ₹$rupees")
}

/** Admin ke 12 extra tools. */
@Composable
fun AdminTools(users: List<UserProfile>, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<UserProfile?>(null) }
    var amount by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Pair<String, suspend () -> String>?>(null) }

    fun run(block: suspend () -> String) {
        if (busy) return
        busy = true
        result = com.example.util.L("Please wait…", "Ruko…")
        scope.launch {
            result = try {
                block()
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
                e.message ?: "Fail"
            }
            busy = false
        }
    }
    val n = amount.toLongOrNull() ?: 0L

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (result.isNotBlank()) Card(Modifier.fillMaxWidth()) { Text(result, Modifier.padding(12.dp)) }

        Text(com.example.util.L("For everyone", "Sabke liye"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(amount, { v -> amount = v.filter(Char::isDigit).take(6) }, label = { Text("Amount") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = n > 0 && !busy, onClick = { confirm = com.example.util.L("Give $n coins to all ${users.size} users?", "Sabhi ${users.size} users ko $n coins dene hain?") to { giveAll(users, "wallets", "coins", n) } }) { Text(com.example.util.L("1. Coins to all", "1. Sabko coins")) }
        Button(enabled = n > 0 && !busy, onClick = { confirm = com.example.util.L("Give $n diamonds to all ${users.size} users?", "Sabhi ${users.size} users ko $n diamonds dene hain?") to { giveAll(users, "dwallets", "diamonds", n) } }) { Text(com.example.util.L("2. Diamonds to all", "2. Sabko diamonds")) }
        OutlinedButton(onClick = { run { richest(users, "wallets", "coins") } }) { Text("3. Top coin holders") }
        OutlinedButton(onClick = { run { richest(users, "dwallets", "diamonds") } }) { Text("4. Top diamond holders") }
        OutlinedButton(onClick = {
            result = users.map { u -> u to users.count { u.id in it.following } }.sortedByDescending { it.second }.take(20)
                .mapIndexed { i, p -> "${i + 1}. ${p.first.name}: ${p.second}" }.joinToString("\n")
        }) { Text(com.example.util.L("5. Most followers", "5. Sabse zyada followers")) }
        OutlinedButton(onClick = { run { paymentSummary() } }) { Text(com.example.util.L("6. Payment summary", "6. Payments ka hisaab")) }
        OutlinedButton(onClick = {
            confirm = com.example.util.L("Delete all stories older than 24 hours?", "24 ghante se purani saari stories delete karni hain?") to {
                val limit = System.currentTimeMillis() - 86_400_000L
                val old = store.collection("stories").get().await().documents.filter {
                    val t = (it.getTimestamp("time") ?: it.getTimestamp("createdAt"))?.toDate()?.time
                    t != null && t < limit
                }
                deleteAll(old.map { it.reference })
            }
        }) { Text(com.example.util.L("7. Clean old stories", "7. Purani stories saaf karo")) }

        Text(com.example.util.L("For one user", "Ek user ke liye"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(query, { query = it; target = null }, label = { Text(com.example.util.L("User name", "User ka naam")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (target == null && query.isNotBlank()) {
            users.filter { it.name.contains(query.trim(), ignoreCase = true) }.take(5).forEach { u ->
                TextButton(onClick = { target = u; query = u.name }) { Text("@${u.name}") }
            }
        }
        val u = target
        if (u != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(selected = true, onClick = { target = null }, label = { Text("@${u.name} ✕") }) }
            OutlinedButton(onClick = { run { userInfo(u, users) } }) { Text("8. Poori jaankari") }
            OutlinedButton(onClick = {
                confirm = com.example.util.L("Delete all posts and reels of @${u.name}? They cannot be restored.", "@${u.name} ke saare posts aur reels delete karne hain? Wapas nahi aayenge.") to { deleteAll(contentRefs(u.id)) }
            }) { Text(com.example.util.L("9. Delete all posts and reels", "9. Saare posts aur reels delete")) }
            OutlinedButton(onClick = {
                confirm = com.example.util.L("Reset today's task claims of @${u.name}?", "@${u.name} ke aaj ke task claims reset karne hain?") to {
                    val today = EconomyRepository.today()
                    deleteAll(store.collection("claims").whereEqualTo("uid", u.id).get().await().documents
                        .filter { it.getString("period") == today }.map { it.reference })
                }
            }) { Text(com.example.util.L("10. Reset today's tasks", "10. Aaj ke tasks reset")) }
            OutlinedButton(onClick = {
                confirm = com.example.util.L("Remove this month's game scores of @${u.name}?", "@${u.name} ke is mahine ke game scores hatane hain?") to {
                    val month = EconomyRepository.month()
                    deleteAll(store.collection("scores").whereEqualTo("uid", u.id).get().await().documents
                        .filter { it.getString("month") == month }.map { it.reference })
                }
            }) { Text(com.example.util.L("11. Remove game scores (cheating)", "11. Game scores hatao (cheating)")) }
            OutlinedButton(onClick = {
                confirm = com.example.util.L("Remove all banners, theme and badges of @${u.name}?", "@${u.name} ke saare banner, theme aur badges utaarne hain?") to {
                    store.collection("profileStyle").document(u.id)
                        .set(mapOf("bannerId" to "", "themeId" to "", "badges" to emptyList<String>()), SetOptions.merge()).await()
                    com.example.util.L("Profile style reset", "Profile style reset ho gaya")
                }
            }) { Text("12. Profile style reset") }
        }
    }

    confirm?.let { (title, action) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(com.example.util.L("Are you sure?", "Pakka?")) },
            text = { Text(title) },
            confirmButton = { TextButton(onClick = { confirm = null; run(action) }) { Text(com.example.util.L("Yes", "Haan")) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(com.example.util.L("No", "Nahi")) } }
        )
    }
}
