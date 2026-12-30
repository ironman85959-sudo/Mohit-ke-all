package com.example.util

import androidx.compose.material.icons.filled.Palette
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Price badlo to database rules ke prices() me bhi badlo. */
internal class Wallpaper(val id: String, val name: String, val top: Long, val bottom: Long, val pattern: Int, val price: Long)

internal val WALLPAPERS = listOf(
    Wallpaper("wp_ocean", "Ocean", 0xFF001F54, 0xFF1282A2, 1, 15),
    Wallpaper("wp_sunset", "Sunset", 0xFFFF512F, 0xFFDD2476, 0, 15),
    Wallpaper("wp_mint", "Mint", 0xFF11998E, 0xFF38EF7D, 0, 15),
    Wallpaper("wp_galaxy", "Galaxy", 0xFF1B0B3B, 0xFF4A00E0, 3, 40),
    Wallpaper("wp_candy", "Candy", 0xFFFF5FA2, 0xFFFFB86C, 1, 20),
    Wallpaper("wp_lavender", "Lavender", 0xFF5B4B8A, 0xFFB39DDB, 1, 20),
    Wallpaper("wp_forest", "Forest", 0xFF0B3D20, 0xFF3E8E41, 2, 20),
    Wallpaper("wp_sky", "Sky", 0xFF2980B9, 0xFF6DD5FA, 1, 15),
    Wallpaper("wp_rose", "Rose", 0xFF8A0F45, 0xFFF78CA0, 0, 25),
    Wallpaper("wp_peach", "Peach", 0xFFED8F6B, 0xFFFFD3A5, 1, 20),
    Wallpaper("wp_midnight", "Midnight", 0xFF0F0C29, 0xFF302B63, 3, 40),
    Wallpaper("wp_aurora", "Aurora", 0xFF0F2027, 0xFF2BC0A4, 2, 50),
    Wallpaper("wp_lava", "Lava", 0xFF200000, 0xFFC0392B, 2, 40),
    Wallpaper("wp_gold", "Gold", 0xFF3A2A00, 0xFFD4AF37, 3, 80),
    Wallpaper("wp_emerald", "Emerald", 0xFF004D40, 0xFF00BFA5, 2, 40),
    Wallpaper("wp_ruby", "Ruby", 0xFF41000F, 0xFFB0003A, 0, 30),
    Wallpaper("wp_sapphire", "Sapphire", 0xFF0A1F44, 0xFF2F6FED, 1, 30),
    Wallpaper("wp_coffee", "Coffee", 0xFF24170F, 0xFF8C5A2B, 0, 25),
    Wallpaper("wp_neon", "Neon", 0xFF0F0033, 0xFFFF007A, 2, 60),
    Wallpaper("wp_cyber", "Cyber", 0xFF001A1F, 0xFF00F0FF, 2, 60),
    Wallpaper("wp_sakura", "Sakura", 0xFF834D9B, 0xFFF4A7C5, 1, 35),
    Wallpaper("wp_desert", "Desert", 0xFF8A5A2B, 0xFFE8C07D, 2, 25),
    Wallpaper("wp_storm", "Storm", 0xFF232526, 0xFF5D6D7E, 2, 25),
    Wallpaper("wp_space", "Space", 0xFF000000, 0xFF1A2A5A, 3, 50),
    Wallpaper("wp_berry", "Berry", 0xFF3A0C63, 0xFFC33764, 1, 35),
    Wallpaper("wp_lime", "Lime", 0xFF3A6B00, 0xFFC6FF00, 0, 25),
    Wallpaper("wp_coral", "Coral", 0xFF8E2A1E, 0xFFFF7E5F, 1, 30),
    Wallpaper("wp_ice", "Ice", 0xFF4CA1AF, 0xFFC4E0E5, 3, 35),
    Wallpaper("wp_wine", "Wine", 0xFF2C001E, 0xFF772953, 0, 30),
    Wallpaper("wp_royal", "Royal", 0xFF1A0736, 0xFF6A3093, 3, 80)
)

