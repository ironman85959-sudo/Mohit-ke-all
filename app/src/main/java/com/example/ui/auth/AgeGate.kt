package com.example.ui.auth

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Calendar

private const val MIN_AGE = 10

/** Ek baar birth year aur Terms poochta hai. */
@Composable
fun AgeGate(content: @Composable () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("age_gate", Context.MODE_PRIVATE)
    var passed by remember { mutableStateOf(prefs.getBoolean("passed", false)) }
    if (passed) {
        content()
        return
    }
    var year by remember { mutableStateOf("") }
    var blocked by remember { mutableStateOf(prefs.getBoolean("blocked", false)) }
    val links = LocalUriHandler.current
    val now = Calendar.getInstance().get(Calendar.YEAR)
    val y = year.toIntOrNull()
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (blocked) {
                Text("Sorry, you cannot use Filtrom right now.")
            } else {
                Text("What year were you born?")
                Text("Under 18? Ask a parent before using Filtrom.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it.filter(Char::isDigit).take(4) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                TextButton(onClick = { links.openUri("https://filtrom-dd311.web.app/terms.html") }) { Text("Read Terms") }
                TextButton(onClick = { links.openUri("https://filtrom-dd311.web.app/privacy.html") }) { Text("Privacy Policy") }
                Button(
                    enabled = y != null && y in 1900..now,
                    onClick = {
                        if (now - y!! >= MIN_AGE) {
                            prefs.edit().putBoolean("passed", true).apply()
                            passed = true
                        } else {
                            prefs.edit().putBoolean("blocked", true).apply()
                            blocked = true
                        }
                    }
                ) { Text("I agree to the Terms, continue") }
            }
        }
    }
}
