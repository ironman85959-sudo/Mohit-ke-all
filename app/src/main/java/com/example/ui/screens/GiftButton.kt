package com.example.ui.screens

import com.example.util.L
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import com.example.ui.Text
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Coins ya diamonds gift karo. Rules dono wallet ko isi gift se match karti hain. */
private suspend fun sendGift(to: String, kind: String, amount: Long): String {
    val db = FirebaseFirestore.getInstance()
    val from = FirebaseAuth.getInstance().currentUser?.uid ?: return L("Please sign in.", "Login karo.")
    val col = if (kind == "coins") "wallets" else "dwallets"
    val gift = db.collection("gifts").document()
    return try {
        db.runTransaction<String> { tx ->
            val mine = db.collection(col).document(from)
            val theirs = db.collection(col).document(to)
            val a = tx.get(mine)
            val have = a.getLong(kind) ?: 0L
            if (have < amount) return@runTransaction L("You do not have that many $kind.", "Itne $kind nahi hain.")
            tx.set(gift, mapOf("from" to from, "to" to to, "kind" to kind, "amount" to amount, "at" to FieldValue.serverTimestamp()))
            tx.update(mine, mapOf(kind to have - amount, "lastGift" to gift.id))
            tx.update(theirs, mapOf(kind to FieldValue.increment(amount), "lastGift" to gift.id))
            L("Gift sent!", "Gift bhej diya!")
        }.await()
    } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
        L("Gift not sent: ${e.message}", "Gift nahi gaya: ${e.message}")
    }
}

@Composable
fun GiftButton(toUid: String) {
    var open by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf("coins") }
    var text by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    OutlinedButton(onClick = { message = ""; open = true }) { Text("Gift") }
    if (!open) return
    val amount = text.toLongOrNull() ?: 0L
    AlertDialog(
        onDismissRequest = { if (!busy) open = false },
        title = { Text(L("Send gift", "Gift bhejo")) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("coins", "diamonds").forEach {
                        FilterChip(selected = kind == it, onClick = { kind = it }, label = { Text(it) })
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter(Char::isDigit).take(6) },
                    label = { Text(com.example.util.L("How many", "Kitne")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Text(message)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && amount > 0, onClick = {
                busy = true
                scope.launch {
                    message = sendGift(toUid, kind, amount)
                    text = ""
                    busy = false
                }
            }) { Text("Send") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { open = false }) { Text("Close") } }
    )
}
