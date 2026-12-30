package com.example.ui.screens

import com.example.util.L
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import com.example.ui.Text
import androidx.compose.runtime.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Naya user dost ka code daale to dono ko 20 coins (ek baar). */
private suspend fun useInvite(code: String): String {
    val db = FirebaseFirestore.getInstance()
    val me = FirebaseAuth.getInstance().currentUser?.uid ?: return L("Please sign in.", "Login karo.")
    if (code == me || code.isBlank() || "/" in code) return L("Enter your friend's correct code.", "Dost ka sahi code daalo.")
    return try {
        val batch = db.batch()
        batch.set(db.collection("referrals").document(me), mapOf("inviter" to code, "at" to FieldValue.serverTimestamp()))
        val wallets = db.collection("wallets")
        batch.update(wallets.document(me), mapOf("coins" to FieldValue.increment(20), "lastRef" to me))
        batch.update(wallets.document(code), mapOf("coins" to FieldValue.increment(20), "lastRef" to me, "refCount" to FieldValue.increment(1)))
        batch.commit().await()
        L("You both got 20 coins!", "Dono ko 20 coins mil gaye!")
    } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
        L("The code did not apply. It works only once on a new account.", "Code nahi laga. Ye sirf naye account par ek baar chalta hai.")
    }
}

@Composable
fun InviteButton() {
    var open by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    TextButton(onClick = { open = true }) { Text("Invite & Earn") }
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Invite & Earn") },
        text = {
            Column {
                Text(L("Your code:", "Aapka code:"))
                SelectionContainer { Text(FirebaseAuth.getInstance().currentUser?.uid ?: "") }
                OutlinedTextField(value = code, onValueChange = { code = it.trim() }, label = { Text(com.example.util.L("Friend's code", "Dost ka code")) })
                Text(message)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && code.isNotBlank(), onClick = {
                busy = true
                scope.launch { message = useInvite(code); busy = false }
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Close") } }
    )
}
