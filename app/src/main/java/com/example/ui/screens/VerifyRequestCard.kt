package com.example.ui.screens

import com.example.util.L
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import com.example.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.call.Fb
import com.example.data.model.UiState
import com.example.ui.components.VerifiedBadge
import com.example.ui.viewmodel.FiltromViewModel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Settings me "Get Filtrom Verified". Support email / price / note Firestore `config/verify` se aate hain:
 * { email: "support@...", price: "30", note: "..." }  (app update ke bina badal sakte ho).
 */
@Composable
fun VerifyRequestCard(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val meState by vm.currentUserState.collectAsStateWithLifecycle()
    val me = (meState as? UiState.Success)?.data

    var cfg by remember { mutableStateOf<Map<String, Any?>>(emptyMap()) }
    var showDialog by remember { mutableStateOf(false) }
    var requested by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching {
            cfg = Fb.db(ctx).collection("config").document("verify").get().await().data.orEmpty()
        }
    }
    val email = (cfg["email"] as? String).orEmpty().trim()
    val price = (cfg["price"] as? String)?.takeIf { it.isNotBlank() } ?: "30"
    val note = (cfg["note"] as? String)?.takeIf { it.isNotBlank() }
        ?: L("To get Filtrom Verified, send a ₹$price recharge code to the support email with your username and User ID. ", "Filtrom Verified ke liye ₹$price ka recharge code support email par bhejo, saath me apna username aur User ID. ") +
        L("The admin will give the badge after verifying. Never send your password.", "Verify hone ke baad admin badge de dega. Apna password kabhi mat bhejna.")

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VerifiedBadge(24.dp)
                Text("Filtrom Verified", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (me?.verified == true) {
                Text(L("Your profile has the Filtrom Verified badge.", "Aapke profile par Filtrom Verified badge hai."), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    "Profile par chamakta verified badge pao.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Get Verified") }
            }
        }
    }

    if (showDialog && me != null) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Get Filtrom Verified") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(note, style = MaterialTheme.typography.bodyMedium)
                    if (email.isBlank()) {
                        Text(L("Support email is not set yet.", "Support email abhi set nahi hua."), color = MaterialTheme.colorScheme.error)
                    } else {
                        Text("Support: $email", fontWeight = FontWeight.Bold)
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val body = "Username: ${me.name}\nUser ID: ${me.userId}\n" +
                                    "Login email: ${FirebaseAuth.getInstance().currentUser?.email ?: "-"}\n\n" +
                                    "Recharge code (₹$price): \n\n(Password kabhi mat likhna.)"
                                val i = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:")
                                    putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
                                    putExtra(Intent.EXTRA_SUBJECT, "Filtrom Verified request")
                                    putExtra(Intent.EXTRA_TEXT, body)
                                }
                                runCatching { ctx.startActivity(i) }
                            }
                        ) { Text(com.example.util.L("Enter email", "Email likho")) }
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !requested,
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        Fb.db(ctx).collection("verifyRequests").document(me.userId).set(
                                            mapOf(
                                                "uid" to me.userId,
                                                "name" to me.name,
                                                "status" to "pending",
                                                "at" to System.currentTimeMillis()
                                            )
                                        ).await()
                                        requested = true
                                        vm.emitToast(com.example.util.L("Request sent to the admin.", "Request admin ko bhej di."))
                                    }.onFailure { vm.emitToast(L("Request was not sent.", "Request nahi gayi.")) }
                                }
                            }
                        ) { Text(if (requested) L("Request sent", "Request bhej di") else L("I have sent the email", "Maine email bhej diya")) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDialog = false }) { Text("Close") } }
        )
    }
}
