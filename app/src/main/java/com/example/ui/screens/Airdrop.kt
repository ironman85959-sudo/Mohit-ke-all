package com.example.ui.screens

import kotlinx.coroutines.delay
import com.example.util.LowRam
import com.example.util.L
import com.example.R
import coil.compose.AsyncImage
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import android.net.Uri
import android.content.Intent
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import com.example.ui.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.UserProfile
import com.example.util.WALLPAPERS
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

private class Drop(
    val id: String, val to: String, val coins: Long, val diamonds: Long,
    val items: List<String>, val ditems: List<String>,
    val price: Long, val paid: Boolean, val utr: String, val expiresAt: Long, val claimed: Boolean
) {
    fun expired(now: Long) = expiresAt > 0 && now >= expiresAt
}

private fun strings(value: Any?) = (value as? List<*>)?.filterIsInstance<String>().orEmpty()

private fun DocumentSnapshot.toDrop() = Drop(
    id, getString("to").orEmpty(), getLong("coins") ?: 0, getLong("diamonds") ?: 0,
    strings(get("items")), strings(get("ditems")),
    getLong("price") ?: 0, getBoolean("paid") == true, getString("utr").orEmpty(),
    getLong("expiresAt") ?: 0, getBoolean("claimed") == true
)

/** Readable names; banner names come from the store list. */
private fun contents(d: Drop, banners: Map<String, Pair<String, String>>) = buildList {
    if (d.coins > 0) add("${d.coins} coins")
    if (d.diamonds > 0) add("${d.diamonds} diamonds")
    (d.items + d.ditems).forEach { id ->
        add(
            banners[id]?.let { "Banner: " + it.first }
                ?: THEMES.firstOrNull { it.id == id }?.let { "Theme: " + it.name }
                ?: WALLPAPERS.firstOrNull { it.id == id }?.let { "Wallpaper: " + it.name }
                ?: if (id.startsWith("font_")) "Font: " + id.removePrefix("font_") else "Item"
        )
    }
}

private fun timeLeft(expiresAt: Long, now: Long): String {
    if (expiresAt == 0L) return L("No time limit", "Koi time limit nahi")
    val min = ((expiresAt - now) / 60_000).coerceAtLeast(0)
    val t = when {
        min >= 1440 -> "${min / 1440}d ${min % 1440 / 60}h"
        min >= 60 -> "${min / 60}h ${min % 60}m"
        else -> "${min}m"
    }
    return L("Ends in $t", "$t me khatam")
}

/** id -> (name, image) of every store banner. */
@Composable
private fun rememberBanners(): Map<String, Pair<String, String>> {
    var banners by remember { mutableStateOf(emptyMap<String, Pair<String, String>>()) }
    LaunchedEffect(Unit) {
        FirebaseFirestore.getInstance().collection("store").get().addOnSuccessListener { s ->
            banners = s.documents.filter { it.getString("type") == "banner" }
                .associate { it.id to ((it.getString("name") ?: it.id) to it.getString("imageUrl").orEmpty()) }
        }
    }
    return banners
}

/** Add the reward to the wallet and mark the drop claimed, in one transaction. */
private fun claim(drop: Drop, done: (String) -> Unit) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val db = FirebaseFirestore.getInstance()
    val ref = db.collection("airdrops").document(drop.id)
    val wallet = db.collection("wallets").document(uid)
    val dwallet = db.collection("dwallets").document(uid)
    db.runTransaction { tx ->
        val fresh = tx.get(ref).toDrop()
        check(!fresh.claimed) { L("This airdrop is already opened.", "Ye airdrop khul chuka hai.") }
        check(!fresh.expired(System.currentTimeMillis())) { L("This airdrop has expired.", "Ye airdrop expire ho gaya.") }
        check(fresh.price == 0L || fresh.paid) { L("Payment is not approved yet.", "Payment abhi approve nahi hua.") }
        val w = tx.get(wallet)
        val d = tx.get(dwallet)
        if (fresh.coins > 0 || fresh.items.isNotEmpty()) {
            val data = mapOf(
                "coins" to (w.getLong("coins") ?: 0) + fresh.coins,
                "owned" to strings(w.get("owned")) + fresh.items,
                "lastDrop" to fresh.id,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (w.exists()) tx.update(wallet, data) else tx.set(wallet, data)
        }
        if (fresh.diamonds > 0 || fresh.ditems.isNotEmpty()) {
            val data = mapOf(
                "diamonds" to (d.getLong("diamonds") ?: 0) + fresh.diamonds,
                "owned" to strings(d.get("owned")) + fresh.ditems,
                "lastDrop" to fresh.id
            )
            if (d.exists()) tx.update(dwallet, data) else tx.set(dwallet, data)
        }
        tx.update(ref, "claimed", true)
    }.addOnSuccessListener { done(L("Added to your account.", "Aapke account me aa gaya.")) }
        .addOnFailureListener { done(it.message ?: L("Could not open the airdrop.", "Airdrop nahi khula.")) }
}

