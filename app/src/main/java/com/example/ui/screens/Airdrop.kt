package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.UserProfile
import com.example.util.WALLPAPERS
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

private class Drop(val id: String, val coins: Long, val diamonds: Long, val items: List<String>, val ditems: List<String>)

private fun strings(value: Any?) = (value as? List<*>)?.filterIsInstance<String>().orEmpty()

private fun DocumentSnapshot.toDrop() = Drop(
    id, getLong("coins") ?: 0, getLong("diamonds") ?: 0, strings(get("items")), strings(get("ditems"))
)

private fun summary(d: Drop) = listOfNotNull(
    d.coins.takeIf { it > 0 }?.let { "$it coins" },
    d.diamonds.takeIf { it > 0 }?.let { "$it diamonds" },
    (d.items.size + d.ditems.size).takeIf { it > 0 }?.let { "$it item(s): " + (d.items + d.ditems).joinToString() }
).joinToString("  +  ")

/** Inaam wallet me jodo aur drop ko claimed karo (ek hi transaction me). */
private fun claim(drop: Drop, done: (String) -> Unit) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val db = FirebaseFirestore.getInstance()
    val ref = db.collection("airdrops").document(drop.id)
    val wallet = db.collection("wallets").document(uid)
    val dwallet = db.collection("dwallets").document(uid)
    db.runTransaction { tx ->
        check(tx.get(ref).getBoolean("claimed") == false) { "Ye airdrop khul chuka hai." }
        val w = tx.get(wallet)
        val d = tx.get(dwallet)
        if (drop.coins > 0 || drop.items.isNotEmpty()) {
            val data = mapOf(
                "coins" to (w.getLong("coins") ?: 0) + drop.coins,
                "owned" to strings(w.get("owned")) + drop.items,
                "lastDrop" to drop.id,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (w.exists()) tx.update(wallet, data) else tx.set(wallet, data)
        }
        if (drop.diamonds > 0 || drop.ditems.isNotEmpty()) {
            val data = mapOf(
                "diamonds" to (d.getLong("diamonds") ?: 0) + drop.diamonds,
                "owned" to strings(d.get("owned")) + drop.ditems,
                "lastDrop" to drop.id
            )
            if (d.exists()) tx.update(dwallet, data) else tx.set(dwallet, data)
        }
        tx.update(ref, "claimed", true)
    }.addOnSuccessListener { done("Mil gaya: " + summary(drop)) }
        .addOnFailureListener { done(it.message ?: "Airdrop nahi khula.") }
}

/** Title ke paas hilta hua laal chamakta box. */
@Composable
fun AirdropBox() {
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val context = LocalContext.current.applicationContext
    var drops by remember { mutableStateOf(emptyList<Drop>()) }
    var open by remember { mutableStateOf(false) }
    DisposableEffect(uid) {
        val l = FirebaseFirestore.getInstance().collection("airdrops").whereEqualTo("to", uid)
            .addSnapshotListener { s, _ ->
                drops = s?.documents.orEmpty().filter { it.getBoolean("claimed") == false }.map { it.toDrop() }
            }
        onDispose { l.remove() }
    }
    val t = rememberInfiniteTransition(label = "drop")
    val tilt by t.animateFloat(-12f, 12f, infiniteRepeatable(tween(260), RepeatMode.Reverse), label = "tilt")
    val glow by t.animateFloat(0.25f, 0.8f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "glow")

    Box(Modifier.padding(start = 8.dp).size(40.dp).clickable { open = true }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = tilt }) {
            val u = size.width / 40f
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFF2D2D).copy(alpha = glow), Color.Transparent)))
            val red = Brush.verticalGradient(listOf(Color(0xFFFF6B6B), Color(0xFFB00020)))
            drawRoundRect(red, Offset(9 * u, 18 * u), Size(22 * u, 15 * u), CornerRadius(3 * u))
            drawRoundRect(red, Offset(7 * u, 12 * u), Size(26 * u, 7 * u), CornerRadius(2 * u))
            val gold = Color(0xFFFFD54F)
            drawRect(gold, Offset(18 * u, 12 * u), Size(4 * u, 21 * u))
            drawCircle(gold, 3.2f * u, Offset(16.5f * u, 10 * u))
            drawCircle(gold, 3.2f * u, Offset(23.5f * u, 10 * u))
            drawCircle(Color.White.copy(alpha = glow), 1.6f * u, Offset(12 * u, 15 * u))
        }
        if (drops.isNotEmpty()) Badge(Modifier.align(Alignment.TopEnd)) { Text("${drops.size}") }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Airdrop") },
        text = {
            if (drops.isEmpty()) Text("Abhi koi airdrop nahi hai.")
            else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(drops.size) { i ->
                    val drop = drops[i]
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(summary(drop), Modifier.weight(1f))
                        Button(onClick = { claim(drop) { Toast.makeText(context, it, Toast.LENGTH_LONG).show() } }) { Text("Kholo") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } }
    )
}

