package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ProfileStyle
import com.example.data.repository.EconomyRepository
import com.example.ui.viewmodel.FiltromViewModel
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/** Filtrom ka apna diamond: teal-violet gem, beech mein chamak. */
@Composable
fun DiamondIcon(size: Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        fun shape(color: Long, vararg p: Pair<Float, Float>) = drawPath(Path().apply {
            moveTo(p[0].first * w, p[0].second * h)
            p.drop(1).forEach { lineTo(it.first * w, it.second * h) }
            close()
        }, Color(color))
        shape(0xFF5B3FD9, .25f to .08f, .75f to .08f, 1f to .38f, .5f to .96f, 0f to .38f)
        shape(0xFF8EF6E4, .25f to .08f, .75f to .08f, .66f to .38f, .34f to .38f)
        shape(0xFF35C9DD, 0f to .38f, .25f to .08f, .34f to .38f)
        shape(0xFF35C9DD, 1f to .38f, .75f to .08f, .66f to .38f)
        shape(0xFF8B6CFF, .34f to .38f, .66f to .38f, .5f to .96f)
        // chaar-kone wali chamak
        shape(0xFFFFFFFF, .5f to .14f, .54f to .22f, .62f to .25f, .54f to .28f, .5f to .36f, .46f to .28f, .38f to .25f, .46f to .22f)
    }
}

private class T(val id: String, val name: String, val text: Long, val bg: Long, val font: FontFamily, val price: Long = 0, val premium: Boolean = false)

private val SERIF = FontFamily.Serif
private val MONO = FontFamily.Monospace
private val HAND = FontFamily.Cursive
private val SANS = FontFamily.SansSerif

// Price badlo to diamonds.rules mein bhi badlo
private val THEMES = listOf(
    T("ocean", "Ocean (free)", 0xFF06446B, 0xFFEAF7FF, SANS),
    T("paper", "Paper (free)", 0xFF3B2F20, 0xFFFFF8E7, SERIF),
    T("rose", "Rose", 0xFF8A0F45, 0xFFFFEEF4, SERIF, 20),
    T("forest", "Forest", 0xFF1E5128, 0xFFEFF8EC, SANS, 20),
    T("matrix", "Matrix", 0xFF39FF7A, 0xFF050B06, MONO, 30),
    T("sunset", "Sunset", 0xFFFFB56B, 0xFF2A0F1F, SANS, 30),
    T("lavender", "Lavender", 0xFF43237A, 0xFFF3EEFF, HAND, 40),
    T("ice", "Ice", 0xFFBFEFFF, 0xFF07131F, MONO, 40),
    T("coffee", "Coffee", 0xFFF2D7B6, 0xFF24170F, SERIF, 50),
    T("candy", "Candy", 0xFFB0007A, 0xFFFFF0FB, HAND, 50),
    T("gold", "Gold", 0xFFFFD66B, 0xFF120E03, SERIF, premium = true),
    T("neon", "Neon", 0xFF00F0FF, 0xFF0C0020, MONO, premium = true),
    T("royal", "Royal", 0xFFE6D4FF, 0xFF1A0736, SERIF, premium = true),
    T("crimson", "Crimson", 0xFFFFC2C2, 0xFF210404, HAND, premium = true)
)

private class Pack(val id: String, val label: String, val rupees: Int, val diamonds: Long)

private val PACKS = listOf(
    Pack("d50", "50 Diamonds", 19, 50), Pack("d120", "120 Diamonds", 39, 120),
    Pack("d350", "350 Diamonds", 99, 350), Pack("premium", "👑 Premium", 49, 0)
)

private data class Shop(val diamonds: Long = 0, val owned: List<String> = emptyList(), val themeId: String = "")
private data class Req(val utr: String, val uid: String, val name: String, val pack: String, val status: String)

private val db get() = FirebaseFirestore.getInstance()

