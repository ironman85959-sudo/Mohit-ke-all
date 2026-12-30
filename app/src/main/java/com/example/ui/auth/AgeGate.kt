package com.example.ui.auth

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import com.example.ui.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

/** Ek baar Terms aur Privacy Policy par sehmati leta hai. */
@Composable
fun AgeGate(content: @Composable () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("age_gate", Context.MODE_PRIVATE)
    var passed by remember { mutableStateOf(prefs.getBoolean("passed", false)) }
    if (passed) {
        content()
        return
    }
    var agreed by remember { mutableStateOf(false) }
    val links = LocalUriHandler.current
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TextButton(onClick = { links.openUri("https://filtrom-dd311.web.app/terms.html") }) { Text("Read Terms") }
            TextButton(onClick = { links.openUri("https://filtrom-dd311.web.app/privacy.html") }) { Text("Privacy Policy") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = agreed, onCheckedChange = { agreed = it })
                Text("I have read and agree to the Terms and Privacy Policy", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Button(
                enabled = agreed,
                onClick = {
                    prefs.edit().putBoolean("passed", true).apply()
                    passed = true
                }
            ) { Text("Continue") }
        }
    }
}
