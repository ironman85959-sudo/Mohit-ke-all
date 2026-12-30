package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.example.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File

/** Crash ki wajah phone me likh leta hai, agli baar app kholne par dikhata hai. */
object CrashCatcher {
    private fun file(c: Context) = File(c.filesDir, "last_crash.txt")

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, previous))
    }

    private class Handler(val app: Context, val next: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching {
                file(app).writeText(
                    "Android ${Build.VERSION.SDK_INT}, ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                        e.stackTraceToString().take(6000)
                )
            }
            next?.uncaughtException(t, e) // Crashlytics ko bhi milta rahe
        }
    }

    fun last(context: Context): String? = runCatching { file(context).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(context: Context) {
        file(context).delete()
    }

    @Composable
    fun Report(text: String, onClose: () -> Unit) {
        val context = LocalContext.current
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(com.example.util.L("The app closed unexpectedly last time", "App pichli baar band ho gayi thi"), style = MaterialTheme.typography.titleLarge)
                Button(onClick = {
                    val board = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    board.setPrimaryClip(ClipData.newPlainText("crash", text))
                }, modifier = Modifier.fillMaxWidth()) { Text(com.example.util.L("Copy error", "Error copy karo")) }
                TextButton(onClick = onClose) { Text(com.example.util.L("Open app", "App kholo")) }
                Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()))
            }
        }
    }
}