/** Admin: kisi ek user ko, ya random N logon ko airdrop. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAirdrop(users: List<UserProfile>, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val db = remember { FirebaseFirestore.getInstance() }
    var search by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<UserProfile?>(null) }
    var people by remember { mutableStateOf("10") }
    var coins by remember { mutableStateOf("") }
    var diamonds by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var oneRandom by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var banners by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    LaunchedEffect(Unit) {
        db.collection("store").get().addOnSuccessListener { s ->
            banners = s.documents.filter { it.getString("type") == "banner" && it.getBoolean("active") != false }
                .map { it.id to "Banner: " + (it.getString("name") ?: it.id) }
        }
    }
    val dItems = remember {
        THEMES.filter { it.price > 0 }.map { it.id to "Theme: " + it.name } +
            WALLPAPERS.map { it.id to "Wallpaper: " + it.name } +
            FONT_CHOICES.map { "font_" + it.first to "Font: " + it.first }
    }
    val eligible = users.filter { !it.suspended }
    val count = if (target != null) 1 else (people.toIntOrNull() ?: 0).coerceIn(0, eligible.size)
    val c = (coins.toLongOrNull() ?: 0).coerceIn(0, 100_000)
    val d = (diamonds.toLongOrNull() ?: 0).coerceIn(0, 100_000)

    fun send() {
        sending = true
        val receivers = target?.let { listOf(it) } ?: eligible.shuffled().take(count)
        val bannerIds = banners.map { it.first }.toSet()
        val batches = receivers.chunked(400).map { group ->
            val batch = db.batch()
            group.forEach { user ->
                val give = if (oneRandom && chosen.isNotEmpty()) listOf(chosen.random()) else chosen.toList()
                batch.set(
                    db.collection("airdrops").document(),
                    mapOf(
                        "to" to user.userId, "coins" to c, "diamonds" to d,
                        "items" to give.filter { it in bannerIds }, "ditems" to give.filter { it !in bannerIds },
                        "claimed" to false, "at" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit()
        }
        com.google.android.gms.tasks.Tasks.whenAll(batches)
            .addOnSuccessListener { Toast.makeText(context, "${receivers.size} logon ko airdrop gaya", Toast.LENGTH_LONG).show() }
            .addOnFailureListener { Toast.makeText(context, it.message ?: "Fail", Toast.LENGTH_LONG).show() }
            .addOnCompleteListener { sending = false }
    }

    Column(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                OutlinedTextField(search, { search = it; target = null }, label = { Text("Ek user (naam), khali = random") }, modifier = Modifier.fillMaxWidth())
                target?.let { Text("Sirf: " + it.name) } ?: run {
                    if (search.length >= 2) eligible.filter { it.name.contains(search, true) || it.userId == search }.take(5).forEach { u ->
                        TextButton(onClick = { target = u; search = u.name }) { Text(u.name + " (" + u.userId.take(6) + ")") }
                    }
                }
            }
            if (search.isBlank()) item { OutlinedTextField(people, { people = it.filter(Char::isDigit).take(5) }, label = { Text("Kitne random log (max ${eligible.size})") }) }
            item {
                OutlinedTextField(coins, { coins = it.filter(Char::isDigit).take(6) }, label = { Text("Coins har bande ko") })
                OutlinedTextField(diamonds, { diamonds = it.filter(Char::isDigit).take(6) }, label = { Text("Diamonds har bande ko") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(oneRandom, { oneRandom = it })
                    Text("Chune items me se har bande ko 1 random")
                }
                Text("Items: ${chosen.size} chune")
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (banners + dItems).forEach { (id, label) ->
                        FilterChip(
                            selected = id in chosen,
                            onClick = { chosen = if (id in chosen) chosen - id else if (chosen.size < 10) chosen + id else chosen },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
        val ready = !sending && count > 0 && (search.isBlank() || target != null) && (c > 0 || d > 0 || chosen.isNotEmpty())
        Button(onClick = { confirm = true }, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text("Airdrop giraao") }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Pakka bhejna hai?") },
        text = { Text("$count log, har ek ko $c coins, $d diamonds, ${chosen.size} item chune. Wapas nahi hoga.") },
        confirmButton = { TextButton(onClick = { confirm = false; send() }) { Text("Haan") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Nahi") } }
    )
}