@Composable
private fun shopState(uid: String): Shop {
    var s by remember(uid) { mutableStateOf(Shop()) }
    DisposableEffect(uid) {
        val l = db.collection("dwallets").document(uid).addSnapshotListener { d, _ ->
            if (d != null) s = Shop(
                d.getLong("diamonds") ?: 0,
                (d.get("owned") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                d.getString("themeId") ?: ""
            )
        }
        onDispose { l.remove() }
    }
    return s
}

@Composable
private fun premiumState(uid: String): Boolean {
    val eco = remember { EconomyRepository() }
    val style by remember(uid) { eco.observeStyle(uid) }.collectAsState(initial = ProfileStyle())
    return style.premium
}

/** Chuni hui theme poori app ke text color, background aur font par lagata hai. */
@Composable
fun ShopTheme(uid: String, content: @Composable () -> Unit) {
    val shop = shopState(uid)
    val premium = premiumState(uid)
    // Premium hat jaye to premium theme bhi hat jati hai
    val t = THEMES.find { it.id == shop.themeId && (!it.premium || premium) }
    val c = MaterialTheme.colorScheme
    val y = MaterialTheme.typography
    val text = t?.let { Color(it.text) }
    val bg = t?.let { Color(it.bg) }
    val f = t?.font
    // Wrapper hamesha same rehta hai, taaki theme badalne par screen reset na ho
    MaterialTheme(
        colorScheme = if (text == null || bg == null) c else c.copy(
            primary = text, onPrimary = bg, background = bg, surface = bg, surfaceVariant = bg,
            surfaceContainer = bg, surfaceContainerLow = bg, surfaceContainerHigh = bg,
            onBackground = text, onSurface = text, onSurfaceVariant = text
        ),
        typography = if (f == null) y else y.copy(
            displaySmall = y.displaySmall.copy(fontFamily = f),
            headlineMedium = y.headlineMedium.copy(fontFamily = f),
            headlineSmall = y.headlineSmall.copy(fontFamily = f),
            titleLarge = y.titleLarge.copy(fontFamily = f),
            titleMedium = y.titleMedium.copy(fontFamily = f),
            titleSmall = y.titleSmall.copy(fontFamily = f),
            bodyLarge = y.bodyLarge.copy(fontFamily = f),
            bodyMedium = y.bodyMedium.copy(fontFamily = f),
            bodySmall = y.bodySmall.copy(fontFamily = f),
            labelLarge = y.labelLarge.copy(fontFamily = f),
            labelMedium = y.labelMedium.copy(fontFamily = f),
            labelSmall = y.labelSmall.copy(fontFamily = f)
        ),
        shapes = MaterialTheme.shapes,
        content = content
    )
}

@Composable
fun DiamondShopButton(vm: FiltromViewModel) {
    var open by remember { mutableStateOf(false) }
    Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        DiamondIcon(); Spacer(Modifier.width(8.dp)); Text("Diamonds & Themes")
    }
    if (open) ShopDialog(vm) { open = false }
}