/** Pattern: 0 lehrein, 1 bubbles, 2 lines, 3 taare. */
private fun Modifier.paint(w: Wallpaper, alpha: Float): Modifier =
    clipToBounds()
        .background(Brush.verticalGradient(listOf(Color(w.top).copy(alpha = alpha), Color(w.bottom).copy(alpha = alpha))))
        .drawBehind {
            val ink = Color.White.copy(alpha = 0.10f)
            val step = 56.dp.toPx()
            val columns = (size.width / step).toInt() + 2
            val lines = (size.height / step).toInt() + 2
            for (row in 0 until lines) for (col in 0 until columns) {
                val x = col * step + if (row % 2 == 0) 0f else step / 2
                val y = row * step
                when (w.pattern) {
                    0 -> drawArc(ink, 0f, 180f, false, Offset(x, y), androidx.compose.ui.geometry.Size(step / 2, step / 3),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    1 -> drawCircle(ink, (6 + (row * 7 + col * 3) % 12).dp.toPx(), Offset(x, y))
                    2 -> drawLine(ink, Offset(x, y), Offset(x + step / 2, y + step / 2), 2.dp.toPx())
                    else -> {
                        val r = (3 + (row + col * 5) % 5).dp.toPx()
                        drawLine(ink, Offset(x - r, y), Offset(x + r, y), 2.dp.toPx())
                        drawLine(ink, Offset(x, y - r), Offset(x, y + r), 2.dp.toPx())
                    }
                }
            }
        }

/** Chat wallpaper: diamonds se khareedo; chuna hua is phone par save hota hai. */
object ChatWallpaper {
    private var selected by mutableStateOf<String?>(null)

    private fun store(context: Context) = context.getSharedPreferences("chat_wallpaper", Context.MODE_PRIVATE)

    private fun key() = "id_" + FirebaseAuth.getInstance().currentUser?.uid.orEmpty()

    @Composable
    private fun current(): String {
        val context = LocalContext.current
        return selected ?: remember { store(context).getString(key(), "") ?: "" }
    }

    @Composable
    fun modifier(): Modifier {
        val id = current()
        val w = WALLPAPERS.firstOrNull { it.id == id } ?: return Modifier
        return Modifier.paint(w, 0.55f)
    }

    @Composable
    fun Button() {
        var open by remember { mutableStateOf(false) }
        IconButton(onClick = { open = true }) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Palette, contentDescription = "Wallpaper") }
        if (open) {
            AlertDialog(
                onDismissRequest = { open = false },
                title = { Text("Chat wallpaper") },
                text = { Grid(Modifier.fillMaxWidth().height(420.dp)) },
                confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Close")) } }
            )
        }
    }

    /** Shop aur chat dono me yahi grid. */
    @Composable
    fun Grid(modifier: Modifier = Modifier) {
        val context = LocalContext.current.applicationContext
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val scope = rememberCoroutineScope()
        val wallet = remember(uid) { FirebaseFirestore.getInstance().collection("dwallets").document(uid) }
        var diamonds by remember { mutableStateOf(0L) }
        var owned by remember { mutableStateOf(emptyList<String>()) }
        var confirm by remember { mutableStateOf<Wallpaper?>(null) }
        var buying by remember { mutableStateOf(false) }
        DisposableEffect(uid) {
            val listener = wallet.addSnapshotListener { doc, _ ->
                if (doc != null) {
                    diamonds = doc.getLong("diamonds") ?: 0
                    owned = (doc.get("owned") as? List<*>)?.filterIsInstance<String>().orEmpty()
                }
            }
            onDispose { listener.remove() }
        }
        fun use(id: String) {
            selected = id
            store(context).edit().putString(key(), id).apply()
        }
        val active = current()

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Box(
                    Modifier.height(120.dp).clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant).clickable { use("") },
                    contentAlignment = Alignment.Center
                ) { Text(if (active.isEmpty()) "Default (on)" else "Default") }
            }
            items(WALLPAPERS, key = { it.id }) { w ->
                Box(
                    Modifier.height(120.dp).clip(RoundedCornerShape(14.dp)).paint(w, 1f)
                        .border(if (active == w.id) 3.dp else 0.dp, if (active == w.id) Color.White else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable { if (w.id in owned) use(w.id) else confirm = w }
                ) {
                    Text(
                        w.name + "\n" + when {
                            active == w.id -> "Applied"
                            w.id in owned -> "Owned"
                            else -> "${w.price} diamonds"
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.45f)).padding(6.dp)
                    )
                }
            }
        }

        confirm?.let { w ->
            AlertDialog(
                onDismissRequest = { confirm = null },
                title = { Text(w.name) },
                text = { Text("${w.price} diamonds  ·  Balance: $diamonds diamonds") },
                confirmButton = {
                    TextButton(
                        enabled = !buying && diamonds >= w.price,
                        onClick = {
                            buying = true
                            scope.launch {
                                runCatching {
                                    FirebaseFirestore.getInstance().runTransaction { tx ->
                                        val doc = tx.get(wallet)
                                        val have = (doc.get("owned") as? List<*>)?.filterIsInstance<String>().orEmpty()
                                        val balance = doc.getLong("diamonds") ?: 0
                                        if (w.id !in have) {
                                            check(balance >= w.price) { L("Not enough diamonds.", "Diamonds kam hain.") }
                                            tx.update(wallet, mapOf("diamonds" to balance - w.price, "owned" to have + w.id))
                                        }
                                    }.await()
                                }.onSuccess { use(w.id) }
                                    .onFailure { Toast.makeText(context, it.message ?: com.example.util.L("Purchase failed.", "Purchase fail hui."), Toast.LENGTH_LONG).show() }
                                buying = false
                                confirm = null
                            }
                        }
                    ) { Text(if (diamonds >= w.price) "Buy" else L("Not enough diamonds", "Diamonds kam hain")) }
                },
                dismissButton = { TextButton(onClick = { confirm = null }) { Text(tr("Cancel")) } }
            )
        }
    }
}
