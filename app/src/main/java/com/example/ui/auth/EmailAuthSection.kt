package com.example.ui.auth

import com.example.util.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Web jaisa email + password login / signup / forgot password (Google sign-in ke neeche). */
@Composable
fun EmailAuthSection(
    ageConfirmed: Boolean,
    onSignedIn: () -> Unit,
    onError: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var signUp by remember { mutableStateOf(false) }
    var wizard by remember { mutableStateOf(false) }
    if (wizard) SignupWizard(onClose = { wizard = false }, onSignedIn = onSignedIn)
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider()
        Text(
            if (signUp) "Create account with email" else "Or sign in with email",
            style = MaterialTheme.typography.labelLarge
        )
        if (signUp) {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text(tr("Username")) }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text(tr("Email")) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text(tr("Password")) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedButton(
            onClick = {
                if (!ageConfirmed) {
                    onError("Please confirm you are at least 10 years old to join Filtrom.")
                    return@OutlinedButton
                }
                val em = email.trim()
                if (em.isBlank() || password.isBlank()) {
                    onError("Enter email and password.")
                    return@OutlinedButton
                }
                if (signUp && name.trim().length < 2) {
                    onError("Choose a username (at least 2 characters).")
                    return@OutlinedButton
                }
                loading = true
                onError(null)
                info = null
                scope.launch {
                    try {
                        val auth = FirebaseAuth.getInstance()
                        if (signUp) {
                            val res = auth.createUserWithEmailAndPassword(em, password).await()
                            res.user?.updateProfile(userProfileChangeRequest { displayName = name.trim() })?.await()
                            res.user?.sendEmailVerification()?.await()
                        } else {
                            auth.signInWithEmailAndPassword(em, password).await()
                        }
                        onSignedIn()
                    } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
                        onError(friendlyAuthError(e))
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text(
                when {
                    loading -> "Please wait…"
                    signUp -> "Create account"
                    else -> "Sign in with email"
                }
            )
        }

        TextButton(onClick = { wizard = true; onError(null); info = null }, modifier = Modifier.fillMaxWidth()) {
            Text(if (signUp) "I already have an account" else "Create a new account")
        }

        if (!signUp) {
            TextButton(
                onClick = {
                    val em = email.trim()
                    if (em.isBlank()) {
                        onError("Enter your email above first.")
                        return@TextButton
                    }
                    onError(null)
                    scope.launch {
                        try {
                            FirebaseAuth.getInstance().sendPasswordResetEmail(em).await()
                            info = "Password reset email sent. Check your inbox (and spam)."
                        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
                            onError(friendlyAuthError(e))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(tr("Forgot password?")) }
        }

        info?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Firebase auth errors ko simple message me badalta hai (web wale codes jaise). */
fun friendlyAuthError(e: Exception): String = when {
    e is FirebaseNetworkException -> "No internet connection."
    e is FirebaseAuthException -> when (e.errorCode) {
        "ERROR_EMAIL_ALREADY_IN_USE" -> "This email is already registered. Try signing in."
        "ERROR_INVALID_EMAIL" -> "That email address looks invalid."
        "ERROR_WEAK_PASSWORD" -> "Password is too weak (use at least 6 characters)."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND" -> "Wrong email or password."
        "ERROR_TOO_MANY_REQUESTS" -> "Too many attempts. Try again in a few minutes."
        "ERROR_USER_DISABLED" -> "This account has been disabled."
        "ERROR_REQUIRES_RECENT_LOGIN" -> "Please enter your current password to confirm."
        else -> e.message ?: "Something went wrong."
    }
    else -> e.message ?: "Something went wrong."
}
