package com.example.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.firebase.auth.FirebaseAuth
import java.security.MessageDigest
import java.security.SecureRandom

/** App lock with the app's own PIN (not the phone's screen lock). */
object AppLock {
    var enabled by mutableStateOf(false)
        private set
    private var unlocked by mutableStateOf(false)
    private var leftAt = 0L
    var chatEnabled by mutableStateOf(false)
        private set
    private var chatUnlocked by mutableStateOf(false)

    private fun store(c: Context) = c.getSharedPreferences("app_lock", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val pin = hasPin(c)
        enabled = pin && store(c).getBoolean("on", false)
        chatEnabled = pin && store(c).getBoolean("chat", false)
    }

    fun hasPin(c: Context) = store(c).contains("hash")

    private fun hash(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var out = (salt + pin).toByteArray()
        repeat(5000) { out = md.digest(out) }
        return out.joinToString("") { "%02x".format(it) }
    }

    fun savePin(c: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        store(c).edit().putString("salt", salt).putString("hash", hash(pin, salt)).putInt("fails", 0).apply()
    }

    /** null = correct PIN, otherwise the message to show. 5 wrong tries = 30 seconds wait. */
    fun check(c: Context, pin: String): String? {
        val s = store(c)
        val wait = (s.getLong("until", 0L) - System.currentTimeMillis()) / 1000
        if (wait > 0) return L("Too many tries. Wait $wait s.", "Bahut galat try. $wait s ruko.")
        if (hash(pin, s.getString("salt", "").orEmpty()) == s.getString("hash", null)) {
            s.edit().putInt("fails", 0).apply()
            return null
        }
        val fails = s.getInt("fails", 0) + 1
        val e = s.edit().putInt("fails", if (fails >= 5) 0 else fails)
        if (fails >= 5) e.putLong("until", System.currentTimeMillis() + 30_000)
        e.apply()
        return L("Wrong PIN.", "Galat PIN.")
    }

    fun set(c: Context, chat: Boolean, on: Boolean) {
        if (chat) {
            chatEnabled = on
            chatUnlocked = true
        } else {
            enabled = on
            unlocked = true
        }
        store(c).edit().putBoolean(if (chat) "chat" else "on", on).apply()
    }

    /** Forgot PIN: remove the lock and sign out, so the account password is needed again. */
    fun forgot(c: Context) {
        FirebaseAuth.getInstance().signOut()
        store(c).edit().clear().commit()
        c.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
            c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
        Runtime.getRuntime().exit(0)
    }

    /** true = chats are locked right now (the lock screen has been drawn). */
    @Composable
    fun chatLocked(): Boolean {
        if (!chatEnabled || chatUnlocked) return false
        UnlockScreen(L("Chats are locked", "Chats lock hain")) { chatUnlocked = true }
        return true
    }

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
        if (enabled && !unlocked) {
            BackHandler { (context as? Activity)?.moveTaskToBack(true) }
            Surface(Modifier.fillMaxSize()) {
                UnlockScreen(L("Enter your Filtrom PIN", "Apna Filtrom PIN daalo")) {
                    unlocked = true
                    leftAt = 0
                }
            }
        }
    }
}

@Composable
private fun UnlockScreen(title: String, onOk: () -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PinPad(title) { pin ->
            val error = AppLock.check(context, pin)
            if (error == null) onOk()
            error
        }
        TextButton(onClick = { AppLock.forgot(context) }) {
            Text(L("Forgot PIN? Sign out", "PIN bhool gaye? Sign out karo"))
        }
    }
}

/** Own number pad, so no keyboard is needed. onDone returns an error text or null. */
@Composable
private fun PinPad(title: String, onDone: (String) -> String?) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Row(Modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(maxOf(4, pin.length)) { i ->
                Box(
                    Modifier.size(14.dp).clip(CircleShape).background(
                        if (i < pin.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            }
        }
        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("Del", "0", "OK")).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { key ->
                    FilledTonalButton(
                        modifier = Modifier.width(78.dp).height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        enabled = key != "OK" || pin.length >= 4,
                        onClick = {
                            when (key) {
                                "Del" -> pin = pin.dropLast(1)
                                "OK" -> {
                                    val entered = pin
                                    pin = ""
                                    error = onDone(entered).orEmpty()
                                }
                                else -> if (pin.length < 8) pin += key
                            }
                        }
                    ) { Text(key, style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }
}

/** Settings row. Turning on asks for a new PIN the first time; turning off asks for the PIN. */
@Composable
fun AppLockRow(chat: Boolean) {
    val context = LocalContext.current
    val checked = if (chat) AppLock.chatEnabled else AppLock.enabled
    var asking by remember { mutableStateOf<Boolean?>(null) }
    var first by remember { mutableStateOf("") }
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(if (chat) "Chat lock" else "App lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Switch(checked = checked, onCheckedChange = {
                first = ""
                if (it && !AppLock.hasPin(context)) asking = true
                else if (it) AppLock.set(context, chat, true)
                else asking = false
            })
        }
    }
    val turningOn = asking ?: return
    Dialog(onDismissRequest = { asking = null }) {
        Surface(shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val title = when {
                    !turningOn -> L("Enter PIN to turn off", "Band karne ke liye PIN daalo")
                    first.isEmpty() -> L("Set a new PIN (4 to 8 digits)", "Naya PIN set karo (4 se 8 ank)")
                    else -> L("Enter the same PIN again", "Wahi PIN dobara daalo")
                }
                PinPad(title) { pin ->
                    when {
                        !turningOn -> AppLock.check(context, pin).also {
                            if (it == null) {
                                AppLock.set(context, chat, false)
                                asking = null
                            }
                        }
                        first.isEmpty() -> {
                            first = pin
                            null
                        }
                        pin == first -> {
                            AppLock.savePin(context, pin)
                            AppLock.set(context, chat, true)
                            asking = null
                            null
                        }
                        else -> {
                            first = ""
                            L("PINs did not match.", "PIN match nahi hua.")
                        }
                    }
                }
                TextButton(onClick = { asking = null }) { Text("Cancel") }
            }
        }
    }
}
