package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import com.example.ui.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily

internal object AppFontChoice {
    private var picked by mutableStateOf<String?>(null)
    private fun prefs(c: Context) = c.getSharedPreferences("app_font", Context.MODE_PRIVATE)
    fun id(c: Context): String = picked ?: prefs(c).getString("id", "") ?: ""
    fun current(c: Context): FontFamily? = id(c).takeIf { it.isNotEmpty() }?.let { appFont(it) }
    fun set(c: Context, id: String) {
        prefs(c).edit().putString("id", id).apply()
        picked = id
    }
}

@Composable
fun FontPickerButton() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(com.example.util.L("Change app font", "App font badlo")) }
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(com.example.util.L("Choose a font", "Font chuno")) },
        text = {
            LazyColumn {
                item { TextButton(onClick = { AppFontChoice.set(context, ""); open = false }) { Text(com.example.util.L("Theme default", "Theme wala (default)")) } }
                items(FONT_CHOICES.size) { i ->
                    val name = FONT_CHOICES[i].first
                    TextButton(onClick = { AppFontChoice.set(context, "f_" + name); open = false }) {
                        Text("$name  -  Filtrom", fontFamily = appFont("f_" + name))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } }
    )
}
