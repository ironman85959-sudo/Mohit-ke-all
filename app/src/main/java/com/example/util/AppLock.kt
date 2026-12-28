package com.example.util

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/** App lock: phone ka hi PIN / pattern / fingerprint use hota hai. */
object AppLock {
    var enabled by mutableStateOf(false)
        private set
    private var unlocked by mutableStateOf(false)
    private var leftAt = 0L
    var chatEnabled by mutableStateOf(false)
        private set
    private var chatUnlocked by mutableStateOf(false)

    fun setChat(c: Context, on: Boolean): Boolean {
        if (on && !keyguard(c).isDeviceSecure) return false
        chatEnabled = on
        chatUnlocked = true
        store(c).edit().putBoolean("chat", on).apply()
        return true
    }

    /** true = chats abhi band hain (lock screen dikha di gayi). */
    @Suppress("DEPRECATION")
    @Composable
    fun chatLocked(): Boolean {
        val context = LocalContext.current
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) chatUnlocked = true
        }
        if (!chatEnabled || chatUnlocked || !keyguard(context).isDeviceSecure) return false
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("🔒 Chats locked", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = {
                keyguard(context).createConfirmDeviceCredentialIntent("Chats", null)?.let { launcher.launch(it) }
            }) { Text("Unlock") }
        }
        return true
    }

    private fun store(c: Context) = c.getSharedPreferences("app_lock", Context.MODE_PRIVATE)
    private fun keyguard(c: Context) = c.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    fun load(c: Context) {
        enabled = store(c).getBoolean("on", false)
        chatEnabled = store(c).getBoolean("chat", false)
    }

    /** false = phone me screen lock hi nahi hai. */
    fun set(c: Context, on: Boolean): Boolean {
        if (on && !keyguard(c).isDeviceSecure) return false
        enabled = on
        unlocked = true
        store(c).edit().putBoolean("on", on).apply()
        return true
    }

    @Suppress("DEPRECATION")
    @Composable
    fun Gate(content: @Composable () -> Unit) {
        content()
        val context = LocalContext.current
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) leftAt = SystemClock.elapsedRealtime()
                if (event == Lifecycle.Event.ON_START && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 60_000) {
                    unlocked = false
                    chatUnlocked = false
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer) }
        }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == Activity.RESULT_OK) {
                unlocked = true
                leftAt = 0
            }
        }
        // Screen lock hata diya ho to user bahar band na rahe
        if (enabled && !unlocked && keyguard(context).isDeviceSecure) {
            BackHandler { (context as? Activity)?.moveTaskToBack(true) }
            Surface(Modifier.fillMaxSize()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🔒 Filtrom", style = MaterialTheme.typography.headlineMedium)
                    Button(onClick = {
                        keyguard(context).createConfirmDeviceCredentialIntent("Filtrom", null)?.let { launcher.launch(it) }
                    }) { Text("Unlock") }
                }
            }
        }
    }
}