@Composable
private fun ShopDialog(vm: FiltromViewModel, onClose: () -> Unit) {
    val uid = vm.currentUserId
    val ctx = LocalContext.current
    val shop = shopState(uid)
    val premium = premiumState(uid)
    val admin = vm.isAdmin()
    var upi by remember { mutableStateOf("") }
    var upiEdit by remember { mutableStateOf("") }
    var utr by remember { mutableStateOf("") }
    var pack by remember { mutableStateOf(PACKS[0]) }
    var reqs by remember { mutableStateOf(emptyList<Req>()) }
    fun toast(m: String) = Toast.makeText(ctx.applicationContext, m, Toast.LENGTH_LONG).show()

    DisposableEffect(uid) {
        val a = db.collection("config").document("payment").addSnapshotListener { d, _ -> upi = d?.getString("upi") ?: "" }
        val col = db.collection("purchases")
        val q = if (admin) col.whereEqualTo("status", "pending") else col.whereEqualTo("uid", uid)
        val b = q.addSnapshotListener { s, _ ->
            reqs = s?.documents?.map {
                Req(it.id, it.getString("uid") ?: "", it.getString("name") ?: "", it.getString("pack") ?: "", it.getString("status") ?: "")
            } ?: emptyList()
        }
        onDispose { a.remove(); b.remove() }
    }

    fun use(t: T?) {
        db.collection("dwallets").document(uid).set(mapOf("themeId" to (t?.id ?: "")), SetOptions.merge())
            .addOnFailureListener { toast(it.message ?: "Nahi ho paya") }
    }

    fun buy(t: T) {
        val ref = db.collection("dwallets").document(uid)
        db.runTransaction<String> { tx ->
            val d = tx.get(ref)
            val have = d.getLong("diamonds") ?: 0
            val owned = (d.get("owned") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
            if (t.id in owned) "Pehle se aapki hai"
            else if (have < t.price) "${t.price - have} diamonds aur chahiye"
            else {
                tx.update(ref, mapOf("diamonds" to have - t.price, "owned" to owned + t.id))
                "Theme mil gayi 🎉"
            }
        }.addOnSuccessListener { toast(it) }.addOnFailureListener { toast(it.message ?: "Fail") }
    }

    fun decide(r: Req, ok: Boolean) {
        val ref = db.collection("purchases").document(r.utr)
        val p = PACKS.find { it.id == r.pack } ?: return
        db.runTransaction<Boolean> { tx ->
            val pending = tx.get(ref).getString("status") == "pending"
            if (pending) {
                tx.update(ref, "status", if (ok) "approved" else "rejected")
                if (ok && p.id == "premium") tx.set(db.collection("profileStyle").document(r.uid), mapOf("premium" to true), SetOptions.merge())
                else if (ok) tx.set(db.collection("dwallets").document(r.uid), mapOf("diamonds" to FieldValue.increment(p.diamonds)), SetOptions.merge())
            }
            pending
        }.addOnFailureListener { toast(it.message ?: "Fail") }
    }

    fun pay() {
        val uri = Uri.parse("upi://pay").buildUpon().appendQueryParameter("pa", upi)
            .appendQueryParameter("pn", "Filtrom").appendQueryParameter("am", pack.rupees.toString())
            .appendQueryParameter("cu", "INR").build()
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) }.onFailure { toast("UPI app nahi mila") }
    }

    fun submit() {
        db.collection("purchases").document(utr).set(
            mapOf("uid" to uid, "name" to (vm.currentProfile()?.name ?: ""), "pack" to pack.id, "status" to "pending", "at" to FieldValue.serverTimestamp())
        ).addOnSuccessListener { utr = ""; toast("Request bhej di. Admin check karega.") }
            .addOnFailureListener { toast("Nahi bheji: UTR pehle use hua ho sakta hai") }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    TextButton(onClick = onClose) { Text("Close") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DiamondIcon(28.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("${shop.diamonds}" + if (premium) "  ·  👑 Premium" else "", style = MaterialTheme.typography.titleLarge)
                    }
                    Text("Diamonds rupees mein wapas redeem nahi hote.", style = MaterialTheme.typography.bodySmall)
                }
                items(PACKS) { p ->
                    FilterChip(selected = pack.id == p.id, onClick = { pack = p }, label = { Text("${p.label} · ₹${p.rupees}") },
                        leadingIcon = if (p.diamonds > 0) ({ DiamondIcon() }) else null)
                }
                item {
                    if (upi.isBlank()) Text("Payment abhi band hai.") else {
                        SelectionContainer { Text("UPI: $upi") }
                        Button(onClick = { pay() }) { Text("₹${pack.rupees} pay karo") }
                        OutlinedTextField(utr, { v -> utr = v.filter { it.isDigit() }.take(12) }, label = { Text("12 digit UTR") })
                        Button(onClick = { submit() }, enabled = utr.length == 12) { Text("Request bhejo") }
                    }
                }
                items(reqs) { r ->
                    Text("${if (admin) r.name else r.pack} · ${r.pack} · UTR ${r.utr} · ${r.status}")
                    if (admin) Row {
                        TextButton(onClick = { decide(r, true) }) { Text("Approve") }
                        TextButton(onClick = { decide(r, false) }) { Text("Reject") }
                    }
                }
                if (admin) item {
                    Text("Premium hatane ke liye: Coin Store admin → Premium OFF", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(upiEdit, { upiEdit = it.trim() }, label = { Text("Nayi UPI ID") })
                    Button(onClick = { db.collection("config").document("payment").set(mapOf("upi" to upiEdit)) }, enabled = "@" in upiEdit) { Text("UPI save") }
                }
                item {
                    Text("Themes", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { use(null) }) { Text("Default theme") }
                }
                items(THEMES) { t ->
                    val mine = if (t.premium) premium else t.price == 0L || t.id in shop.owned
                    Surface(color = Color(t.bg), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(t.name, color = Color(t.text), fontFamily = t.font, modifier = Modifier.weight(1f))
                            Button(onClick = { if (mine) use(t) else buy(t) }, enabled = mine || !t.premium) {
                                Text(if (shop.themeId == t.id && mine) "Lagi hai" else if (mine) "Lagao" else if (t.premium) "👑 only" else "${t.price}")
                                if (!mine && !t.premium) { Spacer(Modifier.width(4.dp)); DiamondIcon(14.dp) }
                            }
                        }
                    }
                }
            }
        }
    }
}
