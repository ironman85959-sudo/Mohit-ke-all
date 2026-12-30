package com.example.ui.screens

import com.example.util.L
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.auth.friendlyAuthError
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Email verify (resend), password reset, password change, email change. */
@Composable
fun AccountSecurityCard(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val auth = remember { FirebaseAuth.getInstance() }
    var verified by remember { mutableStateOf(auth.currentUser?.isEmailVerified == true) }
    val email = auth.currentUser?.email.orEmpty()
    val hasPassword = auth.currentUser?.providerData?.any { it.providerId == EmailAuthProvider.PROVIDER_ID } == true

    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var newEmail by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }

    fun run(block: suspend () -> String) {
        scope.launch {
            msg = try { block() } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                friendlyAuthError(e) }
        }
    }

    suspend fun reauth() {
        val u = auth.currentUser ?: throw IllegalStateException("Please sign in again.")
        if (currentPw.isBlank()) throw IllegalStateException("Enter your current password.")
        u.reauthenticate(EmailAuthProvider.getCredential(u.email.orEmpty(), currentPw)).await()
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Account security", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                if (email.isBlank()) "No email on this account"
                else "$email  ·  " + if (verified) "verified" else "not verified",
                style = MaterialTheme.typography.bodySmall
            )

            if (email.isNotBlank() && !verified) {
                OutlinedButton(
                    onClick = {
                        run {
                            auth.currentUser?.sendEmailVerification()?.await()
                            "Verification email sent."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Resend verification email") }
                OutlinedButton(
                    onClick = {
                        run {
                            auth.currentUser?.reload()?.await()
                            verified = auth.currentUser?.isEmailVerified == true
                            if (verified) "Email verified." else "Not verified yet."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("I verified, refresh") }
            }

            if (email.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        run {
                            auth.sendPasswordResetEmail(email).await()
                            "Password reset email sent to $email."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Send password reset email") }
            }

            if (hasPassword) {
                HorizontalDivider()
                OutlinedTextField(
                    currentPw, { currentPw = it }, label = { Text("Current password") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    newPw, { newPw = it }, label = { Text("New password") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        run {
                            if (newPw.length < 6) throw IllegalStateException("Password must be at least 6 characters.")
                            reauth()
                            auth.currentUser?.updatePassword(newPw)?.await()
                            newPw = ""; currentPw = ""
                            "Password changed."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Change password") }

                OutlinedTextField(
                    newEmail, { newEmail = it }, label = { Text("New email") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        run {
                            val ne = newEmail.trim()
                            if (ne.isBlank()) throw IllegalStateException("Enter the new email.")
                            reauth()
                            auth.currentUser?.verifyBeforeUpdateEmail(ne)?.await()
                            newEmail = ""; currentPw = ""
                            "Verification link sent to $ne. Email changes after you open it."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Change email") }
            } else {
                Text(
                    L("Signed in with Google: your password and email are managed by your Google account. ", "Signed in with Google: password aur email Google account se manage hote hain. ") +
                        L("You can also set a password for this account with 'Send password reset email' above.", "Chaho to upar 'Send password reset email' se is account par password bhi set kar sakte ho."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
    }
}