/** Parachute box near the title. Only shown to the account that has a drop waiting. */
@Composable
fun AirdropBox() {
    if (com.example.util.AppControl.blocked("noairdrop")) return
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val context = LocalContext.current.applicationContext
    var all by remember(uid) { mutableStateOf(emptyList<Drop>()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var open by remember { mutableStateOf(false) }
    DisposableEffect(uid) {
        val l = FirebaseFirestore.getInstance().collection("airdrops").whereEqualTo("to", uid)
            .addSnapshotListener { s, _ ->
                now = System.currentTimeMillis()
                all = s?.documents.orEmpty().map { it.toDrop() }.filter { !it.claimed }
            }
        onDispose { l.remove() }
    }
    val drops = all.filter { !it.expired(now) || (it.utr.isNotBlank() && !it.paid) }
    if (all.isEmpty()) return
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    if (drops.isEmpty()) return

    // A new drop introduces itself once
    val prefs = remember { context.getSharedPreferences("airdrop", Context.MODE_PRIVATE) }
    var introSeen by remember { mutableStateOf(prefs.getStringSet("seen", emptySet()).orEmpty()) }
    val fresh = drops.filter { it.id !in introSeen }
    fun markSeen() {
        introSeen = introSeen + drops.map { it.id }
        prefs.edit().putStringSet("seen", introSeen).apply()
    }

    val low = remember { LowRam.isLow(context) }
    var tilt: State<Float> = remember { mutableStateOf(0f) }
    if (!low) {
        tilt = rememberInfiniteTransition(label = "drop")
            .animateFloat(-10f, 10f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "tilt")
    }
    Box(Modifier.padding(start = 8.dp).size(42.dp).clickable { open = true; markSeen() }, contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_airdrop), contentDescription = "Airdrop", modifier = Modifier.size(36.dp).graphicsLayer { rotationZ = tilt.value })
        Badge(Modifier.align(Alignment.TopEnd)) { Text("${drops.size}") }
    }

    val banners = rememberBanners()
    if (fresh.isNotEmpty() && !open) AlertDialog(
        onDismissRequest = { markSeen() },
        icon = { Image(painterResource(R.drawable.ic_airdrop), contentDescription = null, modifier = Modifier.size(110.dp)) },
        title = { Text(L("An airdrop landed for you", "Aapke liye airdrop gira hai"), textAlign = TextAlign.Center) },
        text = {
            val d = fresh.first()
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                contents(d, banners).forEach { Text(it, fontWeight = FontWeight.Bold) }
                Text(if (d.price > 0) L("Offer price: ₹${d.price}", "Offer price: ₹${d.price}") else L("Free", "Free"), color = MaterialTheme.colorScheme.primary)
                Text(timeLeft(d.expiresAt, now), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { Button(onClick = { markSeen(); open = true }) { Text(L("See airdrop", "Airdrop dekho")) } },
        dismissButton = { TextButton(onClick = { markSeen() }) { Text(L("Later", "Baad me")) } }
    )

    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Airdrop") },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(drops.size) { i -> DropCard(drops[i], banners, now) { Toast.makeText(context, it, Toast.LENGTH_LONG).show() } }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } }
    )
}

@Composable
private fun DropCard(drop: Drop, banners: Map<String, Pair<String, String>>, now: Long, toast: (String) -> Unit) {
    val context = LocalContext.current
    var utr by remember(drop.id) { mutableStateOf("") }
    var qr by remember(drop.id) { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(18.dp), tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (drop.items + drop.ditems).mapNotNull { banners[it]?.second }.firstOrNull()?.let {
                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(90.dp))
            }
            contents(drop, banners).forEach { Text(it, fontWeight = FontWeight.Bold) }
            Text(timeLeft(drop.expiresAt, now), style = MaterialTheme.typography.bodySmall)
            when {
                drop.price == 0L || drop.paid ->
                    Button(onClick = { claim(drop, toast) }, modifier = Modifier.fillMaxWidth()) { Text(L("Open", "Kholo")) }
                drop.utr.isNotBlank() ->
                    Text(L("Payment sent. Waiting for admin approval.", "Payment bhej diya. Admin approval ka wait karo."), color = MaterialTheme.colorScheme.primary)
                else -> {
                    val link = "upi://pay?pa=${Uri.encode(UPI_ID, "@")}&pn=Filtrom&am=${drop.price}&cu=INR"
                    Button(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                                .onFailure { qr = true }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(L("Pay ₹${drop.price}", "₹${drop.price} pay karo")) }
                    TextButton(onClick = { qr = !qr }) { Text(if (qr) L("Hide QR", "QR chhupao") else L("Show QR", "QR dikhao")) }
                    if (qr) {
                        UpiQr(link)
                        Text(UPI_ID, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        utr, { utr = it.filter(Char::isDigit).take(12) },
                        label = { Text(L("12-digit UTR after paying", "Payment ke baad 12 digit UTR")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        enabled = utr.length == 12,
                        onClick = {
                            FirebaseFirestore.getInstance().collection("airdrops").document(drop.id).update("utr", utr)
                                .addOnFailureListener { toast(it.message ?: "Failed") }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(L("Send for approval", "Approval ke liye bhejo")) }
                }
            }
        }
    }
}

/** Admin: send to one user or N random users, with price and time limit, then manage what was sent. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAirdrop(users: List<UserProfile>, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val db = remember { FirebaseFirestore.getInstance() }
    var page by remember { mutableStateOf("Send") }
    var search by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<UserProfile?>(null) }
    var people by remember { mutableStateOf("10") }
    var coins by remember { mutableStateOf("") }
    var diamonds by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("24") }
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var oneRandom by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val banners = rememberBanners()
    val others = remember {
        THEMES.filter { it.price > 0 }.map { it.id to "Theme: " + it.name } +
            WALLPAPERS.map { it.id to "Wallpaper: " + it.name } +
            FONT_CHOICES.map { "font_" + it.first to "Font: " + it.first }
    }
    val eligible = users.filter { !it.suspended }
    val count = if (target != null) 1 else (people.toIntOrNull() ?: 0).coerceIn(0, eligible.size)
    val c = (coins.toLongOrNull() ?: 0).coerceIn(0, 100_000)
    val d = (diamonds.toLongOrNull() ?: 0).coerceIn(0, 100_000)
    val rupees = (price.toLongOrNull() ?: 0).coerceIn(0, 10_000)
    val h = (hours.toLongOrNull() ?: 0).coerceIn(0, 8760)
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()

    fun send() {
        sending = true
        val receivers = target?.let { listOf(it) } ?: eligible.shuffled().take(count)
        val expiresAt = if (h > 0) System.currentTimeMillis() + h * 3_600_000 else 0L
        val batches = receivers.chunked(400).map { group ->
            val batch = db.batch()
            group.forEach { user ->
                val give = if (oneRandom && chosen.isNotEmpty()) listOf(chosen.random()) else chosen.toList()
                batch.set(
                    db.collection("airdrops").document(),
                    mapOf(
                        "to" to user.userId, "coins" to c, "diamonds" to d,
                        "items" to give.filter { it in banners }, "ditems" to give.filter { it !in banners },
                        "price" to rupees, "paid" to false, "utr" to "", "expiresAt" to expiresAt,
                        "claimed" to false, "at" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit()
        }
        com.google.android.gms.tasks.Tasks.whenAll(batches)
            .addOnSuccessListener { toast("Airdrop sent to ${receivers.size}") }
            .addOnFailureListener { toast(it.message ?: "Failed") }
            .addOnCompleteListener { sending = false }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(R.drawable.ic_airdrop), contentDescription = null, modifier = Modifier.size(40.dp))
            listOf("Send", "Sent").forEach { FilterChip(selected = page == it, onClick = { page = it }, label = { Text(it) }) }
        }
        if (page == "Sent") SentDrops(users, banners, Modifier.weight(1f))
        else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                OutlinedTextField(search, { search = it; target = null }, label = { Text("One user (name), empty = random") }, modifier = Modifier.fillMaxWidth())
                target?.let { Text("Only: " + it.name) } ?: run {
                    if (search.length >= 2) eligible.filter { it.name.contains(search, true) || it.userId == search }.take(5).forEach { u ->
                        TextButton(onClick = { target = u; search = u.name }) { Text(u.name + " (" + u.userId.take(6) + ")") }
                    }
                }
            }
            if (search.isBlank()) item { NumberBox("Random users (max ${eligible.size})", people) { people = it } }
            item { NumberBox("Price in rupees (0 = free)", price) { price = it } }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("0", "29", "49", "99", "199").forEach { v ->
                        FilterChip(selected = rupees.toString() == v, onClick = { price = v }, label = { Text(if (v == "0") "Free" else "₹$v") })
                    }
                }
            }
            item { NumberBox("Time limit in hours (0 = no limit)", hours) { hours = it } }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1" to "1 hour", "6" to "6 hours", "24" to "1 day", "72" to "3 days", "168" to "7 days", "0" to "No limit").forEach { (v, name) ->
                        FilterChip(selected = hours == v, onClick = { hours = v }, label = { Text(name) })
                    }
                }
            }
            item { NumberBox("Coins per user", coins) { coins = it } }
            item { NumberBox("Diamonds per user", diamonds) { diamonds = it } }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(oneRandom, { oneRandom = it })
                    Text("Give each user 1 random chosen item")
                }
                Text("Items chosen: ${chosen.size}")
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (banners.map { it.key to "Banner: " + it.value.first } + others).forEach { (id, label) ->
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
        if (page == "Send") Button(onClick = { confirm = true }, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text("Send airdrop") }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Send this airdrop?") },
        text = {
            Text("$count user(s): $c coins, $d diamonds, ${chosen.size} item(s), " +
                (if (rupees > 0) "price ₹$rupees, " else "free, ") + (if (h > 0) "$h hour(s)." else "no time limit."))
        },
        confirmButton = { TextButton(onClick = { confirm = false; send() }) { Text("Send") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
    )
}

@Composable
private fun NumberBox(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { onChange(it.filter(Char::isDigit).take(6)) }, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SentDrops(users: List<UserProfile>, banners: Map<String, Pair<String, String>>, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val db = remember { FirebaseFirestore.getInstance() }
    var list by remember { mutableStateOf(emptyList<Drop>()) }
    DisposableEffect(Unit) {
        val l = db.collection("airdrops").orderBy("at", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(100)
            .addSnapshotListener { s, _ -> if (s != null) list = s.documents.map { it.toDrop() } }
        onDispose { l.remove() }
    }
    val now = System.currentTimeMillis()
    // Payments waiting for approval come first
    val sorted = list.sortedByDescending { !it.claimed && !it.paid && it.utr.isNotBlank() }
    fun fail(e: Exception) = Toast.makeText(context, e.message ?: "Failed", Toast.LENGTH_LONG).show()
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(sorted.size) { i ->
            val x = sorted[i]
            Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(users.firstOrNull { it.userId == x.to }?.name ?: x.to.take(8), fontWeight = FontWeight.Bold)
                    Text(contents(x, banners).joinToString(" + "))
                    Text(
                        (if (x.price > 0) "₹${x.price} · " else "Free · ") +
                            when {
                                x.claimed -> "Opened"
                                x.expired(now) -> "Expired"
                                x.paid -> "Paid, not opened"
                                x.utr.isNotBlank() -> "UTR ${x.utr}: check your bank"
                                else -> "Waiting. " + timeLeft(x.expiresAt, now)
                            },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row {
                        if (!x.claimed && !x.paid && x.utr.isNotBlank()) {
                            // Approving gives at least one more day, so a paid drop cannot expire unopened
                            Button(onClick = {
                                val until = if (x.expiresAt == 0L) 0L else maxOf(x.expiresAt, System.currentTimeMillis() + 86_400_000)
                                db.collection("airdrops").document(x.id).update("paid", true, "expiresAt", until).addOnFailureListener(::fail)
                            }) { Text("Approve") }
                            TextButton(onClick = { db.collection("airdrops").document(x.id).update("utr", "").addOnFailureListener(::fail) }) { Text("Reject") }
                        }
                        TextButton(onClick = { db.collection("airdrops").document(x.id).delete().addOnFailureListener(::fail) }) { Text("Delete") }
                    }
                }
            }
        }
    }
}
