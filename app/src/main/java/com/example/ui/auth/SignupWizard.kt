package com.example.ui.auth

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import com.example.ui.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Calendar

private const val MIN_AGE = 10
private fun agePrefs(c: Context) = c.getSharedPreferences("age_gate", Context.MODE_PRIVATE)
private fun thisYear() = Calendar.getInstance().get(Calendar.YEAR)
private fun saveYear(uid: String, year: Int) {
    FirebaseFirestore.getInstance().collection("users").document(uid)
        .collection("private").document("prefs").set(mapOf("birthYear" to year), SetOptions.merge())
}

/** Instagram jaisa step-by-step signup: email, password, birthday, name, username, agree. */
@Composable
fun SignupWizard(onClose: () -> Unit, onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) }
    val values = remember { mutableStateListOf("", "", "", "", "") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val titles = listOf("What's your email?", "Create a password", "What year were you born?",
        "What's your name?", "Create a username", "Agree to Filtrom's terms")
    fun problem(): String {
        if (step == 5) return ""
        val v = values[step].trim()
        return when (step) {
            0 -> if (android.util.Patterns.EMAIL_ADDRESS.matcher(v).matches()) "" else "Enter a valid email."
            1 -> if (v.length >= 6) "" else "Use at least 6 characters."
            2 -> {
                val y = v.toIntOrNull()
                if (y == null || y !in 1900..thisYear()) "Enter your birth year."
                else if (thisYear() - y < MIN_AGE) "Sorry, you can't create an account right now." else ""
            }
            3 -> if (v.length >= 2) "" else "Enter your name."
            else -> if (v.matches(Regex("[a-z0-9._]{3,24}"))) "" else "3-24 characters: a-z, 0-9, dot or underscore."
        }
    }
    fun create() {
        busy = true
        val year = values[2].trim().toInt()
        agePrefs(context).edit().putInt("pending_year", year).apply()
        scope.launch {
            try {
                val res = FirebaseAuth.getInstance().createUserWithEmailAndPassword(values[0].trim(), values[1]).await()
                val user = res.user!!
                user.updateProfile(userProfileChangeRequest { displayName = values[4] }).await()
                agePrefs(context).edit().putInt("year_${user.uid}", year).apply()
                saveYear(user.uid, year)
                runCatching { user.sendEmailVerification().await() }
                onSignedIn()
                onClose()
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
                agePrefs(context).edit().remove("pending_year").apply()
                error = friendlyAuthError(e)
            } finally {
                busy = false
            }
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { if (step > 0) { step--; error = "" } else onClose() }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TextButton(onClick = { if (step > 0) { step--; error = "" } else onClose() }) { Text("Back") }
                Text(titles[step], style = MaterialTheme.typography.headlineSmall)
                if (step < 5) {
                    OutlinedTextField(
                        value = values[step],
                        onValueChange = { values[step] = if (step == 4) it.lowercase() else it; error = "" },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (step == 1) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = when (step) {
                            0 -> KeyboardType.Email
                            1 -> KeyboardType.Password
                            2 -> KeyboardType.Number
                            else -> KeyboardType.Text
                        })
                    )
                } else {
                    Text("By tapping I agree, you accept the Terms and Privacy Policy.")
                    TextButton(onClick = { links.openUri("https://filtrom-dd311.web.app/terms.html") }) { Text("Terms") }
                    TextButton(onClick = { links.openUri("https://filtrom-dd311.web.app/privacy.html") }) { Text("Privacy Policy") }
                }
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    error = problem()
                    if (error.isEmpty()) { if (step < 5) step++ else create() }
                }) { Text(if (busy) "Please wait..." else if (step < 5) "Next" else "I agree") }
            }
        }
    }
}

/** Profile par "minor" nishaan lagata hai; naye account me profile banne tak ruk kar dobara koshish. */
private suspend fun syncMinor(context: Context, uid: String) {
    val user = FirebaseFirestore.getInstance().collection("users").document(uid)
    repeat(20) {
        val done = runCatching {
            val local = agePrefs(context).getInt("year_$uid", 0)
            val year = if (local != 0) local else user.collection("private").document("prefs").get().await().getLong("birthYear")?.toInt()
            if (year != null) user.update("minor", thisYear() - year < 18).await()
            year != null
        }.getOrDefault(false)
        if (done) return
        kotlinx.coroutines.delay(5000)
    }
}

/** Google se aaye ya purane account jinka birth year nahi hai, unse ek baar poochta hai. */
@Composable
fun BirthdayGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val auth = FirebaseAuth.getInstance()
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    var ask by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    LaunchedEffect(uid) {
        ask = false
        val id = uid ?: return@LaunchedEffect
        val prefs = agePrefs(context)
        launch { syncMinor(context, id) }
        if (prefs.getBoolean("birth_$id", false)) return@LaunchedEffect
        val pending = prefs.getInt("pending_year", 0)
        val known = pending != 0 || runCatching {
            FirebaseFirestore.getInstance().collection("users").document(id)
                .collection("private").document("prefs").get().await().getLong("birthYear") != null
        }.getOrDefault(true)
        if (known) {
            if (pending != 0) prefs.edit().remove("pending_year").putBoolean("birth_$id", true).apply()
        } else ask = true
    }
    content()
    if (!ask) return
    val year = text.toIntOrNull()
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("What year were you born?", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(value = text, onValueChange = { text = it.filter(Char::isDigit).take(4) },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Button(enabled = year != null && year in 1900..thisYear(), onClick = {
                    val id = uid ?: return@Button
                    if (thisYear() - year!! >= MIN_AGE) {
                        agePrefs(context).edit().putInt("year_$id", year).apply()
                        saveYear(id, year)
                        FirebaseFirestore.getInstance().collection("users").document(id).update("minor", thisYear() - year < 18)
                        agePrefs(context).edit().putBoolean("birth_$id", true).apply()
                    } else {
                        auth.signOut()
                    }
                    ask = false
                }) { Text("Next") }
            }
        }
    }
}
