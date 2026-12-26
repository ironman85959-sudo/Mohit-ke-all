package com.example.util

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Chat ka wallpaper (is phone par save hota hai, sab chats ke liye). */
object ChatWallpaper {
    private val options: List<Triple<String, String, List<Color>>> = listOf(
        Triple("none", "Default", emptyList()),
        Triple("ocean", "🌊 Ocean", listOf(Color(0x551282A2), Color(0x55001F54))),
        Triple("sunset", "🌅 Sunset", listOf(Color(0x55FF512F), Color(0x55DD2476))),
        Triple("mint", "🌿 Mint", listOf(Color(0x5511998E), Color(0x5538EF7D))),
        Triple("galaxy", "🌌 Galaxy", listOf(Color(0x668E2DE2), Color(0x664A00E0))),
        Triple("candy", "🍬 Candy", listOf(Color(0x55FF5FA2), Color(0x55FFB86C)))
    )
    private var selected by mutableStateOf<String?>(null)

    private fun store(context: Context) = context.getSharedPreferences("chat_wallpaper", Context.MODE_PRIVATE)

    @Composable
    fun modifier(): Modifier {
        val context = LocalContext.current
        val id = selected ?: remember { store(context).getString("id", "none") ?: "none" }
        val colors = options.firstOrNull { it.first == id }?.third.orEmpty()
        return if (colors.isEmpty()) Modifier else Modifier.background(Brush.verticalGradient(colors))
    }

    @Composable
    fun Button() {
        val context = LocalContext.current
        var open by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { open = true }) { Text("🎨") }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (id, name, _) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            selected = id
                            store(context).edit().putString("id", id).apply()
                            open = false
                        }
                    )
                }
            }
        }
    }
}
