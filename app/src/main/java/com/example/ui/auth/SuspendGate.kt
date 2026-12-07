package com.example.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.DateFormat
import java.util.Date

const val ADMIN_EMAIL = "kuttabhai1222@gmail.com"

private data class SuspendInfo(val permanent: Boolean, val untilMs: Long?, val reason: String?)

/** Web jaisa: users/{uid}.suspended ya 2+ strikes ka 24h timeout ho to poori app band, sirf yeh screen. Admin exempt. */
@Composable
fun SuspendGate(uid: String, content: @Composable () -> Unit) {
    var info by remember(uid) { mutableStateOf<SuspendInfo?>(null) }

    DisposableEffect(uid) {
        val reg = FirebaseFirestore.getInstance().collection("users").document(uid)
            .addSnapshotListener { d, _ ->
                if (d == null || !d.exists()) {
                    info = null
                    return@addSnapshotListener
                }
                val suspended = d.getBoolean("suspended") == true
                val strikes = (d.getLong("strikes") ?: 0L).toInt()
                val endMs = if (d.contains("strikeAt")) {
                    (d.getTimestamp("strikeAt")?.toDate()?.time ?: System.currentTimeMillis()) + 86_400_000L
                } else 0L
                val timedOut = !suspended && strikes >= 2 && endMs > System.currentTimeMillis()
                info = if (suspended || timedOut) {
                    SuspendInfo(suspended, if (timedOut) endMs else null, d.getString("reason"))
                } else null
            }
        onDispose { reg.remove() }
    }

    val user = FirebaseAuth.getInstance().currentUser
    val isAdmin = user?.isEmailVerified == true && user.email?.trim()?.lowercase() == ADMIN_EMAIL
    val s = info
    if (s != null && !isAdmin) {
        SuspendedScreen(s)
    } else {
        content()
    }
}

@Composable
private fun SuspendedScreen(s: SuspendInfo) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Your account is suspended", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            val msg = if (!s.permanent && s.untilMs != null) {
                "Suspended until " + DateFormat.getDateTimeInstance().format(Date(s.untilMs)) +
                    ". One more strike is permanent."
            } else {
                s.reason?.takeIf { it.isNotBlank() } ?: "Your account has been suspended."
            }
            Text(msg, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Contact support: $ADMIN_EMAIL", textAlign = TextAlign.Center)
            Button(onClick = { FirebaseAuth.getInstance().signOut() }) { Text("Log out") }
        }
    }
}
